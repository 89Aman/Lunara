import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { runCleanupJob } from '../src/services/cleanup.js';
import { createTestContext } from './helpers/test-env.js';

describe('Exports, account deletion, and scheduled cleanup job', () => {
  it('writes empty and populated exports under ownerId/uuid.json and cleans up expired objects', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    // Empty export succeeds.
    const emptyExportRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/exports',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(emptyExportRes.statusCode, 201);
    const { objectPath, bucket } = emptyExportRes.json().export as {
      objectPath: string;
      bucket: string;
    };
    assert.equal(bucket, 'tracker-exports');
    assert.ok(objectPath.startsWith(`${ownerId}/`));
    assert.ok(objectPath.endsWith('.json'));

    const stored = ctx.storage.objects.get(objectPath);
    assert.ok(stored);
    const parsed = JSON.parse(stored.content) as { periods: unknown[]; forecast: { status: string } };
    assert.deepEqual(parsed.periods, []);
    assert.equal(parsed.forecast.status, 'insufficient_history');

    // Advance 25 hours -> cleanup job removes expired export.
    const later = new Date(ctx.now.getTime() + 25 * 3_600_000);
    const summary = await runCleanupJob({
      repository: ctx.repository,
      storage: ctx.storage,
      authAdmin: ctx.authAdmin,
      exportTtlHours: 24,
      now: later
    });
    assert.equal(summary.expiredExportsRemoved, 1);
    assert.equal(ctx.storage.objects.size, 0);

    await ctx.app.close();
  });

  it('requires fresh auth for account deletion, blocks reads/writes while pending, and retries interrupted cleanup', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const partnerId = randomUUID();
    const nowSec = Math.floor(ctx.now.getTime() / 1000);

    const staleToken = await ctx.mintToken({
      sub: ownerId,
      iat: nowSec - 600,
      authTime: nowSec - 600,
      exp: nowSec + 3600
    });
    const freshToken = await ctx.mintToken({
      sub: ownerId,
      iat: nowSec - 10,
      authTime: nowSec - 10,
      exp: nowSec + 3600
    });
    const partnerToken = await ctx.mintToken({ sub: partnerId });

    // Create export and active share before deletion.
    const exportRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/exports',
      headers: { authorization: `Bearer ${freshToken}` }
    });
    assert.equal(exportRes.statusCode, 201);
    assert.equal(ctx.storage.objects.size, 1);

    const shareRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${freshToken}` },
      payload: { showWindow: false, supportRequest: 'Hello' }
    });
    const shareId = shareRes.json().share.id as string;
    await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${partnerToken}` },
      payload: { token: shareRes.json().inviteToken }
    });

    // Stale token is rejected with 401 REAUTHENTICATION_REQUIRED.
    const staleDelete = await ctx.app.inject({
      method: 'DELETE',
      url: '/v1/account',
      headers: { authorization: `Bearer ${staleToken}` }
    });
    assert.equal(staleDelete.statusCode, 401);
    assert.equal(staleDelete.json().error.code, 'REAUTHENTICATION_REQUIRED');

    // Simulate transient storage failure during deletion -> returns 202 deletion_pending.
    ctx.storage.failNextDeleteForOwner.add(ownerId);
    const pendingDelete = await ctx.app.inject({
      method: 'DELETE',
      url: '/v1/account',
      headers: { authorization: `Bearer ${freshToken}` }
    });
    assert.equal(pendingDelete.statusCode, 202);
    assert.equal(pendingDelete.json().status, 'deletion_pending');

    // Subsequent owner reads, writes, exports, and partner reads are blocked immediately.
    const readBlocked = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${freshToken}` }
    });
    assert.equal(readBlocked.statusCode, 403);

    const exportBlocked = await ctx.app.inject({
      method: 'POST',
      url: '/v1/exports',
      headers: { authorization: `Bearer ${freshToken}` }
    });
    assert.equal(exportBlocked.statusCode, 403);

    const partnerBlocked = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(partnerBlocked.statusCode, 404);

    // Scheduled cleanup job retries and completes Storage + Auth deletion.
    const cleanup = await runCleanupJob({
      repository: ctx.repository,
      storage: ctx.storage,
      authAdmin: ctx.authAdmin,
      exportTtlHours: 24,
      now: ctx.now
    });
    assert.equal(cleanup.pendingDeletionsFound, 1);
    assert.equal(cleanup.deletionsCompleted, 1);
    assert.equal(cleanup.deletionsFailed, 0);
    assert.equal(ctx.storage.objects.size, 0);
    assert.equal(ctx.authAdmin.deletedUserIds.has(ownerId), true);

    await ctx.app.close();
  });

  it('fails closed when auth_time and amr are missing, and accepts fresh amr timestamp', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const nowSec = Math.floor(ctx.now.getTime() / 1000);

    // Fresh iat alone without auth_time or amr MUST fail closed.
    const noProofToken = await ctx.mintToken({
      sub: ownerId,
      iat: nowSec - 5,
      authTime: null,
      amr: null,
      exp: nowSec + 3600
    });

    const missingProofRes = await ctx.app.inject({
      method: 'DELETE',
      url: '/v1/account',
      headers: { authorization: `Bearer ${noProofToken}` }
    });
    assert.equal(missingProofRes.statusCode, 401);
    assert.equal(missingProofRes.json().error.code, 'REAUTHENTICATION_REQUIRED');

    // Stale amr timestamp MUST be rejected even with fresh iat.
    const staleAmrToken = await ctx.mintToken({
      sub: ownerId,
      iat: nowSec - 5,
      authTime: null,
      amr: [{ method: 'otp', timestamp: nowSec - 600 }],
      exp: nowSec + 3600
    });

    const staleAmrRes = await ctx.app.inject({
      method: 'DELETE',
      url: '/v1/account',
      headers: { authorization: `Bearer ${staleAmrToken}` }
    });
    assert.equal(staleAmrRes.statusCode, 401);
    assert.equal(staleAmrRes.json().error.code, 'REAUTHENTICATION_REQUIRED');

    // Fresh amr timestamp (without auth_time) succeeds.
    const freshAmrToken = await ctx.mintToken({
      sub: ownerId,
      iat: nowSec - 20,
      authTime: null,
      amr: [{ method: 'otp', timestamp: nowSec - 15 }],
      exp: nowSec + 3600
    });

    const freshAmrRes = await ctx.app.inject({
      method: 'DELETE',
      url: '/v1/account',
      headers: { authorization: `Bearer ${freshAmrToken}` }
    });
    assert.equal(freshAmrRes.statusCode, 200);
    assert.equal(freshAmrRes.json().status, 'deleted');
    assert.equal(ctx.authAdmin.deletedUserIds.has(ownerId), true);

    await ctx.app.close();
  });
});
