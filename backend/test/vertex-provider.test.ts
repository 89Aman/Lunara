import assert from 'node:assert/strict';
import test from 'node:test';
import { VertexAiProvider } from '../src/ai/providers/vertex.js';
import { ProviderError } from '../src/ai/types.js';
import { loadConfig } from '../src/config.js';

test('VertexAiProvider sends regional Vertex AI request with Bearer token and thinkingBudget 0', async () => {
  let capturedUrl = '';
  let capturedAuth = '';
  let capturedBody: Record<string, unknown> = {};

  const provider = new VertexAiProvider({
    projectId: 'personal-use-d8775',
    location: 'europe-west1',
    model: 'gemini-2.5-flash-lite',
    getAccessToken: async () => 'ya29.test-token',
    fetchImpl: async (input, init) => {
      capturedUrl = String(input);
      const headers = init?.headers as Record<string, string>;
      capturedAuth = headers['Authorization'] ?? '';
      capturedBody = JSON.parse(String(init?.body ?? '{}')) as Record<string, unknown>;
      return new Response(
        JSON.stringify({
          candidates: [
            {
              content: { parts: [{ text: 'Hello from Lumi on Vertex AI!' }] },
              finishReason: 'STOP'
            }
          ],
          usageMetadata: {
            promptTokenCount: 12,
            candidatesTokenCount: 8,
            totalTokenCount: 20
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    }
  });

  assert.equal(provider.isConfigured(), true);
  assert.equal(provider.isEnabled(), true);

  const result = await provider.generate(
    {
      systemPrompt: 'You are Lumi.',
      messages: [{ role: 'user', content: 'Hi Lumi' }]
    },
    new AbortController().signal
  );

  assert.equal(
    capturedUrl,
    'https://europe-west1-aiplatform.googleapis.com/v1/projects/personal-use-d8775/locations/europe-west1/publishers/google/models/gemini-2.5-flash-lite:generateContent'
  );
  assert.equal(capturedAuth, 'Bearer ya29.test-token');
  const genConfig = capturedBody['generationConfig'] as Record<string, unknown>;
  assert.deepEqual(genConfig['thinkingConfig'], { thinkingBudget: 0 });
  assert.equal(result.provider, 'vertex');
  assert.equal(result.text, 'Hello from Lumi on Vertex AI!');
  assert.equal(result.usage?.totalTokens, 20);
});

test('VertexAiProvider uses global endpoint when location is global', async () => {
  let capturedUrl = '';
  const provider = new VertexAiProvider({
    projectId: 'personal-use-d8775',
    location: 'global',
    model: 'gemini-2.5-flash-lite',
    getAccessToken: async () => 'ya29.global-token',
    fetchImpl: async (input) => {
      capturedUrl = String(input);
      return new Response(
        JSON.stringify({
          candidates: [{ content: { parts: [{ text: 'Global OK' }] }, finishReason: 'STOP' }]
        }),
        { status: 200 }
      );
    }
  });

  const result = await provider.generate(
    { systemPrompt: 'Sys', messages: [{ role: 'user', content: 'Ping' }] },
    new AbortController().signal
  );

  assert.equal(
    capturedUrl,
    'https://aiplatform.googleapis.com/v1/projects/personal-use-d8775/locations/global/publishers/google/models/gemini-2.5-flash-lite:generateContent'
  );
  assert.equal(result.text, 'Global OK');
});

test('VertexAiProvider throws non-retryable SAFETY_REFUSAL on blocked response', async () => {
  const provider = new VertexAiProvider({
    projectId: 'personal-use-d8775',
    getAccessToken: async () => 'ya29.test',
    fetchImpl: async () =>
      new Response(
        JSON.stringify({
          candidates: [{ finishReason: 'SAFETY' }]
        }),
        { status: 200 }
      )
  });

  await assert.rejects(
    () =>
      provider.generate(
        { systemPrompt: 'Sys', messages: [{ role: 'user', content: 'Hi' }] },
        new AbortController().signal
      ),
    (err: unknown) =>
      err instanceof ProviderError &&
      err.code === 'SAFETY_REFUSAL' &&
      err.isValidationOrSafetyRefusal === true &&
      err.retryable === false
  );
});

test('VertexAiProvider reports unconfigured when projectId is missing', () => {
  const provider = new VertexAiProvider();
  assert.equal(provider.isConfigured(), false);
});

test('loadConfig resolves aiVertexProjectId from FIREBASE_PROJECT_ID and puts vertex first in order', () => {
  const cfg = loadConfig({
    FIREBASE_PROJECT_ID: 'personal-use-d8775'
  });

  assert.equal(cfg.aiVertexEnabled, true);
  assert.equal(cfg.aiVertexProjectId, 'personal-use-d8775');
  assert.equal(cfg.aiVertexLocation, 'europe-west1');
  assert.equal(cfg.aiVertexModel, 'gemini-2.5-flash-lite');
  assert.equal(cfg.aiProviderOrder[0], 'vertex');
});
