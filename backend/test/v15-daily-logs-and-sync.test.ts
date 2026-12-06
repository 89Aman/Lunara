import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { Writable } from 'node:stream';
import { describe, it } from 'node:test';
import { runCleanupJob } from '../src/services/cleanup.js';
import { createTestContext } from './helpers/test-env.js';

describe('Lunara v1.5.0: daily check-in logs, irregular mode, ETag/304 sync, exports, and purge', () => {
  it('supports daily log CRUD, optimistic concurrency conflicts, and bounded date-range queries', async () => {
    const fixedNow = new Date('2026-06-15T12:00:00.000Z');
    const ctx = await createTestContext({ now: fixedNow });
    const ownerId = randomUUID();
    const otherOwnerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });
    const otherToken = await ctx.mintToken({ sub: otherOwnerId });

    // Create a daily log (201) with bitmasks, tags, and note.
    const createRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-15',
      headers: { authorization: `Bearer ${token}` },
      payload: {
        flow: 1,
        pain: 2,
        moodMask: 1 | 8,
        symptomMask: 1 | 4 | 16,
        customTags: ['  tea  ', 'walk', 'tea'],
        note: '  Gentle spotting today  ',
        expectedRevision: 0,
        deleted: false
      }
    });
    assert.equal(createRes.statusCode, 201);
    const createdBody = createRes.json();
    assert.equal(createdBody.syncVersion, 2);
    assert.deepEqual(createdBody.dailyLog, {
      logDate: '2026-06-15',
      flow: 1,
      pain: 2,
      moodMask: 9,
      symptomMask: 21,
      customTags: ['tea', 'walk'],
      note: 'Gentle spotting today',
      revision: 1,
      deleted: false,
      updatedAt: fixedNow.toISOString()
    });

    // Stale expectedRevision returns 409 REVISION_CONFLICT with current record.
    const conflictRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-15',
      headers: { authorization: `Bearer ${token}` },
      payload: {
        flow: 3,
        pain: 3,
        moodMask: 0,
        symptomMask: 0,
        customTags: [],
        note: null,
        expectedRevision: 0,
        deleted: false
      }
    });
    assert.equal(conflictRes.statusCode, 409);
    assert.equal(conflictRes.json().error.code, 'REVISION_CONFLICT');
    assert.equal(conflictRes.json().current.revision, 1);

    // Non-existent log with expectedRevision > 0 returns 409 with current: null.
    const missingConflict = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-14',
      headers: { authorization: `Bearer ${token}` },
      payload: {
        flow: 0,
        pain: 0,
        moodMask: 0,
        symptomMask: 0,
        customTags: [],
        note: null,
        expectedRevision: 2,
        deleted: false
      }
    });
    assert.equal(missingConflict.statusCode, 409);
    assert.equal(missingConflict.json().current, null);

    // Update with matching expectedRevision succeeds (200) and bumps revision + syncVersion.
    const updateRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-15',
      headers: { authorization: `Bearer ${token}` },
      payload: {
        flow: 2,
        pain: 1,
        moodMask: 2,
        symptomMask: 8,
        customTags: ['rest'],
        note: null,
        expectedRevision: 1,
        deleted: false
      }
    });
    assert.equal(updateRes.statusCode, 200);
    assert.equal(updateRes.json().dailyLog.revision, 2);
    assert.equal(updateRes.json().dailyLog.flow, 2);
    assert.equal(updateRes.json().syncVersion, 3);

    // Add an older log outside 180 days (2025-10-01).
    const oldRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2025-10-01',
      headers: { authorization: `Bearer ${token}` },
      payload: {
        flow: 3,
        pain: 0,
        moodMask: 0,
        symptomMask: 0,
        customTags: [],
        note: null,
        expectedRevision: 0,
        deleted: false
      }
    });
    assert.equal(oldRes.statusCode, 201);

    // Default GET /v1/daily-logs returns last 180 days only (excludes 2025-10-01).
    const defaultList = await ctx.app.inject({
      method: 'GET',
      url: '/v1/daily-logs',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(defaultList.statusCode, 200);
    assert.equal(defaultList.json().dailyLogs.length, 1);
    assert.equal(defaultList.json().dailyLogs[0].logDate, '2026-06-15');

    // Explicit range within 400 days includes both.
    const wideList = await ctx.app.inject({
      method: 'GET',
      url: '/v1/daily-logs?from=2025-09-01&to=2026-06-15',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(wideList.statusCode, 200);
    assert.deepEqual(
      (wideList.json().dailyLogs as Array<{ logDate: string }>).map((d) => d.logDate),
      ['2026-06-15', '2025-10-01']
    );

    // Range > 400 days is rejected (400).
    const tooWide = await ctx.app.inject({
      method: 'GET',
      url: '/v1/daily-logs?from=2025-01-01&to=2026-06-15',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(tooWide.statusCode, 400);

    // Inverted range is rejected (400).
    const inverted = await ctx.app.inject({
      method: 'GET',
      url: '/v1/daily-logs?from=2026-06-15&to=2026-06-01',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(inverted.statusCode, 400);

    // Validation rejects out-of-range flow, pain, tags > 10, note > 500, invalid date.
    const badDate = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-02-30',
      headers: { authorization: `Bearer ${token}` },
      payload: { expectedRevision: 0 }
    });
    assert.equal(badDate.statusCode, 400);

    const badPayload = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-10',
      headers: { authorization: `Bearer ${token}` },
      payload: {
        flow: 5,
        pain: 0,
        moodMask: 0,
        symptomMask: 0,
        customTags: [],
        note: null,
        expectedRevision: 0
      }
    });
    assert.equal(badPayload.statusCode, 400);

    // Owner isolation: other user sees 0 logs.
    const otherList = await ctx.app.inject({
      method: 'GET',
      url: '/v1/daily-logs?from=2025-09-01&to=2026-06-15',
      headers: { authorization: `Bearer ${otherToken}` }
    });
    assert.equal(otherList.statusCode, 200);
    assert.deepEqual(otherList.json().dailyLogs, []);

    await ctx.app.close();
  });

  it('updates profile settings (irregularMode, usualCycleLength, timeZone) and bumps syncVersion', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    // Empty body is rejected.
    const emptyPatch = await ctx.app.inject({
      method: 'PATCH',
      url: '/v1/profile/settings',
      headers: { authorization: `Bearer ${token}` },
      payload: {}
    });
    assert.equal(emptyPatch.statusCode, 400);

    // Invalid timezone is rejected.
    const badTz = await ctx.app.inject({
      method: 'PATCH',
      url: '/v1/profile/settings',
      headers: { authorization: `Bearer ${token}` },
      payload: { timeZone: 'Not/A_Zone' }
    });
    assert.equal(badTz.statusCode, 400);

    // Enable irregularMode and set usualCycleLength.
    const patch1 = await ctx.app.inject({
      method: 'PATCH',
      url: '/v1/profile/settings',
      headers: { authorization: `Bearer ${token}` },
      payload: { irregularMode: true, usualCycleLength: 35, timeZone: 'Asia/Kolkata' }
    });
    assert.equal(patch1.statusCode, 200);
    assert.deepEqual(patch1.json(), {
      onboarding: {
        completed: false,
        usualCycleLength: 35,
        irregularMode: true
      },
      syncVersion: 2
    });

    // Clear usualCycleLength explicitly to null while preserving irregularMode.
    const patch2 = await ctx.app.inject({
      method: 'PATCH',
      url: '/v1/profile/settings',
      headers: { authorization: `Bearer ${token}` },
      payload: { usualCycleLength: null }
    });
    assert.equal(patch2.statusCode, 200);
    assert.deepEqual(patch2.json(), {
      onboarding: {
        completed: false,
        usualCycleLength: null,
        irregularMode: true
      },
      syncVersion: 3
    });

    await ctx.app.close();
  });

  it('returns ETag and 304 Not Modified on GET /v1/bootstrap and invalidates on every write', async () => {
    const fixedNow = new Date('2026-06-15T12:00:00.000Z');
    const ctx = await createTestContext({ now: fixedNow });
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    // Initial bootstrap returns syncVersion 1 and ETag W/"v1".
    const boot1 = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(boot1.statusCode, 200);
    assert.equal(boot1.headers.etag, 'W/"v1"');
    assert.equal(boot1.headers['cache-control'], 'private, no-cache');
    assert.equal(boot1.json().syncVersion, 1);
    assert.deepEqual(boot1.json().dailyLogs, []);

    // Conditional request with matching ETag returns 304 Not Modified.
    const notMod1 = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: {
        authorization: `Bearer ${token}`,
        'if-none-match': 'W/"v1"'
      }
    });
    assert.equal(notMod1.statusCode, 304);
    assert.equal(notMod1.headers.etag, 'W/"v1"');
    assert.equal(notMod1.headers['cache-control'], 'private, no-cache');
    assert.equal(notMod1.body, '');

    // Write 1: completeOnboarding -> bumps to v2.
    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${token}` },
      payload: { usualCycleLength: 28, startDate: '2026-06-01', timeZone: 'UTC' }
    });
    const boot2 = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${token}`, 'if-none-match': 'W/"v1"' }
    });
    assert.equal(boot2.statusCode, 200);
    assert.equal(boot2.headers.etag, 'W/"v2"');
    assert.equal(boot2.json().syncVersion, 2);

    // Write 2: upsertPeriod -> v3.
    await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${randomUUID()}`,
      headers: { authorization: `Bearer ${token}` },
      payload: { startsOn: '2026-05-04', endsOn: '2026-05-08', expectedRevision: 0 }
    });
    // Write 3: updateCarePreferences -> v4.
    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/care/preferences',
      headers: { authorization: `Bearer ${token}` },
      payload: { hiddenCategories: ['heat'] }
    });
    // Write 4: createShare -> v5.
    const shareRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${token}` },
      payload: { showWindow: true }
    });
    const shareId = shareRes.json().share.id as string;
    // Write 5: updateShare -> v6.
    await ctx.app.inject({
      method: 'PATCH',
      url: `/v1/shares/${shareId}`,
      headers: { authorization: `Bearer ${token}` },
      payload: { showWindow: true, showCare: true }
    });
    // Write 6: revokeShare -> v7.
    await ctx.app.inject({
      method: 'DELETE',
      url: `/v1/shares/${shareId}`,
      headers: { authorization: `Bearer ${token}` }
    });
    // Write 7: upsertDailyLog -> v8.
    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-15',
      headers: { authorization: `Bearer ${token}` },
      payload: { flow: 2, pain: 1, moodMask: 1, symptomMask: 2, customTags: [], note: null, expectedRevision: 0 }
    });
    // Write 8: updateProfileSettings -> v9.
    await ctx.app.inject({
      method: 'PATCH',
      url: '/v1/profile/settings',
      headers: { authorization: `Bearer ${token}` },
      payload: { irregularMode: true }
    });

    const bootFinal = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${token}`, 'if-none-match': 'W/"v8"' }
    });
    assert.equal(bootFinal.statusCode, 200);
    assert.equal(bootFinal.headers.etag, 'W/"v9"');
    assert.equal(bootFinal.json().syncVersion, 9);
    assert.equal(bootFinal.json().onboarding.irregularMode, true);
    assert.equal(bootFinal.json().dailyLogs.length, 1);

    const notModFinal = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${token}`, 'if-none-match': 'W/"v9"' }
    });
    assert.equal(notModFinal.statusCode, 304);

    await ctx.app.close();
  });

  it('includes dailyLogs in exports, blocks during deletion pending, purges on cleanup, and protects privacy', async () => {
    const chunks: string[] = [];
    const stream = new Writable({
      write(chunk, _encoding, callback) {
        chunks.push(String(chunk));
        callback();
      }
    });

    const fixedNow = new Date('2026-06-15T12:00:00.000Z');
    const ctx = await createTestContext({ now: fixedNow, logLevel: 'info', loggerStream: stream });
    const ownerId = randomUUID();
    const partnerId = randomUUID();
    const nowSec = Math.floor(fixedNow.getTime() / 1000);
    const ownerToken = await ctx.mintToken({
      sub: ownerId,
      iat: nowSec - 10,
      authTime: nowSec - 10,
      exp: nowSec + 3600
    });
    const partnerToken = await ctx.mintToken({ sub: partnerId });

    const secretNote = 'UltraPrivateDailyCheckinNote774411';
    const secretTag = 'PrivateSymptomTag9988';

    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-15',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: {
        flow: 3,
        pain: 4,
        moodMask: 16,
        symptomMask: 32,
        customTags: [secretTag],
        note: secretNote,
        expectedRevision: 0
      }
    });

    // Partner share never exposes daily logs.
    const shareCreate = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, showCare: true }
    });
    const { share, inviteToken } = shareCreate.json() as { share: { id: string }; inviteToken: string };
    await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${partnerToken}` },
      payload: { token: inviteToken }
    });
    const sharedView = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(sharedView.statusCode, 200);
    assert.equal(sharedView.body.includes(secretNote), false);
    assert.equal(sharedView.body.includes(secretTag), false);
    assert.equal(sharedView.body.includes('dailyLogs'), false);

    // Export includes dailyLogs.
    const exportRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/exports',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(exportRes.statusCode, 201);
    const objectPath = exportRes.json().export.objectPath as string;
    const exportedJson = JSON.parse(ctx.storage.objects.get(objectPath)!.content) as {
      dailyLogs: Array<{ logDate: string; note: string | null; customTags: string[] }>;
    };
    assert.equal(exportedJson.dailyLogs.length, 1);
    assert.equal(exportedJson.dailyLogs[0]!.logDate, '2026-06-15');
    assert.equal(exportedJson.dailyLogs[0]!.note, secretNote);
    assert.deepEqual(exportedJson.dailyLogs[0]!.customTags, [secretTag]);

    // Logs must never contain the secret note, tag, or log date from the URL.
    const combinedLogs = chunks.join('');
    assert.equal(combinedLogs.includes(secretNote), false);
    assert.equal(combinedLogs.includes(secretTag), false);
    assert.equal(combinedLogs.includes('2026-06-15'), false);

    // Mark deletion pending -> daily-logs, profile/settings, and bootstrap (even with If-None-Match) return 403.
    await ctx.repository.markAccountDeletionPending(ownerId, fixedNow);
    const blockedGet = await ctx.app.inject({
      method: 'GET',
      url: '/v1/daily-logs',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(blockedGet.statusCode, 403);

    const blockedPut = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/daily-logs/2026-06-14',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { expectedRevision: 0 }
    });
    assert.equal(blockedPut.statusCode, 403);

    const blockedPatch = await ctx.app.inject({
      method: 'PATCH',
      url: '/v1/profile/settings',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { irregularMode: true }
    });
    assert.equal(blockedPatch.statusCode, 403);

    const blockedBoot = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${ownerToken}`, 'if-none-match': 'W/"v2"' }
    });
    assert.equal(blockedBoot.statusCode, 403);

    // Cleanup job purges daily_logs completely.
    const summary = await runCleanupJob({
      repository: ctx.repository,
      storage: ctx.storage,
      authAdmin: ctx.authAdmin,
      exportTtlHours: 24,
      now: fixedNow
    });
    assert.equal(summary.deletionsCompleted, 1);

    const afterPurge = await ctx.repository.listOwnerDailyLogs(ownerId, {
      from: '2026-01-01',
      to: '2026-12-31'
    });
    assert.equal(afterPurge.status, 'ok');
    assert.deepEqual(afterPurge.dailyLogs, []);

    await ctx.app.close();
  });
});
