#!/usr/bin/env node
/**
 * Tomato Live - Full Dispatch & Moving-Rider Simulator (G2)
 * Uses Node.js 22+ built-in fetch and crypto (zero external dependencies).
 *
 * Defaults match G2: 200 orders and 100 moving riders (capacity 2 each).
 * Requires backend started with EVAL_HOOKS_ENABLED=true and PAYMENT_WEBHOOK_SECRET set.
 *
 * Usage:
 *   BASE_URL=http://localhost:8080 RIDERS=100 ORDERS=200 RESTAURANTS=10 CUSTOMERS=50 node simulator/dispatch-simulator.mjs
 */

import crypto from 'node:crypto';

const BASE_URL = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const RIDERS = Number(process.env.RIDERS || 100);
const ORDERS = Number(process.env.ORDERS || 200);
const RESTAURANTS = Number(process.env.RESTAURANTS || 10);
const CUSTOMERS = Number(process.env.CUSTOMERS || 50);
const RIDER_CAPACITY = Number(process.env.RIDER_CAPACITY || 2);
const CONCURRENCY = Number(process.env.CONCURRENCY || 20);
const WEBHOOK_SECRET = process.env.PAYMENT_WEBHOOK_SECRET || 'whsec_aiopen_r2_test';
const CENTER_LAT = Number(process.env.CENTER_LAT || 17.385);
const CENTER_LNG = Number(process.env.CENTER_LNG || 78.4867);
const POLL_SECONDS = Number(process.env.POLL_SECONDS || 30);

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
  return sorted[idx];
}

function signWebhook(rawBody, ts) {
  const mac = crypto.createHmac('sha256', WEBHOOK_SECRET).update(`${ts}.${rawBody}`).digest('hex');
  return `t=${ts},v1=${mac}`;
}

async function http(method, path, { token, body, headers = {} } = {}) {
  const h = { ...headers };
  if (token) h.Authorization = `Bearer ${token}`;
  let payload;
  if (body !== undefined) {
    if (typeof body === 'string') {
      payload = body;
      if (!h['Content-Type']) h['Content-Type'] = 'application/json';
    } else {
      payload = JSON.stringify(body);
      h['Content-Type'] = 'application/json';
    }
  }
  const t0 = performance.now();
  const res = await fetch(`${BASE_URL}${path}`, { method, headers: h, body: payload });
  const dt = performance.now() - t0;
  const text = await res.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    // ignore non-json
  }
  return { status: res.status, ok: res.ok, json, text, ms: dt };
}

async function runPool(items, limit, fn) {
  let cursor = 0;
  await Promise.all(
    Array.from({ length: Math.min(limit, items.length) }, async () => {
      while (true) {
        const i = cursor++;
        if (i >= items.length) return;
        await fn(items[i], i);
      }
    }),
  );
}

