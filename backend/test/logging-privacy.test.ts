import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { Writable } from 'node:stream';
import { describe, it } from 'node:test';
import { createTestContext } from './helpers/test-env.js';

describe('Logging privacy hygiene', () => {
  it('excludes bearer tokens, invite tokens, dates, and support text from logs', async () => {
    const chunks: string[] = [];
    const stream = new Writable({
      write(chunk, _encoding, callback) {
        chunks.push(String(chunk));
        callback();
      }
    });

    const ctx = await createTestContext({
      logLevel: 'info',
      loggerStream: stream
    });

    const ownerId = randomUUID();
    const bearer = await ctx.mintToken({ sub: ownerId });
    const secretSupport = 'UniqueSensitiveSupportNote987654';

    await ctx.app.inject({
      method: 'PUT',
      url: `/v1/periods/${randomUUID()}`,
      headers: { authorization: `Bearer ${bearer}` },
      payload: {
        startsOn: '2026-04-12',
        endsOn: '2026-04-16',
        expectedRevision: 0
      }
    });

    const shareRes = await ctx.app.inject({
      method: 'POST',
      url: '/v1/shares',
      headers: { authorization: `Bearer ${bearer}` },
      payload: {
        showWindow: true,
        supportRequest: secretSupport
      }
    });
    const inviteToken = shareRes.json().inviteToken as string;

    const combinedLogs = chunks.join('');
    assert.equal(combinedLogs.includes(bearer), false);
    assert.equal(combinedLogs.includes(inviteToken), false);
    assert.equal(combinedLogs.includes(secretSupport), false);
    assert.equal(combinedLogs.includes('2026-04-12'), false);

    await ctx.app.close();
  });
});
