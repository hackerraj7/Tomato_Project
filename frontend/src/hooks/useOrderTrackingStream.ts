import { useCallback, useEffect, useRef, useState } from 'react';
import { env } from '@/config/env';
import { useAuthStore } from '@/stores/auth.store';
import { fetchTrackingSnapshot } from '@/services/tracking.service';
import type { OrderStatus } from '@/types/customer';
import type {
  AssignedRiderTrackingDto,
  EtaResponse,
  TrackingEventEnvelope,
  TrackingSnapshotDto,
} from '@/types/tracking';

export type TrackingConnectionState =
  | 'connecting'
  | 'connected'
  | 'reconnecting'
  | 'ended'
  | 'error'
  | 'unauthorized';

interface OrderStatusPayload {
  status: OrderStatus;
  previousStatus: OrderStatus | null;
  reason: string | null;
}

interface RiderAssignedPayload {
  riderId: string;
  name: string;
  vehicleType: AssignedRiderTrackingDto['vehicleType'];
  vehicleRegistrationNumber: string;
}

interface RiderLocationPayload {
  riderId: string;
  latitude: number;
  longitude: number;
  accuracyMeters: number | null;
  recordedAt: string;
}

const MAX_RECONNECT_ATTEMPTS = 5;

/**
 * Robust fetch-based SSE tracking client:
 * - Sends short-lived JWT strictly in Authorization header (never in URL query string)
 * - Tracks last event sequence ID to avoid duplicate processing
 * - Recovers missed events via /tracking/snapshot on reconnect
 * - Bounded exponential backoff & automatic cleanup on unmount or terminal event
 */
