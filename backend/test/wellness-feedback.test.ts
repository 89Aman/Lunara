import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { createTestContext } from './helpers/test-env.js';

describe('Wellness feed and shake-to-feedback storage', () => {
  it('returns curated women health tips, articles, and suggestions with cache headers', async () => {
    const env = await createTestContext();
    try {
      const token = await env.mintToken({ sub: '11111111-1111-4111-8111-111111111111' });
      const res = await env.app.inject({
        method: 'GET',
        url: '/v1/wellness',
        headers: { authorization: `Bearer ${token}` }
      });

      assert.equal(res.statusCode, 200);
      assert.equal(res.headers['cache-control'], 'private, max-age=3600');
      const body = res.json();
      assert.ok(Array.isArray(body.wellness.tips) && body.wellness.tips.length >= 4);
      assert.ok(Array.isArray(body.wellness.articles) && body.wellness.articles.length >= 7);
      assert.ok(Array.isArray(body.wellness.suggestions) && body.wellness.suggestions.length >= 3);

      const expectedCategories = [
        'Menstrual Health',
        'Hormonal Changes',
        'Nutrition',
        'Symptoms',
        'Lifestyle',
        'Hygiene',
        'General Reproductive Health'
      ];
      const categories = new Set(body.wellness.articles.map((a: { category: string }) => a.category));
      for (const expected of expectedCategories) {
        assert.ok(categories.has(expected), `Missing wellness article category: ${expected}`);
      }
      for (const article of body.wellness.articles) {
        assert.match(article.imageUrl, /^https:\/\/images\.unsplash\.com\//);
        assert.ok(typeof article.readTimeMinutes === 'number' && article.readTimeMinutes > 0);
      }
    } finally {
      await env.app.close();
    }
  });

  it('stores feedback report and screenshot in the private feedback storage bucket', async () => {
    const env = await createTestContext();
    try {
      const userId = '11111111-1111-4111-8111-111111111111';
      const token = await env.mintToken({ sub: userId });
      const fakePngBase64 = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]).toString('base64');

      const res = await env.app.inject({
        method: 'POST',
        url: '/v1/feedback',
        headers: { authorization: `Bearer ${token}` },
        payload: {
          category: 'bug',
          message: 'Calendar header clipped on small screen',
          screenName: 'CALENDAR',
          appVersion: '1.4.0',
          deviceInfo: 'Android 15',
          screenshotBase64: fakePngBase64,
          screenshotMimeType: 'image/png'
        }
      });

      assert.equal(res.statusCode, 201);
      assert.equal(res.headers['cache-control'], 'no-store');
      const body = res.json();
      assert.equal(body.feedback.bucket, 'feedback');
      assert.equal(body.feedback.hasScreenshot, true);

      const reportKey = `${userId}/${body.feedback.id}/report.json`;
      const shotKey = `${userId}/${body.feedback.id}/screenshot.png`;
      assert.ok(env.storage.feedbackObjects.has(reportKey));
      assert.ok(env.storage.feedbackObjects.has(shotKey));

      const storedReport = JSON.parse(String(env.storage.feedbackObjects.get(reportKey)!.content));
      assert.equal(storedReport.message, 'Calendar header clipped on small screen');
      assert.equal(storedReport.hasScreenshot, true);
    } finally {
      await env.app.close();
    }
  });
});
