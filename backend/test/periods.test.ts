import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { createTestContext } from './helpers/test-env.js';

describe('Owner periods CRUD & forecast', () => {
  it('creates, edits, tombstones, and returns snapshot with revisions', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });
    const periodId = randomUUID();

    // Create with client-generated UUID and expectedRevision 0.
    const createRes = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${periodId}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-01-05',
        endsOn: '2026-01-09',
        expectedRevision: 0,
        deleted: false
      }
    });
    assert.equal(createRes.statusCode, 201);
    assert.equal(createRes.json().period.revision, 1);

    // Edit with expectedRevision 1.
    const editRes = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${periodId}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-01-05',
        endsOn: '2026-01-10',
        expectedRevision: 1,
        deleted: false
      }
    });
    assert.equal(editRes.statusCode, 200);
    assert.equal(editRes.json().period.revision, 2);
    assert.equal(editRes.json().period.endsOn, '2026-01-10');

    // Stale revision conflict returns 409 with current server row.
    const conflictRes = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${periodId}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-01-05',
        endsOn: '2026-01-11',
        expectedRevision: 1,
        deleted: false
      }
    });
    assert.equal(conflictRes.statusCode, 409);
    assert.equal(conflictRes.json().error.code, 'REVISION_CONFLICT');
    assert.equal(conflictRes.json().current.revision, 2);
    assert.equal(conflictRes.json().current.endsOn, '2026-01-10');

    // Tombstone with expectedRevision 2.
    const tombstoneRes = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${periodId}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-01-05',
        endsOn: '2026-01-10',
        expectedRevision: 2,
        deleted: true
      }
    });
    assert.equal(tombstoneRes.statusCode, 200);
    assert.equal(tombstoneRes.json().period.deleted, true);
    assert.equal(tombstoneRes.json().period.revision, 3);

    // GET /v1/periods includes tombstones and revisions.
    const listRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(listRes.statusCode, 200);
    assert.equal(listRes.json().periods.length, 1);
    assert.equal(listRes.json().periods[0].deleted, true);
    assert.equal(listRes.json().periods[0].revision, 3);

    await ctx.app.close();
  });

  it('rejects overlapping periods and invalid dates', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    // Invalid end date before start date.
    const invalidEnd = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${randomUUID()}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-02-10',
        endsOn: '2026-02-09',
        expectedRevision: 0
      }
    });
    assert.equal(invalidEnd.statusCode, 400);

    // Non-existent leap day.
    const invalidCalendar = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${randomUUID()}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2025-02-29',
        endsOn: null,
        expectedRevision: 0
      }
    });
    assert.equal(invalidCalendar.statusCode, 400);

    // Valid first period.
    const p1 = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${randomUUID()}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-03-01',
        endsOn: '2026-03-05',
        expectedRevision: 0
      }
    });
    assert.equal(p1.statusCode, 201);

    // Overlapping second period -> 409 OVERLAPPING_PERIOD.
    const p2 = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${randomUUID()}`,
      headers: { authorization: `Bearer ${token}` },
      payload: {
        startsOn: '2026-03-04',
        endsOn: '2026-03-08',
        expectedRevision: 0
      }
    });
    assert.equal(p2.statusCode, 409);
    assert.equal(p2.json().error.code, 'OVERLAPPING_PERIOD');

    await ctx.app.close();
  });

  it('isolates data between owners and computes /v1/forecast from latest confirmed starts', async () => {
    const ctx = await createTestContext();
    const ownerA = randomUUID();
    const ownerB = randomUUID();
    const tokenA = await ctx.mintToken({ sub: ownerA });
    const tokenB = await ctx.mintToken({ sub: ownerB });

    const starts = ['2026-01-01', '2026-01-29', '2026-02-26', '2026-03-26'];
    for (const startsOn of starts) {
      const res = await ctx.app.inject({
        method: 'PUT',
        url: `/v1/periods/${randomUUID()}`,
        headers: { authorization: `Bearer ${tokenA}` },
        payload: { startsOn, endsOn: null, expectedRevision: 0 }
      });
      assert.equal(res.statusCode, 201);
    }

    const forecastA = await ctx.app.inject({
      method: 'GET',
      url: '/v1/forecast',
      headers: { authorization: `Bearer ${tokenA}` }
    });
    assert.equal(forecastA.statusCode, 200);
    assert.equal(forecastA.json().forecast.status, 'ready');
    assert.equal(forecastA.json().forecast.predictedStartOn, '2026-04-23');

    // Owner B sees no periods and insufficient history.
    const forecastB = await ctx.app.inject({
      method: 'GET',
      url: '/v1/forecast',
      headers: { authorization: `Bearer ${tokenB}` }
    });
    assert.equal(forecastB.statusCode, 200);
    assert.equal(forecastB.json().forecast.status, 'insufficient_history');
    assert.equal(forecastB.json().forecast.observedStarts, 0);

    await ctx.app.close();
  });
});
