import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { describe, it } from 'node:test';
import { createTestContext } from './helpers/test-env.js';

describe('Two-account end-to-end journey (owner + partner)', () => {
  it('verifies signup, onboarding, invite, logging, forecast updates, care suggestions, preferences, and revocation', async () => {
    const fixedNow = new Date('2026-04-02T10:00:00.000Z');
    const ctx = await createTestContext({ now: fixedNow, appPublicName: 'Lunara' });

    const ownerId = crypto.randomUUID();
    const partnerId = crypto.randomUUID();
    const nowSec = Math.floor(fixedNow.getTime() / 1000);
    const ownerToken = await ctx.mintToken({
      sub: ownerId,
      email: 'owner@example.com',
      amr: [{ method: 'otp', timestamp: nowSec }]
    });
    const partnerToken = await ctx.mintToken({
      sub: partnerId,
      email: 'partner@example.com',
      amr: [{ method: 'otp', timestamp: nowSec }]
    });

    // 1. Owner checks initial onboarding status, then completes single-screen onboarding with 1 confirmed start + usual cycle length.
    const initialOnboardingRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(initialOnboardingRes.statusCode, 200);
    assert.deepEqual(initialOnboardingRes.json(), {
      completed: false,
      usualCycleLength: null,
      irregularMode: false
    });

    const onboardingRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: {
        startDate: '2026-04-01',
        usualCycleLength: 28,
        timeZone: 'Asia/Kolkata'
      }
    });
    assert.equal(onboardingRes.statusCode, 200);
    assert.deepEqual(onboardingRes.json(), {
      completed: true,
      usualCycleLength: 28,
      irregularMode: false
    });

    const completedOnboardingRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(completedOnboardingRes.statusCode, 200);
    assert.deepEqual(completedOnboardingRes.json(), {
      completed: true,
      usualCycleLength: 28,
      irregularMode: false
    });

    // Owner forecast: 1 start + usualCycleLength -> immediate estimate, no range.
    const initialForecastRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/forecast',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(initialForecastRes.statusCode, 200);
    const initialForecast = initialForecastRes.json().forecast;
    assert.equal(initialForecast.status, 'ready');
    assert.equal(initialForecast.predictedStartOn, '2026-04-29');
    assert.equal(initialForecast.windowStartOn, null);
    assert.equal(initialForecast.windowEndOn, null);

    // 2. Owner creates share invite with forecast, care, and support note.
    const createShareRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: {
        showWindow: true,
        showCare: true,
        supportRequest: 'Warm tea helps on day 1.'
      }
    });
    assert.equal(createShareRes.statusCode, 201);
    const { share, inviteToken } = createShareRes.json();
    assert.ok(typeof inviteToken === 'string' && inviteToken.length >= 32);

    // 3. Partner redeems invite token and reads shared view + care suggestions.
    const redeemRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares/redeem',
      headers: { authorization: `Bearer ${partnerToken}` },
      payload: { token: inviteToken }
    });
    assert.equal(redeemRes.statusCode, 200);
    const shareId = redeemRes.json().share.id;
    assert.equal(shareId, share.id);

    const sharedViewRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(sharedViewRes.statusCode, 200);
    const sharedView = sharedViewRes.json().shared;
    assert.equal(sharedView.supportRequest, 'Warm tea helps on day 1.');
    assert.equal(sharedView.forecast.predictedStartOn, '2026-04-29');
    assert.equal('latestStartOn' in sharedView.forecast, false);

    const careRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}/care`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(careRes.statusCode, 200);
    const care = careRes.json();
    assert.equal(care.active, true);
    assert.ok(care.products.length > 0 && care.products.length <= 4);
    assert.ok(care.products.every((p: { url: string }) => p.url.startsWith('https://blinkit.com/')));

    // 4. Owner hides chocolate category -> partner care updates immediately.
    const prefsRes = await ctx.app.inject({
      method: 'PUT',
      url: '/v1/care/preferences',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { hiddenCategories: ['chocolate'] }
    });
    assert.equal(prefsRes.statusCode, 200);

    const filteredCareRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}/care`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(filteredCareRes.statusCode, 200);
    assert.equal(
      filteredCareRes.json().products.some((p: { category: string }) => p.category === 'chocolate'),
      false
    );

    // 5. Owner adds 3 historical confirmed starts -> forecast upgrades to median + range.
    const historicalStarts = [
      { startsOn: '2026-01-03', endsOn: '2026-01-07' },
      { startsOn: '2026-01-31', endsOn: '2026-02-04' }, // 28
      { startsOn: '2026-03-03', endsOn: '2026-03-07' }  // 31; then 2026-04-01 is 29
    ];
    for (const p of historicalStarts) {
      const putRes = await ctx.app.inject({
        method: 'PUT',
        url: `/v1/periods/${crypto.randomUUID()}`,
        headers: { authorization: `Bearer ${ownerToken}` },
        payload: { startsOn: p.startsOn, endsOn: p.endsOn, expectedRevision: 0, deleted: false }
      });
      assert.equal(putRes.statusCode, 201);
    }

    const updatedPartnerViewRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(updatedPartnerViewRes.statusCode, 200);
    const updatedPartnerForecast = updatedPartnerViewRes.json().shared.forecast;
    assert.equal(updatedPartnerForecast.observedIntervals, 3);
    assert.equal(updatedPartnerForecast.medianIntervalDays, 29);
    assert.equal(updatedPartnerForecast.shortestIntervalDays, 28);
    assert.equal(updatedPartnerForecast.longestIntervalDays, 31);
    assert.equal(updatedPartnerForecast.windowStartOn, '2026-04-29');
    assert.equal(updatedPartnerForecast.windowEndOn, '2026-05-02');

    // 6. Owner ends the active period -> partner care suggestions clear immediately.
    const periodsListRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    const activePeriod = periodsListRes
      .json()
      .periods.find((p: { startsOn: string; deleted: boolean }) => p.startsOn === '2026-04-01' && !p.deleted);
    assert.ok(activePeriod);

    const endPeriodRes = await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${activePeriod.id}`,
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: {
        startsOn: activePeriod.startsOn,
        endsOn: '2026-04-02',
        expectedRevision: activePeriod.revision,
        deleted: false
      }
    });
    assert.equal(endPeriodRes.statusCode, 200);

    const endedCareRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}/care`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(endedCareRes.statusCode, 200);
    assert.deepEqual(endedCareRes.json(), { active: false, products: [] });

    // 7. Owner revokes share -> partner access fails closed with 404 immediately.
    const revokeRes = await ctx.app.inject({
      method: 'DELETE',
      url: `/v1/shares/${shareId}`,
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(revokeRes.statusCode, 200);

    const revokedViewRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(revokedViewRes.statusCode, 404);

    const revokedCareRes = await ctx.app.inject({
      method: 'GET',
      url: `/v1/shared/${shareId}/care`,
      headers: { authorization: `Bearer ${partnerToken}` }
    });
    assert.equal(revokedCareRes.statusCode, 404);

    await ctx.app.close();
  });

  it('returns batched owner state via GET /v1/bootstrap and blocks when deletion is pending', async () => {
    const fixedNow = new Date('2026-04-02T10:00:00.000Z');
    const ctx = await createTestContext({ now: fixedNow, appPublicName: 'Lunara' });

    const ownerId = crypto.randomUUID();
    const nowSec = Math.floor(fixedNow.getTime() / 1000);
    const ownerToken = await ctx.mintToken({
      sub: ownerId,
      email: 'bootstrap@example.com',
      amr: [{ method: 'otp', timestamp: nowSec }]
    });

    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/onboarding',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { startDate: '2026-04-01', usualCycleLength: 28, timeZone: 'Asia/Tokyo' }
    });
    await ctx.app.inject({
      method: 'PUT',
      url: '/v1/care/preferences',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { hiddenCategories: ['heat'] }
    });
    await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${ownerToken}` },
      payload: { showWindow: true, showCare: false, supportRequest: null }
    });

    const bootstrapRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(bootstrapRes.statusCode, 200);
    const body = bootstrapRes.json();
    assert.deepEqual(body.onboarding, {
      completed: true,
      usualCycleLength: 28,
      irregularMode: false
    });
    assert.equal(body.periods.length, 1);
    assert.equal(body.forecast.predictedStartOn, '2026-04-29');
    assert.deepEqual(body.carePreferences, { hiddenCategories: ['heat'] });
    assert.equal(body.shares.length, 1);

    await ctx.repository.markAccountDeletionPending(ownerId, fixedNow);
    const pendingRes = await ctx.app.inject({
      method: 'GET',
      url: '/v1/bootstrap',
      headers: { authorization: `Bearer ${ownerToken}` }
    });
    assert.equal(pendingRes.statusCode, 403);
    assert.equal(pendingRes.json().error.code, 'ACCOUNT_DELETION_PENDING');

    await ctx.app.close();
  });
});