async function main() {
  const runId = crypto.randomUUID().slice(0, 8);
  const metrics = {
    orderLatenciesMs: [],
    locationLatenciesMs: [],
    ordersCreated: 0,
    paymentsSucceeded: 0,
    ordersReady: 0,
    offersAccepted: 0,
    offerAcceptConflicts: 0,
    errors: 0,
  };

  console.log(`Provisioning actors via POST /api/eval/actors (riders=${RIDERS}, restaurants=${RESTAURANTS}, customers=${CUSTOMERS}, capacity=${RIDER_CAPACITY})...`);
  const actorsRes = await http('POST', '/api/eval/actors', {
    body: {
      riders: RIDERS,
      restaurants: RESTAURANTS,
      customers: CUSTOMERS,
      near: { lat: CENTER_LAT, lng: CENTER_LNG },
      rider_capacity: RIDER_CAPACITY,
    },
  });
  if (!actorsRes.ok) {
    throw new Error(`POST /api/eval/actors failed (HTTP ${actorsRes.status}): ${actorsRes.text}. Ensure EVAL_HOOKS_ENABLED=true.`);
  }
  const { riders, restaurants, customers } = actorsRes.json;

  // Lookup one menu item per restaurant & default address per customer
  const restItems = new Map();
  await runPool(restaurants, CONCURRENCY, async (r) => {
    const menu = await http('GET', `/api/restaurants/${r.id}/menu`);
    const item = menu.json?.data?.categories?.[0]?.items?.[0];
    if (!item?.id) throw new Error(`No menu item found for eval restaurant ${r.id}`);
    restItems.set(r.id, item.id);
  });

  const custAddresses = new Map();
  await runPool(customers, CONCURRENCY, async (c) => {
    const addrs = await http('GET', '/api/customers/me/addresses', { token: c.token });
    const addrId = addrs.json?.data?.[0]?.id;
    if (!addrId) throw new Error(`No default address found for eval customer ${c.id}`);
    custAddresses.set(c.id, addrId);
  });

  // Start background rider GPS mover (pings every 5s)
  const riderState = riders.map((r, i) => ({
    ...r,
    lat: CENTER_LAT + ((i % 10) - 5) * 0.0005,
    lng: CENTER_LNG + ((Math.floor(i / 10) % 10) - 5) * 0.0005,
    assignedOrderIds: new Set(),
  }));

  let stopMoving = false;
  const moverLoop = (async () => {
    while (!stopMoving) {
      await runPool(riderState, Math.min(CONCURRENCY, 25), async (r) => {
        r.lat += (Math.random() - 0.5) * 0.0003;
        r.lng += (Math.random() - 0.5) * 0.0003;
        const ping = await http('POST', `/api/riders/${r.id}/location`, {
          token: r.token,
          body: {
            latitude: r.lat,
            longitude: r.lng,
            accuracy: 6.0,
            speed: 22.0,
            heading: 90.0,
            timestamp: new Date().toISOString(),
          },
        });
        metrics.locationLatenciesMs.push(ping.ms);
      });
      await new Promise((res) => setTimeout(res, 5000));
    }
  })();

  // Create, pay, accept, and mark READY across ORDERS workload
  console.log(`Creating ${ORDERS} orders across ${RESTAURANTS} restaurants...`);
  const orderAssignments = new Map(); // orderId -> Set(riderId)
  const startWall = performance.now();

  await runPool(Array.from({ length: ORDERS }, (_, i) => i), CONCURRENCY, async (idx) => {
    const customer = customers[idx % customers.length];
    const restaurant = restaurants[idx % restaurants.length];
    const itemId = restItems.get(restaurant.id);
    const addrId = custAddresses.get(customer.id);

    const cartRes = await http('POST', '/api/cart/items', {
      token: customer.token,
      body: { menuItemId: itemId, quantity: 1, replaceCart: true },
    });
    if (!cartRes.ok) {
      metrics.errors++;
      return;
    }

    const orderRes = await http('POST', '/api/orders', {
      token: customer.token,
      headers: { 'Idempotency-Key': `sim-${runId}-${idx}` },
      body: { deliveryAddressId: addrId },
    });
    metrics.orderLatenciesMs.push(orderRes.ms);
    if (!orderRes.ok) {
      metrics.errors++;
      return;
    }
    metrics.ordersCreated++;
    const order = orderRes.json.data;

    await http('POST', `/api/payments/orders/${order.id}/intent`, {
      token: customer.token,
      body: { paymentMethod: 'UPI' },
    });

    const whBody = JSON.stringify({
      id: `evt_sim_${runId}_${idx}`,
      type: 'payment.succeeded',
      data: { order_id: order.id, amount: Number(order.total) },
    });
    const ts = Math.floor(Date.now() / 1000);
    const whRes = await http('POST', '/api/payments/webhook', {
      headers: { 'X-Signature': signWebhook(whBody, ts) },
      body: whBody,
    });
    if (whRes.ok) metrics.paymentsSucceeded++;

    const accRes = await http('POST', `/api/orders/${order.id}/status`, {
      token: restaurant.token,
      body: { status: 'ACCEPTED' },
    });
    if (!accRes.ok) {
      metrics.errors++;
      return;
    }

    const readyRes = await http('POST', `/api/orders/${order.id}/status`, {
      token: restaurant.token,
      body: { status: 'READY' },
    });
    if (readyRes.ok) metrics.ordersReady++;
    else metrics.errors++;
  });

  // Poll rider offers and accept them concurrently
  console.log(`Polling offers for up to ${POLL_SECONDS}s...`);
  const deadline = Date.now() + POLL_SECONDS * 1000;
  while (Date.now() < deadline && metrics.offersAccepted < metrics.ordersReady) {
    await runPool(riderState, CONCURRENCY, async (rider) => {
      const offersRes = await http('GET', `/api/riders/${rider.id}/offers`, { token: rider.token });
      const offers = offersRes.json?.offers || [];
      for (const offer of offers) {
        const acceptRes = await http('POST', `/api/riders/${rider.id}/offers/${offer.offer_id}/accept`, {
          token: rider.token,
        });
        if (acceptRes.ok) {
          metrics.offersAccepted++;
          rider.assignedOrderIds.add(offer.order_id);
          if (!orderAssignments.has(offer.order_id)) orderAssignments.set(offer.order_id, new Set());
          orderAssignments.get(offer.order_id).add(rider.id);
        } else if (acceptRes.status === 409) {
          metrics.offerAcceptConflicts++;
        }
      }
    });
    await new Promise((res) => setTimeout(res, 1000));
  }

  stopMoving = true;
  await moverLoop;

  const totalSec = (performance.now() - startWall) / 1000;
  const doubleAssignments = [...orderAssignments.values()].filter((s) => s.size > 1).length;
  const maxActivePerRider = Math.max(0, ...riderState.map((r) => r.assignedOrderIds.size));
  const capacityOverflows = riderState.filter((r) => r.assignedOrderIds.size > r.capacity).length;

  const ordLat = [...metrics.orderLatenciesMs].sort((a, b) => a - b);
  const locLat = [...metrics.locationLatenciesMs].sort((a, b) => a - b);

  const report = {
    baseUrl: BASE_URL,
    runId,
    durationSec: Number(totalSec.toFixed(2)),
    actors: { riders: RIDERS, restaurants: RESTAURANTS, customers: CUSTOMERS, riderCapacity: RIDER_CAPACITY },
    ordersTarget: ORDERS,
    ordersCreated: metrics.ordersCreated,
    paymentsSucceeded: metrics.paymentsSucceeded,
    ordersReady: metrics.ordersReady,
    offersAccepted: metrics.offersAccepted,
    offerAcceptConflicts: metrics.offerAcceptConflicts,
    errors: metrics.errors,
    safetyChecks: {
      doubleAssignments,
      maxActivePerRider,
      capacityOverflows,
    },
    orderLatencyMs: {
      p50: Number(percentile(ordLat, 50).toFixed(2)),
      p95: Number(percentile(ordLat, 95).toFixed(2)),
      p99: Number(percentile(ordLat, 99).toFixed(2)),
    },
    locationPingLatencyMs: {
      pingsSent: locLat.length,
      p50: Number(percentile(locLat, 50).toFixed(2)),
      p95: Number(percentile(locLat, 95).toFixed(2)),
    },
  };

  console.log(JSON.stringify(report, null, 2));
  process.exit(doubleAssignments > 0 || capacityOverflows > 0 ? 1 : 0);
}

main().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
