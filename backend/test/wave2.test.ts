import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { createTestContext } from './helpers/test-env.js';

describe('Wave 2: onboarding, forecast, care sharing, and public Android endpoints', () => {
  it('completes onboarding transactionally once, retains prior starts, and feeds usualCycleLength into forecast', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    // Initial GET /v1/onboarding returns incomplete state.
    const initial = await ctx.app.inject({
      method: 'GET',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(initial.statusCode, 200);
    assert.deepEqual(initial.json(), {
      completed: false,
      usualCycleLength: null,
      irregularMode: false
    });

    // Log a prior period start before onboarding.
    const priorId = randomUUID();
    const priorRes = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${priorId}`,
      headers: { authorization: `Bearer ${token}` },
      payload: { startsOn: '2026-04-01', endsOn: '2026-04-05', expectedRevision: 0 }
    });
    assert.equal(priorRes.statusCode, 201);

    // Invalid timezone is rejected with 400.
    const badTz = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${token}` },
      payload: { usualCycleLength: 29, startDate: '2026-05-01', timeZone: 'Mars/Olympus' }
    });
    assert.equal(badTz.statusCode, 400);

    // Concurrent PUT /v1/onboarding calls -> exactly one succeeds (200), the other gets 409.
    const [put1, put2] = await Promise.all([
      ctx.app.inject({
        method: 'PUT',
        url: '/v1/onboarding',
        headers: { authorization: `Bearer ${token}` },
        payload: { usualCycleLength: 29, startDate: '2026-05-01', timeZone: 'Asia/Kolkata' }
      }),
      ctx.app.inject({
        method: 'PUT',
        url: '/v1/onboarding',
        headers: { authorization: `Bearer ${token}` },
        payload: { usualCycleLength: 31, startDate: '2026-05-02', timeZone: 'Asia/Kolkata' }
      })
    ]);

    const statuses = [put1.statusCode, put2.statusCode].sort();
    assert.deepEqual(statuses, [200, 409]);

    // Prior start is retained alongside onboarding start.
    const periodsRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(periodsRes.statusCode, 200);
    const starts = (periodsRes.json().periods as Array<{ startsOn: string }>).map(
      (p) => p.startsOn
    );
    assert.equal(starts.length, 2);
    assert.ok(starts.includes('2026-04-01'));

    // GET /v1/onboarding reflects completed state.
    const after = await ctx.app.inject({
      method: 'GET',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(after.statusCode, 200);
    assert.equal(after.json().completed, true);

    // Forecast works with 1 interval (2 starts) and omits range (<3 intervals).
    const forecastRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/forecast',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(forecastRes.statusCode, 200);
    const forecast = forecastRes.json().forecast;
    assert.equal(forecast.status, 'ready');
    assert.equal(forecast.observedIntervals, 1);
    assert.equal(forecast.windowStartOn, null);
    assert.equal(forecast.windowEndOn, null);

    await ctx.app.close();
  });

  it('computes forecast from 1 confirmed start plus usualCycleLength without range', async () => {
    const ctx = await createTestContext();
    const ownerId = randomUUID();
    const token = await ctx.mintToken({ sub: ownerId });

    const putRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${token}` },
      payload: { usualCycleLength: 30, startDate: '2026-06-01' }
    });
    assert.equal(putRes.statusCode, 200);

    const forecastRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/forecast',
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(forecastRes.statusCode, 200);
    assert.deepEqual(forecastRes.json().forecast, {
      status: 'ready',
      latestStartOn: '2026-06-01',
      predictedStartOn: '2026-07-01',
      windowStartOn: null,
      windowEndOn: null,
      medianIntervalDays: 30,
      shortestIntervalDays: null,
      longestIntervalDays: null,
      observedStarts: 1,
      observedIntervals: 0
    });

    await ctx.app.close();
  });

  it('serves GET /v1/shared/:id/care with explicit consent, timezone 7-day window, preferences, verified Blinkit URLs, no health dates, and immediate stop', async () => {
    // 2026-06-15T20:00:00Z is 2026-06-16 01:30 in Asia/Kolkata (+05:30).
    const ctx = await createTestContext({
      now: new Date('2026-06-15T20:00:00.000Z')
    });
    const ownerId = randomUUID();
    const partnerId = randomUUID();
    const ownerToken = await ctx.mintToken({ sub: ownerId });
    const partnerToken = await ctx.mintToken({ sub: partnerId });

    // Complete onboarding with tracker timezone Asia/Kolkata and startDate = 2026-06-16 (today in Kolkata, future in UTC!).
    const onboardRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { usualCycleLength: 28, startDate: '2026-06-16', timeZone: 'Asia/Kolkata' }
    });
    assert.equal(onboardRes.statusCode, 200);

    // Share with showWindow only -> showCare defaults off.
    const noCareShareRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true }
    });
    assert.equal(noCareShareRes.statusCode, 201);
    assert.equal(noCareShareRes.json().share.showCare, false);

    // Create care-enabled share and redeem.
    const createRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showCare: true }
    });
    assert.equal(createRes.statusCode, 201);
    const { share, inviteToken } = createRes.json() as {
      share: { id: string; showCare: boolean };
      inviteToken: string;
    };
    assert.equal(share.showCare, true);

    const redeemRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${partnerToken}` },
      payload: { token: inviteToken }
    });
    assert.equal(redeemRes.statusCode, 200);
    assert.equal(redeemRes.json().share.id, share.id);
    assert.equal(redeemRes.json().share.showCare, true);

    // Works without preferences: returns all 3 verified Blinkit products, no health dates.
    const careRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(careRes.statusCode, 200);
    assert.equal(careRes.headers['cache-control'], 'no-store');
    const careBody = careRes.json() as {
      active: boolean;
      products: Array<{ id: string; name: string; packSize: string; category: string; url: string }>;
    };
    assert.equal(careBody.active, true);
    assert.deepEqual(Object.keys(careBody).sort(), ['active', 'products']);
    assert.equal(JSON.stringify(careBody).includes('2026-06-16'), false);
    assert.deepEqual(careBody.products, [
      {
        id: '19501',
        name: 'Amul dark chocolate',
        packSize: '150 g',
        category: 'chocolate',
        url: 'https://blinkit.com/prn/product/prid/19501'
      },
      {
        id: '20227',
        name: 'Whisper Ultra Sanitary pads',
        packSize: '15 pcs',
        category: 'pads',
        url: 'https://blinkit.com/prn/product/prid/20227'
      },
      {
        id: '480464',
        name: 'Hicks C-19 Comfort hot water bag',
        packSize: '1 pc',
        category: 'heat',
        url: 'https://blinkit.com/prn/product/prid/480464'
      }
    ]);

    // Preferences hide a category.
    const prefRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/care/preferences',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { hiddenCategories: ['chocolate'] }
    });
    assert.equal(prefRes.statusCode, 200);
    assert.deepEqual(prefRes.json(), { hiddenCategories: ['chocolate'] });

    const filteredCare = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(filteredCare.statusCode, 200);
    assert.equal(filteredCare.json().active, true);
    assert.deepEqual(
      (filteredCare.json().products as Array<{ id: string }>).map((p) => p.id),
      ['20227', '480464']
    );

    // Day 6 (7th local-calendar day: 2026-06-22 in Asia/Kolkata) is still active.
    ctx.setNow(new Date('2026-06-22T12:00:00.000Z'));
    const freshPartner1 = await ctx.mintToken({ sub: partnerId });
    const day6Res = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${freshPartner1}` }
    });
    assert.equal(day6Res.statusCode, 200);
    assert.equal(day6Res.json().active, true);

    // Day 7 (8th local-calendar day: 2026-06-23 in Asia/Kolkata) is inactive.
    ctx.setNow(new Date('2026-06-22T20:00:00.000Z')); // 2026-06-23 01:30 IST
    const freshPartner2 = await ctx.mintToken({ sub: partnerId });
    const day7Res = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${freshPartner2}` }
    });
    assert.equal(day7Res.statusCode, 200);
    assert.deepEqual(day7Res.json(), { active: false, products: [] });

    // Future start date is inactive.
    ctx.setNow(new Date('2026-06-15T12:00:00.000Z')); // 2026-06-15 17:30 IST, start is 2026-06-16
    const freshPartner3 = await ctx.mintToken({ sub: partnerId });
    const futureRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${freshPartner3}` }
    });
    assert.equal(futureRes.statusCode, 200);
    assert.deepEqual(futureRes.json(), { active: false, products: [] });

    // Ended period is inactive.
    ctx.setNow(new Date('2026-06-17T12:00:00.000Z'));
    const freshOwner = await ctx.mintToken({ sub: ownerId });
    const freshPartner4 = await ctx.mintToken({ sub: partnerId });
    const ownerPeriods = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${freshOwner}` }
    });
    const period = ownerPeriods.json().periods[0] as { id: string; revision: number };
    await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${period.id}`,
      headers: { authorization: `Bearer ${freshOwner}` },
      payload: {
        startsOn: '2026-06-16',
        endsOn: '2026-06-17',
        expectedRevision: period.revision,
        deleted: false
      }
    });
    const endedRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${freshPartner4}` }
    });
    assert.equal(endedRes.statusCode, 200);
    assert.deepEqual(endedRes.json(), { active: false, products: [] });

    // Revoking share stops access immediately (404).
    const revokeRes = await ctx.app.inject({
      method: 'DELETE',
      url: `/v1/shares/${share.id}`,
      headers: { authorization: `Bearer ${freshOwner}` }
    });
    assert.equal(revokeRes.statusCode, 200);

    const afterRevoke = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${share.id}/care`,
      headers: { authorization: `Bearer ${freshPartner4}` }
    });
    assert.equal(afterRevoke.statusCode, 404);

    await ctx.app.close();
  });

  it('serves public /invite fallback and /.well-known/assetlinks.json from env config', async () => {
    const ctx = await createTestContext({
      androidAppPackageName: 'com.stardust.tracker',
      androidAppSha256CertFingerprints: ['AA:BB:CC:DD'],
      inviteFallbackDownloadUrl: 'https://play.google.com/store/apps/details?id=com.stardust.tracker',
      appPublicName: 'Stardust'
    });

    const assetLinks = await ctx.app.inject({
      method: 'GET',
      url: '/.well-known/assetlinks.json'
    });
    assert.equal(assetLinks.statusCode, 200);
    assert.deepEqual(assetLinks.json(), [
      {
        relation: ['delegate_permission/common.handle_all_urls'],
        target: {
          namespace: 'android_app',
          package_name: 'com.stardust.tracker',
          sha256_cert_fingerprints: ['AA:BB:CC:DD']
        }
      }
    ]);

    const inviteRes = await ctx.app.inject({
      method: 'GET',
      url: '/invite?token=SECRET_SHOULD_NOT_ECHO'
    });
    assert.equal(inviteRes.statusCode, 200);
    assert.equal(inviteRes.headers['cache-control'], 'no-store');
    assert.equal(inviteRes.headers['referrer-policy'], 'no-referrer');
    assert.ok(inviteRes.body.includes('Stardust'));
    assert.ok(
      inviteRes.body.includes('https://play.google.com/store/apps/details?id=com.stardust.tracker')
    );
    assert.equal(inviteRes.body.includes('SECRET_SHOULD_NOT_ECHO'), false);

    await ctx.app.close();
  });
});
