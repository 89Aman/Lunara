import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { generateKeyPair, SignJWT } from 'jose';
import { buildApp } from '../src/app.js';
import { createSupabaseJwtVerifier } from '../src/auth/jwt.js';
import { loadConfig } from '../src/config.js';
import { InMemoryTrackerRepository } from '../src/db/memory-repository.js';
import { ProviderManager } from '../src/ai/provider-manager.js';
import { buildLumiSystemPrompt, checkMedicalRedFlags } from '../src/ai/safety.js';
import { ChatSessionStore } from '../src/ai/session-store.js';
import { GeminiProvider } from '../src/ai/providers/gemini.js';
import {
  ProviderError,
  type AiProvider,
  type ProviderGenerateRequest,
  type ProviderGenerateResult,
  type ProviderName
} from '../src/ai/types.js';

function makeMockProvider(
  name: ProviderName,
  impl: (req: ProviderGenerateRequest, signal: AbortSignal) => Promise<ProviderGenerateResult>,
  opts?: { configured?: boolean; enabled?: boolean }
): AiProvider {
  return {
    name,
    isConfigured: () => opts?.configured ?? true,
    isEnabled: () => opts?.enabled ?? true,
    generate: impl
  };
}

async function createAiTestApp(options?: {
  providerManager?: ProviderManager;
  chatSessionStore?: ChatSessionStore;
  rateLimitChatMax?: number;
  now?: () => Date;
  loggerStream?: NodeJS.WritableStream;
}) {
  const { privateKey, publicKey } = await generateKeyPair('ES256');
  const repository = new InMemoryTrackerRepository();
  const currentNow = options?.now ?? (() => new Date('2026-12-07T10:00:00.000Z'));

  const tokenVerifier = createSupabaseJwtVerifier({
    issuer: 'https://test-project.supabase.co/auth/v1',
    audience: 'authenticated',
    keyResolver: publicKey,
    requireEmailVerified: true,
    now: currentNow
  });

  const app = await buildApp({
    repository,
    tokenVerifier,
    logLevel: options?.loggerStream ? 'info' : 'silent',
    ...(options?.loggerStream ? { loggerStream: options.loggerStream } : {}),
    ...(options?.providerManager ? { aiProviderManager: options.providerManager } : {}),
    ...(options?.chatSessionStore ? { chatSessionStore: options.chatSessionStore } : {}),
    rateLimitChatMax: options?.rateLimitChatMax ?? 20,
    now: currentNow
  });

  async function mintToken(sub = '11111111-1111-4111-8111-111111111111'): Promise<string> {
    const nowSec = Math.floor(currentNow().getTime() / 1000);
    return new SignJWT({
      role: 'authenticated',
      email: 'user@example.com',
      is_anonymous: false,
      email_verified: true,
      amr: [{ method: 'otp', timestamp: nowSec }]
    })
      .setProtectedHeader({ alg: 'ES256' })
      .setIssuer('https://test-project.supabase.co/auth/v1')
      .setAudience('authenticated')
      .setSubject(sub)
      .setIssuedAt(nowSec)
      .setExpirationTime(nowSec + 3600)
      .sign(privateKey);
  }

  return { app, mintToken, repository };
}

