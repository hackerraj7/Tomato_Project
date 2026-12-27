import { useCallback, useEffect, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { sendRiderLocation } from '@/services/rider.service';

export type LocationSyncStatus =
  | 'idle'
  | 'syncing'
  | 'synced'
  | 'stale'
  | 'error'
  | 'permission_denied';

export interface GeoFix {
  latitude: number;
  longitude: number;
  accuracy?: number;
  speed?: number;
  heading?: number;
  timestamp: string;
}

function readBrowserPosition(): Promise<GeoFix> {
  return new Promise((resolve, reject) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      reject(new Error('Geolocation API is not available in this browser.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        resolve({
          latitude: pos.coords.latitude,
          longitude: pos.coords.longitude,
          accuracy: Number.isFinite(pos.coords.accuracy) ? pos.coords.accuracy : undefined,
          speed:
            pos.coords.speed !== null && Number.isFinite(pos.coords.speed) && pos.coords.speed >= 0
              ? pos.coords.speed
              : undefined,
          heading:
            pos.coords.heading !== null &&
            Number.isFinite(pos.coords.heading) &&
            pos.coords.heading >= 0 &&
            pos.coords.heading <= 360
              ? pos.coords.heading
              : undefined,
          timestamp: new Date(pos.timestamp || Date.now()).toISOString(),
        });
      },
      (err) => reject(err),
      { enableHighAccuracy: true, timeout: 10_000, maximumAge: 0 },
    );
  });
}

export function useRiderLocationSync(params: {
  riderId: string | undefined;
  isOnline: boolean;
  intervalMs?: number;
}) {
  const { riderId, isOnline, intervalMs = 5000 } = params;
  const qc = useQueryClient();

  const [syncStatus, setSyncStatus] = useState<LocationSyncStatus>('idle');
  const [lastError, setLastError] = useState<string | null>(null);
  const [lastSyncedAt, setLastSyncedAt] = useState<string | null>(null);
  const [latestFix, setLatestFix] = useState<GeoFix | null>(null);
  const [permissionDenied, setPermissionDenied] = useState(false);

  const inFlightRef = useRef(false);
  const mountedRef = useRef(true);

  const requestPermissionFix = useCallback(async (): Promise<GeoFix | null> => {
    try {
      const fix = await readBrowserPosition();
      if (!mountedRef.current) return null;
      setPermissionDenied(false);
      setLatestFix(fix);
      setLastError(null);
      return fix;
    } catch (err) {
      if (!mountedRef.current) return null;
      const code = (err as { code?: number } | null)?.code;
      if (code === 1) {
        setPermissionDenied(true);
        setSyncStatus('permission_denied');
        setLastError('Location permission denied. Enable GPS access in your browser settings.');
      } else {
        setSyncStatus('error');
        setLastError(
          err instanceof Error ? err.message : 'Unable to determine your GPS location.',
        );
      }
      return null;
    }
  }, []);

  const pushFixNow = useCallback(async () => {
    if (!riderId || !isOnline || inFlightRef.current || permissionDenied) return;
    inFlightRef.current = true;
    setSyncStatus('syncing');
    try {
      const fix = await readBrowserPosition();
      if (!mountedRef.current) return;
      setLatestFix(fix);
      await sendRiderLocation(riderId, fix);
      if (!mountedRef.current) return;
      setLastSyncedAt(new Date().toISOString());
      setLastError(null);
      setSyncStatus('synced');
      void qc.invalidateQueries({ queryKey: ['rider', 'me'] });
    } catch (err) {
      if (!mountedRef.current) return;
      const geoCode = (err as { code?: number } | null)?.code;
      if (geoCode === 1) {
        setPermissionDenied(true);
        setSyncStatus('permission_denied');
        setLastError('Location permission was revoked. Going offline is recommended.');
      } else {
        setSyncStatus('error');
        const message =
          (err as { message?: string } | null)?.message ||
          'Temporary network failure while syncing GPS location.';
        setLastError(message);
      }
    } finally {
      inFlightRef.current = false;
    }
  }, [riderId, isOnline, permissionDenied, qc]);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    if (!riderId || !isOnline || permissionDenied) {
      if (!isOnline && !permissionDenied) {
        setSyncStatus('idle');
      }
      return;
    }

    // Immediate first ping, then periodic every ~5s without overlapping requests
    void pushFixNow();
    const timer = window.setInterval(() => {
      void pushFixNow();
    }, intervalMs);

    return () => {
      window.clearInterval(timer);
    };
  }, [riderId, isOnline, permissionDenied, intervalMs, pushFixNow]);

  // Staleness check (> 60s without a successful sync while online)
  useEffect(() => {
    if (!isOnline || !lastSyncedAt) return;
    const checker = window.setInterval(() => {
      const ageMs = Date.now() - new Date(lastSyncedAt).getTime();
      if (ageMs > 60_000) {
        setSyncStatus('stale');
      }
    }, 10_000);
    return () => window.clearInterval(checker);
  }, [isOnline, lastSyncedAt]);

  return {
    syncStatus,
    lastError,
    lastSyncedAt,
    latestFix,
    permissionDenied,
    requestPermissionFix,
    pushFixNow,
  };
}
