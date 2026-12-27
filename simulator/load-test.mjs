#!/usr/bin/env node
/**
 * Tomato Live - Configurable Load & Latency Simulator (Phase 12)
 * Uses Node.js 22+ built-in fetch (zero extra dependencies).
 *
 * Planning baseline: ~50,000 orders/day (~0.6 req/s average, ~3–5 req/s lunch/dinner peak).
 * Usage:
 *   BASE_URL=http://localhost:8080 REQUESTS=200 CONCURRENCY=20 node simulator/load-test.mjs
 */

const BASE_URL = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const REQUESTS = Number(process.env.REQUESTS || 100);
const CONCURRENCY = Number(process.env.CONCURRENCY || 10);
const TARGET_PATH = process.env.TARGET_PATH || '/api/health';
const AUTH_TOKEN = process.env.AUTH_TOKEN || '';

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1));
  return sorted[idx];
}

async function run() {
  const latencies = [];
  let succeeded = 0;
  let failed = 0;
  let issued = 0;

  const startWall = performance.now();
  const headers = AUTH_TOKEN ? { Authorization: `Bearer ${AUTH_TOKEN}` } : {};

  async function worker() {
    while (true) {
      const i = issued++;
      if (i >= REQUESTS) return;
      const t0 = performance.now();
      try {
        const res = await fetch(`${BASE_URL}${TARGET_PATH}`, { headers });
        const dt = performance.now() - t0;
        latencies.push(dt);
        if (res.ok) succeeded++;
        else failed++;
      } catch {
        latencies.push(performance.now() - t0);
        failed++;
      }
    }
  }

  await Promise.all(Array.from({ length: Math.min(CONCURRENCY, REQUESTS) }, () => worker()));
  const totalMs = performance.now() - startWall;
  latencies.sort((a, b) => a - b);

  const report = {
    target: `${BASE_URL}${TARGET_PATH}`,
    requests: REQUESTS,
    concurrency: CONCURRENCY,
    succeeded,
    failed,
    errorRatePercent: Number(((failed / REQUESTS) * 100).toFixed(2)),
    throughputReqPerSec: Number(((REQUESTS / totalMs) * 1000).toFixed(2)),
    latencyMs: {
      p50: Number(percentile(latencies, 50).toFixed(2)),
      p95: Number(percentile(latencies, 95).toFixed(2)),
      p99: Number(percentile(latencies, 99).toFixed(2)),
      max: Number((latencies[latencies.length - 1] || 0).toFixed(2)),
    },
  };

  console.log(JSON.stringify(report, null, 2));
  process.exit(failed > 0 ? 1 : 0);
}

run();