export function useOrderTrackingStream(orderId: string | undefined) {
  const accessToken = useAuthStore((s) => s.accessToken);

  const [snapshot, setSnapshot] = useState<TrackingSnapshotDto | null>(null);
  const [connectionState, setConnectionState] = useState<TrackingConnectionState>('connecting');
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const lastSeqRef = useRef<number>(0);
  const reconnectAttemptRef = useRef<number>(0);
  const endedRef = useRef<boolean>(false);

  const applyEvent = useCallback((eventName: string, rawData: string) => {
    if (eventName === 'heartbeat') return;
    let parsed: TrackingEventEnvelope;
    try {
      parsed = JSON.parse(rawData) as TrackingEventEnvelope;
    } catch {
      return;
    }

    if (eventName !== 'tracking_snapshot' && parsed.sequence <= lastSeqRef.current) {
      return; // deduplicate already-processed event
    }
    lastSeqRef.current = Math.max(lastSeqRef.current, parsed.sequence);

    switch (eventName) {
      case 'tracking_snapshot': {
        const snap = parsed.data as TrackingSnapshotDto;
        setSnapshot(snap);
        if (!snap.trackingActive) {
          endedRef.current = true;
          setConnectionState('ended');
        }
        break;
      }
      case 'order_status': {
        const data = parsed.data as OrderStatusPayload;
        setSnapshot((prev) => (prev ? { ...prev, status: data.status } : prev));
        break;
      }
      case 'rider_assigned': {
        const data = parsed.data as RiderAssignedPayload;
        setSnapshot((prev) =>
          prev
            ? {
                ...prev,
                assignedRider: {
                  riderId: data.riderId,
                  name: data.name,
                  vehicleType: data.vehicleType,
                  vehicleRegistrationNumber: data.vehicleRegistrationNumber,
                  location: prev.assignedRider?.location ?? null,
                },
              }
            : prev,
        );
        break;
      }
      case 'rider_location': {
        const data = parsed.data as RiderLocationPayload;
        setSnapshot((prev) => {
          if (!prev || !prev.assignedRider) return prev;
          return {
            ...prev,
            assignedRider: {
              ...prev.assignedRider,
              location: {
                latitude: data.latitude,
                longitude: data.longitude,
                accuracyMeters: data.accuracyMeters,
                recordedAt: data.recordedAt,
                fresh: true,
              },
            },
          };
        });
        break;
      }
      case 'eta_updated': {
        const eta = parsed.data as EtaResponse;
        setSnapshot((prev) => (prev ? { ...prev, eta } : prev));
        break;
      }
      case 'tracking_ended': {
        endedRef.current = true;
        setConnectionState('ended');
        setSnapshot((prev) => (prev ? { ...prev, trackingActive: false } : prev));
        break;
      }
    }
  }, []);

  const refreshSnapshot = useCallback(async () => {
    if (!orderId) return;
    try {
      const fresh = await fetchTrackingSnapshot(orderId);
      setSnapshot(fresh);
      lastSeqRef.current = Math.max(lastSeqRef.current, fresh.latestSequence);
      if (!fresh.trackingActive) {
        endedRef.current = true;
        setConnectionState('ended');
      }
    } catch {
      // handled by stream status
    }
  }, [orderId]);

  useEffect(() => {
    if (!orderId || !accessToken) {
      setConnectionState('unauthorized');
      return;
    }

    endedRef.current = false;
    lastSeqRef.current = 0;
    reconnectAttemptRef.current = 0;

    let cancelled = false;
    let activeController: AbortController | null = null;
    let retryTimer: number | undefined;

    const connect = async () => {
      if (cancelled || endedRef.current) return;
      activeController = new AbortController();

      setConnectionState(reconnectAttemptRef.current > 0 ? 'reconnecting' : 'connecting');

      try {
        const url = `${env.apiBaseUrl}/api/orders/${orderId}/track`;
        const response = await fetch(url, {
          method: 'GET',
          headers: {
            Accept: 'text/event-stream',
            Authorization: `Bearer ${accessToken}`,
            ...(lastSeqRef.current > 0 ? { 'Last-Event-ID': String(lastSeqRef.current) } : {}),
          },
          signal: activeController.signal,
        });

        if (response.status === 401 || response.status === 403) {
          setConnectionState('unauthorized');
          setErrorMessage('You are not authorized to view live tracking for this order.');
          endedRef.current = true;
          return;
        }

        if (!response.ok || !response.body) {
          throw new Error(`Tracking stream returned HTTP ${response.status}`);
        }

        // On reconnect, recover any missed events using a fresh snapshot
        if (reconnectAttemptRef.current > 0) {
          void refreshSnapshot();
        }
        reconnectAttemptRef.current = 0;
        setConnectionState('connected');
        setErrorMessage(null);

        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';

        while (!cancelled && !endedRef.current) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });

          const blocks = buffer.split(/\r?\n\r?\n/);
          buffer = blocks.pop() ?? '';

          for (const block of blocks) {
            let eventName = 'message';
            const dataLines: string[] = [];
            for (const line of block.split(/\r?\n/)) {
              if (line.startsWith('event:')) {
                eventName = line.slice(6).trim();
              } else if (line.startsWith('data:')) {
                dataLines.push(line.slice(5).trim());
              }
            }
            if (dataLines.length > 0) {
              applyEvent(eventName, dataLines.join('\n'));
            }
          }
        }

        if (!cancelled && !endedRef.current) {
          throw new Error('Tracking stream closed unexpectedly.');
        }
      } catch (err) {
        if (cancelled || endedRef.current) return;
        const attempt = reconnectAttemptRef.current + 1;
        reconnectAttemptRef.current = attempt;

        if (attempt > MAX_RECONNECT_ATTEMPTS) {
          setConnectionState('error');
          setErrorMessage('Live tracking connection lost. Use Retry to reconnect.');
          return;
        }

        setConnectionState('reconnecting');
        const delayMs = Math.min(15_000, 1000 * Math.pow(2, attempt - 1));
        retryTimer = window.setTimeout(() => {
          void connect();
        }, delayMs);
      }
    };

    void connect();

    return () => {
      cancelled = true;
      if (retryTimer !== undefined) window.clearTimeout(retryTimer);
      activeController?.abort();
    };
  }, [orderId, accessToken, applyEvent, refreshSnapshot]);

  return {
    snapshot,
    connectionState,
    errorMessage,
    refreshSnapshot,
  };
}
