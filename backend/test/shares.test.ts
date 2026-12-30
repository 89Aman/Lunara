import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { createTestContext } from './helpers/test-env.js';

describe('Sharing invites, redemption, projection, and revocation', () => {
  it('enforces field selection, atomic concurrent redemption, partner projection, and revocation', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const partner1 = randomUUID();
    const partner2 = randomUUID();
    const stranger = randomUUID();

    const ownerToken = await ctx.mintToken({ sub: ownerId });
    const partner1Token = await ctx.mintToken({ sub: partner1 });
    const partner2Token = await ctx.mintToken({ sub: partner2 });
    const strangerToken = await ctx.mintToken({ sub: stranger });

    // Seed 4 starts for owner forecast.
    for (const startsOn of ['2026-01-01', '2026-01-29', '2026-02-26', '2026-03-26']) {
      await ctx.app.inject({
        method: 'PUT',
        url: `/v1/periods/${randomUUID()}`,
        headers: { authorization: `Bearer ${ownerToken}` },
        payload: { startsOn, endsOn: null, expectedRevision: 0 }
      });
    }

    // Reject share with neither field selected.
    const emptyShare = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: false, supportRequest: null }
    });
    assert.equal(emptyShare.statusCode, 400);

    // Create valid share with both fields.
    const createRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, supportRequest: 'Bring tea and a heating pad' }
    });
    assert.equal(createRes.statusCode, 201);
    const { share, inviteToken } = createRes.json() as {
      share: { id: string; expiresAt: string };
      inviteToken: string;
    };
    assert.ok(inviteToken.length >= 43); // 256-bit base64url

    // Self-redemption is rejected.
    const selfRedeem = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { token: inviteToken }
    });
    assert.equal(selfRedeem.statusCode, 404);

    // Concurrent redemption: only one partner succeeds.
    const [r1, r2] = await Promise.all([
      ctx.app.inject({
        method: 'POST',
        url: '/v1/shares/redeem',
        headers: { authorization: `Bearer ${partner1Token}` },
        payload: { token: inviteToken }
      }),
      ctx.app.inject({
        method: 'POST',
        url: '/v1/shares/redeem',
        headers: { authorization: `Bearer ${partner2Token}` },
        payload: { token: inviteToken }
      })
    ]);

    const statuses = [r1.statusCode, r2.statusCode].sort();
    assert.deepEqual(statuses, [200, 404]);
    const winnerToken = r1.statusCode === 200 ? partner1Token : partner2Token;

    // Partner reads shared view: gets Cache-Control: no-store, projected forecast (no latestStartOn), and supportRequest.
    const sharedRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${winnerToken}` }
    });
    assert.equal(sharedRes.statusCode, 200);
    assert.equal(sharedRes.headers['cache-control'], 'no-store');
    const sharedPayload = sharedRes.json().shared;
    assert.equal(sharedPayload.supportRequest, 'Bring tea and a heating pad');
    assert.equal(sharedPayload.forecast.predictedStartOn, '2026-04-23');
    assert.equal('latestStartOn' in sharedPayload.forecast, false);

    // Unrelated account is denied.
    const strangerRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${strangerToken}` }
    });
    assert.equal(strangerRes.statusCode, 404);
    assert.equal(strangerRes.headers['cache-control'], 'no-store');

    // Owner updates share to hide forecast and keep only supportRequest.
    const patchRes = await ctx.app.inject({
      method: 'PATCH',
      url: `/v1/shares/${share.id}`,
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: false, supportRequest: 'Just checking in' }
    });
    assert.equal(patchRes.statusCode, 200);

    const updatedShared = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${winnerToken}` }
    });
    assert.equal(updatedShared.statusCode, 200);
    assert.equal(updatedShared.json().shared.forecast, null);
    assert.equal(updatedShared.json().shared.supportRequest, 'Just checking in');

    // Owner revokes -> takes effect immediately on next read.
    const revokeRes = await ctx.app.inject({
      method: 'DELETE',
      url: `/v1/shares/${share.id}`,
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(revokeRes.statusCode, 200);

    const afterRevoke = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${winnerToken}` }
    });
    assert.equal(afterRevoke.statusCode, 404);

    await ctx.app.close();
  });

  it('allows partner to leave, rejects expired invites, and enforces rate limits', async () => {
    const ctx = await createTestContext({
      rateLimitShareCreateMax: 2,
      rateLimitShareRedeemMax: 2
    });
    const ownerId = randomUUID();
    const partnerId = randomUUID();
    const ownerToken = await ctx.mintToken({ sub: ownerId });
    const partnerToken = await ctx.mintToken({ sub: partnerId });

    // Create 1st invite and let it expire after 24h.
    const invite1 = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, supportRequest: null }
    });
    assert.equal(invite1.statusCode, 201);

    // Create 2nd invite.
    const invite2 = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, supportRequest: null }
    });
    assert.equal(invite2.statusCode, 201);

    // 3rd invite within window hits rate limit (429).
    const invite3 = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, supportRequest: null }
    });
    assert.equal(invite3.statusCode, 429);

    // Partner redeems invite2 then leaves via DELETE /v1/shares/:id.
    const redeem2 = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${partnerToken}` },
      payload: { token: invite2.json().inviteToken }
    });
    assert.equal(redeem2.statusCode, 200);

    const leaveRes = await ctx.app.inject({
      method: 'DELETE',
      url: `/v1/shares/${invite2.json().share.id}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(leaveRes.statusCode, 200);

    // Advance clock 25 hours -> invite1 is expired.
    ctx.setNow(new Date(ctx.now.getTime() + 25 * 3_600_000));
    const freshPartnerToken = await ctx.mintToken({ sub: partnerId });
    const expiredRedeem = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${freshPartnerToken}` },
      payload: { token: invite1.json().inviteToken }
    });
    assert.equal(expiredRedeem.statusCode, 404);

    await ctx.app.close();
  });

  it('accepts bodyless DELETE /v1/shares/:id with Android HttpURLConnection content-types', async () => {
    const ctx = await createTestContext();
    const ownerId = '66666666-6666-4666-8666-666666666666';
    const ownerToken = await ctx.mintToken({ sub: ownerId });

    for (const contentType of [
      'application/x-www-form-urlencoded',
      'application/json; charset=utf-8',
      'text/plain; charset=utf-8'
    ]) {
      const created = await ctx.app.inject({
        method: 'POST',
        url: '/v1/shares',
        headers: { authorization: `Bearer ${ownerToken}` },
        payload: { showWindow: true, showCare: false, supportRequest: null }
      });
      assert.equal(created.statusCode, 201);
      const shareId = created.json().share.id;

      const cancelRes = await ctx.app.inject({
        method: 'DELETE',
        url: `/v1/shares/${shareId}`,
        headers: {
          authorization: `Bearer ${ownerToken}`,
          'content-type': contentType
        }
      });
      assert.equal(cancelRes.statusCode, 200, `Failed for Content-Type: ${contentType}`);
    }

    await ctx.app.close();
  });

  it('lists active partner shares via GET /v1/shared and includes cycle ranges when showWindow is true', async () => {
    const ctx = await createTestContext();
    const ownerId = '77777777-7777-4777-8777-777777777777';
    const partnerId = '88888888-8888-4888-8888-888888888888';
    const ownerToken = await ctx.mintToken({ sub: ownerId });
    const partnerToken = await ctx.mintToken({ sub: partnerId });

    // Owner logs a period and sets usual cycle length.
    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { usualCycleLength: 29, startDate: '2026-06-01' }
    });

    const created = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, showCare: false, supportRequest: 'Bring tea' }
    });
    assert.equal(created.statusCode, 201);
    const { share, inviteToken } = created.json();

    // Partner redeems invite.
    const redeemRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${partnerToken}` },
      payload: { token: inviteToken }
    });
    assert.equal(redeemRes.statusCode, 200);

    // Partner lists active shares via GET /v1/shared.
    const listRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/shared',
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(listRes.statusCode, 200);
    assert.equal(listRes.json().shares.length, 1);
    assert.equal(listRes.json().shares[0].id, share.id);

    // Partner reads enriched shared view.
    const viewRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(viewRes.statusCode, 200);
    const shared = viewRes.json().shared;
    assert.deepEqual(shared.periods, [{ startsOn: '2026-06-01', endsOn: null }]);
    assert.equal(shared.usualCycleLength, 29);
    assert.equal(shared.irregularMode, false);

    // Disable showWindow -> periods omitted/empty.
    await ctx.app.inject({
      method: 'PATCH',
      url: `/v1/shares/${share.id}`,
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: false, showCare: false, supportRequest: 'Bring tea' }
    });

    const hiddenRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(hiddenRes.statusCode, 200);
    assert.deepEqual(hiddenRes.json().shared.periods, []);
    assert.equal(hiddenRes.json().shared.forecast, null);

    await ctx.app.close();
  });
});
