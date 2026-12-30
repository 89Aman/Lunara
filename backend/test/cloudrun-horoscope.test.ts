import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { loadConfig } from '../src/config.js';
import { CLOUD_RUN_POOL_DEFAULTS, createDatabasePool } from '../src/db/pool.js';
import { createHoroscopeService } from '../src/services/horoscope.js';
import { createTestContext } from './helpers/test-env.js';

describe('Cloud Run optimization, Cache-Control headers, and /v1/horoscope', () => {
  it('applies low-latency, low-memory Cloud Run defaults for pg pool and config', async () => {
    const config = loadConfig({
      DATABASE_URL: 'postgres://user:pass@localhost:5432/stardust',
      SUPABASE_URL: 'https://example.supabase.co'
    });

    assert.equal(config.dbPoolMax, 5);
    assert.equal(config.dbIdleTimeoutMs, 10_000);
    assert.equal(config.dbConnectionTimeoutMs, 3_000);
    assert.equal(CLOUD_RUN_POOL_DEFAULTS.max, 5);
    assert.equal(CLOUD_RUN_POOL_DEFAULTS.min, 0);
    assert.equal(CLOUD_RUN_POOL_DEFAULTS.idleTimeoutMillis, 10_000);
    assert.equal(CLOUD_RUN_POOL_DEFAULTS.connectionTimeoutMillis, 3_000);

    assert.ok(config.databaseUrl);
    const pool = createDatabasePool({
      connectionString: config.databaseUrl
    });
    assert.equal(pool.options.max, 5);
    assert.equal(pool.options.min, 0);
    assert.equal(pool.options.idleTimeoutMillis, 10_000);
    assert.equal(pool.options.connectionTimeoutMillis, 3_000);
    assert.equal(pool.options.allowExitOnIdle, true);
    await pool.end();
  });

  it('sets Cache-Control headers on public and private routes', async () => {
    const ctx = await createTestContext({
      androidAppPackageName: 'com.stardust.tracker',
      androidAppSha256CertFingerprints: ['AA:BB:CC:DD']
    });
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    const healthRes = await ctx.app.inject({ method: 'GET', url: '/healthz' });
    assert.equal(healthRes.statusCode, 200);
    assert.equal(healthRes.headers['cache-control'], 'no-store');

    const assetLinksRes = await ctx.app.inject({
      method: 'GET',
      url: '/.well-known/assetlinks.json'
    });
    assert.equal(assetLinksRes.statusCode, 200);
    assert.equal(assetLinksRes.headers['cache-control'], 'public, max-age=3600');

    const inviteRes = await ctx.app.inject({ method: 'GET', url: '/invite' });
    assert.equal(inviteRes.statusCode, 200);
    assert.equal(inviteRes.headers['cache-control'], 'no-store');

    const bootstrapRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(bootstrapRes.statusCode, 200);
    assert.equal(bootstrapRes.headers['cache-control'], 'private, no-cache');
    assert.ok(typeof bootstrapRes.headers.etag === 'string' && bootstrapRes.headers.etag.startsWith('W/"v'));

    const carePrefsRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/care/preferences',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(carePrefsRes.statusCode, 200);
    assert.equal(carePrefsRes.headers['cache-control'], 'no-store');

    await ctx.app.close();
  });

  it('caches GET /v1/horoscope per UTC day + sign, evicts stale days, and validates sign', async () => {
    let currentNow = new Date('2026-06-15T12:00:00.000Z');
    let fetchCalls = 0;

    const horoscopeService = createHoroscopeService({
      now: () => currentNow,
      fetcher: async (sign) => {
        fetchCalls += 1;
        return {
          date: currentNow.toISOString().slice(0, 10),
          text: `Daily insight #${fetchCalls} for ${sign}`
        };
      }
    });

    const ctx = await createTestContext({
      now: currentNow,
      horoscopeService
    });
    const token = await ctx.mintToken({ sub: randomUUID() });

    // Unauthenticated request is rejected.
    const unauthRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=aries'
    });
    assert.equal(unauthRes.statusCode, 401);

    // Invalid sign returns 400 with no-store.
    const invalidRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=ophiuchus',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(invalidRes.statusCode, 400);
    assert.equal(invalidRes.headers['cache-control'], 'no-store');

    // First call fetches from upstream and caches for the UTC day.
    const firstRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=%20Aries%20',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(firstRes.statusCode, 200);
    assert.equal(firstRes.headers['cache-control'], 'private, max-age=3600');
    assert.deepEqual(firstRes.json().horoscope, {
      sign: 'aries',
      date: '2026-06-15',
      text: 'Daily insight #1 for aries',
      source: 'live',
      cached: false
    });
    assert.equal(fetchCalls, 1);

    // Second call on same UTC day hits in-memory cache.
    const secondRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=aries',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(secondRes.statusCode, 200);
    assert.equal(secondRes.headers['cache-control'], 'private, max-age=3600');
    assert.deepEqual(secondRes.json().horoscope, {
      sign: 'aries',
      date: '2026-06-15',
      text: 'Daily insight #1 for aries',
      source: 'live',
      cached: true
    });
    assert.equal(fetchCalls, 1);

    // Next UTC day refreshes cache.
    currentNow = new Date('2026-06-16T00:05:00.000Z');
    ctx.setNow(currentNow);
    const freshToken = await ctx.mintToken({ sub: randomUUID() });
    const nextDayRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=aries',
      headers: { authorization: `Bearer ${freshToken}` }
    });
    assert.equal(nextDayRes.statusCode, 200);
    assert.deepEqual(nextDayRes.json().horoscope, {
      sign: 'aries',
      date: '2026-06-16',
      text: 'Daily insight #2 for aries',
      source: 'live',
      cached: false
    });
    assert.equal(fetchCalls, 2);

    await ctx.app.close();
  });

  it('returns graceful fallback when horoscope upstream fails and recovers when upstream is healthy', async () => {
    let shouldFail = true;
    const horoscopeService = createHoroscopeService({
      now: () => new Date('2026-06-15T12:00:00.000Z'),
      fetcher: async (sign) => {
        if (shouldFail) {
          throw new Error('Upstream timeout');
        }
        return {
          date: '2026-06-15',
          text: `Live horoscope for ${sign}`
        };
      }
    });

    const ctx = await createTestContext({ horoscopeService });
    const token = await ctx.mintToken({ sub: randomUUID() });

    const fallbackRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=pisces',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(fallbackRes.statusCode, 200);
    assert.equal(fallbackRes.headers['cache-control'], 'no-store');
    const fallbackBody = fallbackRes.json().horoscope;
    assert.equal(fallbackBody.sign, 'pisces');
    assert.equal(fallbackBody.date, '2026-06-15');
    assert.equal(fallbackBody.source, 'fallback');
    assert.equal(fallbackBody.cached, false);
    assert.ok(typeof fallbackBody.text === 'string' && fallbackBody.text.length > 0);

    // Subsequent call recovers when upstream is healthy again.
    shouldFail = false;
    const recoveredRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/horoscope?sign=pisces',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(recoveredRes.statusCode, 200);
    assert.equal(recoveredRes.headers['cache-control'], 'private, max-age=3600');
    assert.deepEqual(recoveredRes.json().horoscope, {
      sign: 'pisces',
      date: '2026-06-15',
      text: 'Live horoscope for pisces',
      source: 'live',
      cached: false
    });

    await ctx.app.close();
  });
});