describe('AI backend: Lumi safety, ProviderManager, ChatSessionStore, and /v1/chat routes', () => {
  it('loads optional AI config with safe defaults and disables Ollama unless base URL is set', () => {
    const cfg = loadConfig({
      DATABASE_URL: 'postgres://localhost:5432/test',
      SUPABASE_URL: 'https://test.supabase.co'
    });

    assert.deepEqual(cfg.aiProviderOrder, ['vertex', 'gemini', 'openrouter', 'groq', 'ollama']);
    assert.equal(cfg.aiRequestTimeoutMs, 12000);
    assert.equal(cfg.aiMaxRetries, 1);
    assert.equal(cfg.aiGeminiApiKey, undefined);
    assert.equal(cfg.aiOpenrouterApiKey, undefined);
    assert.equal(cfg.aiGroqApiKey, undefined);
    assert.equal(cfg.aiOllamaBaseUrl, undefined);
  });

  it('builds Lumi system prompt with delayed-period sensitivity and no diagnosis/prescription', () => {
    const prompt = buildLumiSystemPrompt({
      phase: 'Luteal',
      delayedDays: 4,
      usualCycleLength: 28
    });

    assert.match(prompt, /Lumi/i);
    assert.match(prompt, /one question at a time/i);
    assert.match(prompt, /never diagnose|do not diagnose/i);
    assert.match(prompt, /do not assume pregnancy|without assuming pregnancy/i);
    assert.match(prompt, /daysLate=4/i);
  });

  it('detects urgent medical red flags independently of AI providers', () => {
    const urgent = checkMedicalRedFlags('I have severe pelvic pain and feel like fainting');
    assert.equal(urgent.triggered, true);
    assert.ok(urgent.categories.includes('severe_pelvic_pain'));
    assert.ok(urgent.categories.includes('fainting'));
    assert.ok(urgent.guidance && urgent.guidance.length > 20);

    const bleeding = checkMedicalRedFlags('I am soaking through a pad every hour with heavy bleeding and high fever');
    assert.equal(bleeding.triggered, true);
    assert.ok(bleeding.categories.includes('heavy_bleeding'));
    assert.ok(bleeding.categories.includes('high_fever'));

    const normal = checkMedicalRedFlags('My period is 3 days late and I feel a bit tired');
    assert.equal(normal.triggered, false);
    assert.deepEqual(normal.categories, []);
    assert.equal(normal.guidance, null);
  });

  it('retries once on transient 5xx/timeout then fails over to next provider and tracks health + tokens', async () => {
    let geminiCalls = 0;
    let openrouterCalls = 0;

    const gemini = makeMockProvider('gemini', async () => {
      geminiCalls += 1;
      throw new ProviderError('gemini', 'UPSTREAM_ERROR', '503 from Gemini', {
        statusCode: 503,
        retryable: true
      });
    });

    const openrouter = makeMockProvider('openrouter', async () => {
      openrouterCalls += 1;
      return {
        text: 'Take a slow breath. How are you feeling right now?',
        provider: 'openrouter',
        model: 'test-openrouter-model',
        latencyMs: 42,
        usage: { promptTokens: 120, completionTokens: 25, totalTokens: 145 }
      };
    });

    const manager = new ProviderManager({
      providers: [gemini, openrouter],
      providerOrder: ['gemini', 'openrouter', 'groq', 'ollama'],
      maxRetries: 1,
      baseBackoffMs: 1,
      timeoutMs: 2000
    });

    const result = await manager.generate({
      systemPrompt: 'You are Lumi.',
      messages: [{ role: 'user', content: 'Feeling anxious today' }]
    });

    assert.equal(geminiCalls, 2); // 1 initial + 1 retry
    assert.equal(openrouterCalls, 1);
    assert.equal(result.provider, 'openrouter');

    const health = manager.getHealth();
    const geminiHealth = health.providers.find((p) => p.provider === 'gemini')!;
    const orHealth = health.providers.find((p) => p.provider === 'openrouter')!;
    assert.equal(geminiHealth.healthy, false);
    assert.equal(geminiHealth.failureCount, 2);
    assert.equal(orHealth.healthy, true);
    assert.equal(orHealth.tokenUsage.totalTokens, 145);
  });

  it('does NOT blindly retry on 400 validation or safety refusals', async () => {
    let geminiCalls = 0;
    let openrouterCalls = 0;

    const gemini = makeMockProvider('gemini', async () => {
      geminiCalls += 1;
      throw new ProviderError('gemini', 'SAFETY_REFUSAL', 'Content blocked by safety filter', {
        statusCode: 400,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    });

    const openrouter = makeMockProvider('openrouter', async () => {
      openrouterCalls += 1;
      return {
        text: 'Fallback should not be called on safety refusal',
        provider: 'openrouter',
        model: 'test',
        latencyMs: 10
      };
    });

    const manager = new ProviderManager({
      providers: [gemini, openrouter],
      providerOrder: ['gemini', 'openrouter'],
      maxRetries: 1,
      baseBackoffMs: 1,
      timeoutMs: 2000
    });

    await assert.rejects(
      () =>
        manager.generate({
          systemPrompt: 'You are Lumi.',
          messages: [{ role: 'user', content: 'test' }]
        }),
      (err: unknown) => err instanceof ProviderError && err.code === 'SAFETY_REFUSAL'
    );

    assert.equal(geminiCalls, 1);
    assert.equal(openrouterCalls, 0);
  });

  it('enforces user-scoped ChatSessionStore with max 10 turns and 30-min idle TTL', () => {
    let nowMs = Date.parse('2026-12-07T10:00:00.000Z');
    const store = new ChatSessionStore({
      maxTurns: 10,
      idleTtlMs: 30 * 60 * 1000,
      now: () => new Date(nowMs)
    });

    const session = store.createSession('user-a');
    assert.equal(store.getSession('user-b', session.id), null);

    for (let i = 1; i <= 12; i += 1) {
      store.appendTurn('user-a', session.id, `q-${i}`, `a-${i}`);
    }

    const updated = store.getSession('user-a', session.id)!;
    assert.equal(updated.turns.length, 10);
    assert.equal(updated.turns[0]!.user, 'q-3');
    assert.equal(updated.turns[9]!.user, 'q-12');

    // Advance 31 minutes -> expired
    nowMs += 31 * 60 * 1000;
    assert.equal(store.getSession('user-a', session.id), null);
  });

  it('returns 503 AI_PROVIDER_UNAVAILABLE when no AI providers are configured', async () => {
    const { app, mintToken } = await createAiTestApp();
    try {
      const token = await mintToken();
      const res = await app.inject({
        method: 'POST',
        url: '/v1/chat',
        headers: { authorization: `Bearer ${token}` },
        payload: { message: 'Hello Lumi' }
      });

      assert.equal(res.statusCode, 503);
      assert.equal(res.headers['cache-control'], 'no-store');
      assert.equal(res.json().error.code, 'AI_PROVIDER_UNAVAILABLE');
    } finally {
      await app.close();
    }
  });

  it('serves POST /v1/chat/session, POST /v1/chat, GET /v1/chat/health, GET /v1/health, and /api/v1 aliases with no-store and zero chat logging', async () => {
    const logLines: string[] = [];
    const loggerStream = {
      write(chunk: string) {
        logLines.push(chunk);
        return true;
      }
    } as unknown as NodeJS.WritableStream;

    const groq = makeMockProvider('groq', async () => ({
      text: 'I hear you. Would you like to share what feels most uncomfortable right now?',
      provider: 'groq',
      model: 'llama-3.3-70b-versatile',
      latencyMs: 30,
      usage: { promptTokens: 80, completionTokens: 20, totalTokens: 100 }
    }));

    const manager = new ProviderManager({
      providers: [groq],
      providerOrder: ['groq'],
      maxRetries: 1,
      baseBackoffMs: 1,
      timeoutMs: 2000
    });

    const { app, mintToken } = await createAiTestApp({
      providerManager: manager,
      loggerStream
    });

    try {
      const token = await mintToken();

      // Unauthenticated check
      const unauth = await app.inject({ method: 'GET', url: '/v1/chat/health' });
      assert.equal(unauth.statusCode, 401);

      // Session creation
      const sessionRes = await app.inject({
        method: 'POST',
        url: '/v1/chat/session',
        headers: { authorization: `Bearer ${token}` }
      });
      assert.equal(sessionRes.statusCode, 201);
      assert.equal(sessionRes.headers['cache-control'], 'no-store');
      const sessionId = sessionRes.json().session.id as string;
      assert.ok(sessionId);

      // Chat with secret-ish sensitive phrase to verify zero chat-content logging
      const secretUserPhrase = 'SECRET_CRAMP_NOTE_XYZ123';
      const chatRes = await app.inject({
        method: 'POST',
        url: '/v1/chat',
        headers: { authorization: `Bearer ${token}` },
        payload: {
          sessionId,
          message: secretUserPhrase,
          cycleContext: { phase: 'Luteal', delayedDays: 2 }
        }
      });

      assert.equal(chatRes.statusCode, 200);
      assert.equal(chatRes.headers['cache-control'], 'no-store');
      const chatBody = chatRes.json();
      assert.equal(chatBody.sessionId, sessionId);
      assert.equal(chatBody.provider, 'groq');
      assert.equal(chatBody.turnCount, 1);
      assert.equal(chatBody.redFlag.triggered, false);

      // Chat health & /v1/health & /api/v1/health alias
      const chatHealthRes = await app.inject({
        method: 'GET',
        url: '/v1/chat/health',
        headers: { authorization: `Bearer ${token}` }
      });
      assert.equal(chatHealthRes.statusCode, 200);
      assert.equal(chatHealthRes.headers['cache-control'], 'no-store');
      assert.equal(chatHealthRes.json().status, 'ok');

      const healthAliasRes = await app.inject({
        method: 'GET',
        url: '/api/v1/health',
        headers: { authorization: `Bearer ${token}` }
      });
      assert.equal(healthAliasRes.statusCode, 200);
      assert.equal(healthAliasRes.headers['cache-control'], 'no-store');
      assert.equal(healthAliasRes.json().status, 'ok');

      const joinedLogs = logLines.join('\n');
      assert.equal(joinedLogs.includes(secretUserPhrase), false);
      assert.equal(joinedLogs.includes('Would you like to share'), false);
    } finally {
      await app.close();
    }
  });

  it('fast-fails 402/429 with zero retries and skips cooled-down providers on next request', async () => {
    let nowMs = Date.parse('2026-12-07T10:00:00.000Z');
    let geminiCalls = 0;
    let openrouterCalls = 0;

    const gemini = makeMockProvider('gemini', async () => {
      geminiCalls += 1;
      throw new ProviderError('gemini', 'RATE_LIMITED', 'Quota exhausted (402)', {
        statusCode: 402,
        retryable: true
      });
    });

    const openrouter = makeMockProvider('openrouter', async () => {
      openrouterCalls += 1;
      return {
        text: 'OpenRouter ready',
        provider: 'openrouter',
        model: 'openrouter/free',
        latencyMs: 12
      };
    });

    const manager = new ProviderManager({
      providers: [gemini, openrouter],
      providerOrder: ['gemini', 'openrouter'],
      maxRetries: 1,
      cooldownMs: 60_000,
      timeoutMs: 2000,
      now: () => new Date(nowMs)
    });

    const first = await manager.generate({
      systemPrompt: 'You are Lumi.',
      messages: [{ role: 'user', content: 'hi' }]
    });
    assert.equal(first.provider, 'openrouter');
    assert.equal(geminiCalls, 1); // 0 retries on 402
    assert.equal(openrouterCalls, 1);

    // Next call within 60s cooldown skips gemini completely
    nowMs += 10_000;
    const second = await manager.generate({
      systemPrompt: 'You are Lumi.',
      messages: [{ role: 'user', content: 'hi again' }]
    });
    assert.equal(second.provider, 'openrouter');
    assert.equal(geminiCalls, 1);
    assert.equal(openrouterCalls, 2);
  });

  it('sends thinkingBudget: 0 and maxOutputTokens: 280 in GeminiProvider', async () => {
    let capturedBody: { generationConfig?: Record<string, unknown> } = {};
    const gemini = new GeminiProvider({
      apiKey: 'test-key',
      fetchImpl: (async (_url, init) => {
        capturedBody = JSON.parse(String(init?.body ?? '{}')) as {
          generationConfig?: Record<string, unknown>;
        };
        return new Response(
          JSON.stringify({
            candidates: [{ content: { parts: [{ text: 'Fast reply' }] }, finishReason: 'STOP' }]
          }),
          { status: 200, headers: { 'content-type': 'application/json' } }
        );
      }) as typeof fetch
    });

    const res = await gemini.generate(
      {
        systemPrompt: 'You are Lumi.',
        messages: [{ role: 'user', content: 'Why is my period late?' }]
      },
      new AbortController().signal
    );

    assert.equal(res.text, 'Fast reply');
    const genConfig = capturedBody.generationConfig ?? {};
    assert.equal(genConfig.maxOutputTokens, 280);
    assert.deepEqual(genConfig.thinkingConfig, { thinkingBudget: 0 });
  });

  it('hydrates strictly the authenticated user cycle context when includeAccountContext is true', async () => {
    let capturedSystemPrompt = '';
    const gemini = makeMockProvider('gemini', async (req) => {
      capturedSystemPrompt = req.systemPrompt;
      return {
        text: 'Personalized reply',
        provider: 'gemini',
        model: 'gemini-3.5-flash-lite',
        latencyMs: 25
      };
    });

    const manager = new ProviderManager({
      providers: [gemini],
      providerOrder: ['gemini'],
      maxRetries: 0,
      timeoutMs: 2000
    });

    const { app, mintToken, repository } = await createAiTestApp({
      providerManager: manager,
      now: () => new Date('2026-12-07T10:00:00.000Z')
    });

    try {
      const userAToken = await mintToken('11111111-1111-4111-8111-111111111111');
      const userBToken = await mintToken('22222222-2222-4222-8222-222222222222');

      // Seed User A data
      await repository.upsertPeriod({
        id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
        ownerId: '11111111-1111-4111-8111-111111111111',
        startsOn: '2026-11-05',
        endsOn: '2026-11-09',
        expectedRevision: 0,
        deleted: false
      });
      await repository.updateProfileSettings({
        ownerId: '11111111-1111-4111-8111-111111111111',
        usualCycleLength: 28,
        now: new Date('2026-12-07T10:00:00.000Z')
      });
      await repository.upsertDailyLog({
        ownerId: '11111111-1111-4111-8111-111111111111',
        logDate: '2026-12-06',
        flow: 0,
        pain: 2,
        moodMask: 1,
        symptomMask: 1,
        customTags: ['cramps'],
        note: 'PRIVATE_NOTE_NEVER_SEND',
        expectedRevision: 0,
        deleted: false,
        now: new Date('2026-12-07T10:00:00.000Z')
      });

      // User A with includeAccountContext: true sees own data (never note)
      const resA = await app.inject({
        method: 'POST',
        url: '/v1/chat',
        headers: { authorization: `Bearer ${userAToken}` },
        payload: {
          message: 'Why is my period late?',
          includeAccountContext: true,
          cycleContext: { personalType: 'Moonlight Guardian', zodiacSign: 'Scorpio' }
        }
      });
      assert.equal(resA.statusCode, 200);
      assert.ok(capturedSystemPrompt.includes('daysLate=4'));
      assert.ok(capturedSystemPrompt.includes('usualLength=28d'));
      assert.ok(capturedSystemPrompt.includes('2026-12-06(f0/p2/cramps)'));
      assert.ok(capturedSystemPrompt.includes('personalType=Moonlight Guardian'));
      assert.equal(capturedSystemPrompt.includes('PRIVATE_NOTE_NEVER_SEND'), false);

      // User B with includeAccountContext: true must NOT see User A's data
      const resB = await app.inject({
        method: 'POST',
        url: '/v1/chat',
        headers: { authorization: `Bearer ${userBToken}` },
        payload: {
          message: 'Why is my period late?',
          includeAccountContext: true
        }
      });
      assert.equal(resB.statusCode, 200);
      assert.equal(capturedSystemPrompt.includes('daysLate=4'), false);
      assert.equal(capturedSystemPrompt.includes('2026-12-06'), false);
    } finally {
      await app.close();
    }
  });
});
