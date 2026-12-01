#!/usr/bin/env node
/**
 * TicketDrop AI — Zero-Install Node.js 20+ Flash-Sale Load Test Runner
 *
 * Runs concurrent waves against a live TicketDrop AI stack (API Gateway :8080)
 * without requiring k6 or Docker to be installed locally.
 *
 * Examples:
 *   # 1. Public Catalog Read Stress Test (200 concurrent fans)
 *   node benchmarks/flash-sale-load-test.mjs --mode=catalog --concurrency=200
 *
 *   # 2. Flash-Sale Seat/Standing Lock Contention Test
 *   node benchmarks/flash-sale-load-test.mjs --mode=lock --concurrency=100 --eventId=<UUID> --tierId=<UUID> --token=<JWT>
 */

const args = Object.fromEntries(
  process.argv.slice(2).map((arg) => {
    const [k, v] = arg.replace(/^--/, '').split('=');
    return [k, v ?? 'true'];
  })
);

const BASE_URL = args.baseUrl || 'http://localhost:8080';
const MODE = args.mode || 'catalog';
const CONCURRENCY = Math.max(1, Number(args.concurrency || 100));
const EVENT_ID = args.eventId || '';
const TIER_ID = args.tierId || '';
const SEAT_ID = args.seatId || '';
const TOKEN = args.token || '';

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1);
  return sorted[idx];
}

async function runRequest(i) {
  const start = performance.now();
  try {
    let res;
    if (MODE === 'lock') {
      if (!EVENT_ID || !TOKEN) {
        throw new Error('Lock mode requires --eventId=<UUID> and --token=<JWT>');
      }
      const body = SEAT_ID
        ? { eventId: EVENT_ID, seatIds: [SEAT_ID] }
        : { eventId: EVENT_ID, tierId: TIER_ID, quantity: 1 };

      res = await fetch(`${BASE_URL}/api/v1/bookings/lock`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${TOKEN}`,
        },
        body: JSON.stringify(body),
      });
    } else {
      res = await fetch(`${BASE_URL}/api/v1/events`);
    }

    // Consume response body so keep-alive sockets recycle cleanly
    await res.text();
    const durationMs = performance.now() - start;
    return { status: res.status, durationMs, ok: res.ok };
  } catch (err) {
    return { status: 0, durationMs: performance.now() - start, ok: false, error: err.message };
  }
}

async function main() {
  console.log(`\n🚀 TicketDrop AI Flash-Sale Benchmark`);
  console.log(`   Target      : ${BASE_URL}`);
  console.log(`   Mode        : ${MODE}`);
  console.log(`   Concurrency : ${CONCURRENCY} simultaneous requests\n`);

  const wallStart = performance.now();
  const results = await Promise.all(
    Array.from({ length: CONCURRENCY }, (_, i) => runRequest(i))
  );
  const wallMs = performance.now() - wallStart;

  const statusCounts = {};
  const latencies = [];
  let server5xx = 0;
  let networkErrors = 0;

  for (const r of results) {
    statusCounts[r.status] = (statusCounts[r.status] || 0) + 1;
    latencies.push(r.durationMs);
    if (r.status >= 500) server5xx++;
    if (r.status === 0) networkErrors++;
  }

  latencies.sort((a, b) => a - b);
  const rps = (CONCURRENCY / (wallMs / 1000)).toFixed(1);

  console.log(`📊 Benchmark Results`);
  console.log(`   Total Wall Time : ${wallMs.toFixed(1)} ms (${rps} req/sec)`);
  console.log(`   Latency p50     : ${percentile(latencies, 50).toFixed(1)} ms`);
  console.log(`   Latency p95     : ${percentile(latencies, 95).toFixed(1)} ms`);
  console.log(`   Latency p99     : ${percentile(latencies, 99).toFixed(1)} ms`);
  console.log(`   Status Codes    :`, statusCounts);
  console.log(`   HTTP 5xx Errors : ${server5xx}`);
  console.log(`   Network Errors  : ${networkErrors}\n`);

  if (server5xx > 0 || networkErrors > 0) {
    console.error('❌ Benchmark detected server or network errors.');
    process.exit(1);
  }
  console.log('✅ Zero 5xx errors — system remained stable under spike load.');
}

main().catch((err) => {
  console.error('❌ Benchmark aborted:', err.message);
  process.exit(1);
});

