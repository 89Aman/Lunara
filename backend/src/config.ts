import { z } from 'zod';
import { AI_PROVIDER_NAMES, type ProviderName } from './ai/types.js';

const envBooleanSchema = z
  .union([z.boolean(), z.string()])
  .transform((val, ctx) => {
    if (typeof val === 'boolean') {
      return val;
    }
    const normalized = val.trim().toLowerCase();
    if (normalized === 'true' || normalized === '1') {
      return true;
    }
    if (normalized === 'false' || normalized === '0') {
      return false;
    }
    ctx.addIssue({
      code: z.ZodIssueCode.custom,
      message: 'Must be a boolean ("true" or "false")'
    });
    return z.NEVER;
  });

const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'test', 'production']).default('production'),
  HOST: z.string().min(1).default('0.0.0.0'),
  PORT: z.coerce.number().int().min(1).max(65535).default(8080),
  LOG_LEVEL: z.enum(['fatal', 'error', 'warn', 'info', 'debug', 'trace', 'silent']).default('info'),

  BACKEND_PROVIDER: z.enum(['firebase', 'supabase']).default('firebase'),
  FIREBASE_PROJECT_ID: z.string().trim().min(1).optional(),
  FIREBASE_STORAGE_BUCKET: z.string().trim().min(1).optional(),
  FIRESTORE_COLLECTION_PREFIX: z.string().trim().min(1).default('lunara_'),
  FIREBASE_STORAGE_PREFIX: z.string().trim().min(1).default('lunara'),

  DATABASE_URL: z.string().min(1).optional(),
  DB_POOL_MAX: z.coerce.number().int().min(1).max(50).default(5),
  DB_IDLE_TIMEOUT_MS: z.coerce.number().int().min(1000).default(10_000),
  DB_CONNECTION_TIMEOUT_MS: z.coerce.number().int().min(1000).default(3_000),
  DB_STATEMENT_TIMEOUT_MS: z.coerce.number().int().min(1000).default(10_000),

  SUPABASE_URL: z.string().url().optional(),
  SUPABASE_JWT_ISSUER: z.string().url().optional(),
  SUPABASE_JWKS_URL: z.string().url().optional(),
  SUPABASE_JWT_AUDIENCE: z.string().min(1).default('authenticated'),
  SUPABASE_REQUIRE_EMAIL_VERIFIED: envBooleanSchema.default(true),

  FRESH_AUTH_MAX_AGE_SECONDS: z.coerce.number().int().min(30).max(3600).default(300),
  SHARE_INVITE_TTL_HOURS: z.coerce.number().int().min(1).max(168).default(24),
  EXPORT_BUCKET: z.string().min(1).default('tracker-exports'),
  FEEDBACK_BUCKET: z.string().min(1).default('feedback'),
  EXPORT_TTL_HOURS: z.coerce.number().int().min(1).max(168).default(24),

  RATE_LIMIT_SHARE_CREATE_MAX: z.coerce.number().int().min(1).default(10),
  RATE_LIMIT_SHARE_CREATE_WINDOW_MS: z.coerce.number().int().min(1000).default(3_600_000),
  RATE_LIMIT_SHARE_REDEEM_MAX: z.coerce.number().int().min(1).default(15),
  RATE_LIMIT_SHARE_REDEEM_WINDOW_MS: z.coerce.number().int().min(1000).default(3_600_000),
  RATE_LIMIT_CHAT_MAX: z.coerce.number().int().min(1).default(20),
  RATE_LIMIT_CHAT_WINDOW_MS: z.coerce.number().int().min(1000).default(60_000),

  // Optional AI provider configuration (no hardcoded secrets)
  AI_PROVIDER_ORDER: z.string().default('vertex,gemini,openrouter,groq,ollama'),
  AI_REQUEST_TIMEOUT_MS: z.coerce.number().int().min(500).max(60_000).default(12_000),
  AI_MAX_RETRIES: z.coerce.number().int().min(0).max(3).default(1),
  AI_VERTEX_ENABLED: envBooleanSchema.default(true),
  AI_VERTEX_PROJECT_ID: z.string().trim().min(1).optional(),
  AI_VERTEX_LOCATION: z.string().trim().min(1).default('europe-west1'),
  AI_VERTEX_MODEL: z.string().trim().min(1).default('gemini-2.5-flash-lite'),
  AI_GEMINI_ENABLED: envBooleanSchema.default(true),
  AI_GEMINI_API_KEY: z.string().trim().min(1).optional(),
  AI_GEMINI_MODEL: z.string().trim().min(1).default('gemini-3.5-flash-lite'),
  AI_OPENROUTER_ENABLED: envBooleanSchema.default(true),
  AI_OPENROUTER_API_KEY: z.string().trim().min(1).optional(),
  AI_OPENROUTER_MODEL: z.string().trim().min(1).default('openrouter/free'),
  AI_GROQ_ENABLED: envBooleanSchema.default(true),
  AI_GROQ_API_KEY: z.string().trim().min(1).optional(),
  AI_GROQ_MODEL: z.string().trim().min(1).default('llama-3.3-70b-versatile'),
  AI_OLLAMA_ENABLED: envBooleanSchema.default(true),
  AI_OLLAMA_BASE_URL: z.string().url().optional(),
  AI_OLLAMA_API_KEY: z.string().trim().min(1).optional(),
  AI_OLLAMA_MODEL: z.string().trim().min(1).default('glm-5.3-flash:cloud'),

  // Android App Links & public invite fallback page
  ANDROID_APP_PACKAGE_NAME: z.string().trim().min(1).optional(),
  ANDROID_APP_SHA256_CERT_FINGERPRINTS: z.string().optional(),
  INVITE_FALLBACK_DOWNLOAD_URL: z.string().url().optional(),
  APP_PUBLIC_NAME: z.string().trim().min(1).default('Lunara'),

  // Privileged worker credentials (kept in separate Secret Manager entries; optional on read/write-only nodes).
  SUPABASE_SERVICE_ROLE_KEY: z.string().min(1).optional(),
  PRIVILEGED_WORKER_URL: z.string().url().optional(),
  PRIVILEGED_WORKER_TOKEN: z.string().min(1).optional()
}).superRefine((val, ctx) => {
  if (val.BACKEND_PROVIDER === 'supabase') {
    if (!val.DATABASE_URL) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['DATABASE_URL'],
        message: 'DATABASE_URL is required when BACKEND_PROVIDER=supabase'
      });
    }
    if (!val.SUPABASE_URL) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['SUPABASE_URL'],
        message: 'SUPABASE_URL is required when BACKEND_PROVIDER=supabase'
      });
    }
  }
});

export interface AppConfig {
  nodeEnv: 'development' | 'test' | 'production';
  host: string;
  port: number;
  logLevel: 'fatal' | 'error' | 'warn' | 'info' | 'debug' | 'trace' | 'silent';
  backendProvider: 'firebase' | 'supabase';
  firebaseProjectId: string | undefined;
  firebaseStorageBucket: string | undefined;
  firestoreCollectionPrefix: string;
  firebaseStoragePrefix: string;
  databaseUrl: string | undefined;
  dbPoolMax: number;
  dbIdleTimeoutMs: number;
  dbConnectionTimeoutMs: number;
  dbStatementTimeoutMs: number;
  supabaseUrl: string | undefined;
  supabaseJwtIssuer: string;
  supabaseJwksUrl: string;
  supabaseJwtAudience: string;
  supabaseRequireEmailVerified: boolean;
  freshAuthMaxAgeSeconds: number;
  shareInviteTtlHours: number;
  exportBucket: string;
  feedbackBucket: string;
  exportTtlHours: number;
  rateLimitShareCreateMax: number;
  rateLimitShareCreateWindowMs: number;
  rateLimitShareRedeemMax: number;
  rateLimitShareRedeemWindowMs: number;
  rateLimitChatMax: number;
  rateLimitChatWindowMs: number;
  aiProviderOrder: ProviderName[];
  aiRequestTimeoutMs: number;
  aiMaxRetries: number;
  aiVertexEnabled: boolean;
  aiVertexProjectId: string | undefined;
  aiVertexLocation: string;
  aiVertexModel: string;
  aiGeminiEnabled: boolean;
  aiGeminiApiKey: string | undefined;
  aiGeminiModel: string;
  aiOpenrouterEnabled: boolean;
  aiOpenrouterApiKey: string | undefined;
  aiOpenrouterModel: string;
  aiGroqEnabled: boolean;
  aiGroqApiKey: string | undefined;
  aiGroqModel: string;
  aiOllamaEnabled: boolean;
  aiOllamaBaseUrl: string | undefined;
  aiOllamaApiKey: string | undefined;
  aiOllamaModel: string;
  androidAppPackageName: string | undefined;
  androidAppSha256CertFingerprints: string[];
  inviteFallbackDownloadUrl: string | undefined;
  appPublicName: string;
  supabaseServiceRoleKey: string | undefined;
  privilegedWorkerUrl: string | undefined;
  privilegedWorkerToken: string | undefined;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): AppConfig {
  const parsed = envSchema.parse(env);
  const baseUrl = parsed.SUPABASE_URL ? parsed.SUPABASE_URL.replace(/\/+$/, '') : undefined;
  const fingerprints = (parsed.ANDROID_APP_SHA256_CERT_FINGERPRINTS ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item.length > 0);

  const aiProviderOrder = parsed.AI_PROVIDER_ORDER.split(',')
    .map((item) => item.trim().toLowerCase())
    .filter((item): item is ProviderName => (AI_PROVIDER_NAMES as readonly string[]).includes(item));

  return {
    nodeEnv: parsed.NODE_ENV,
    host: parsed.HOST,
    port: parsed.PORT,
    logLevel: parsed.LOG_LEVEL,
    backendProvider: parsed.BACKEND_PROVIDER,
    firebaseProjectId: parsed.FIREBASE_PROJECT_ID,
    firebaseStorageBucket: parsed.FIREBASE_STORAGE_BUCKET,
    firestoreCollectionPrefix: parsed.FIRESTORE_COLLECTION_PREFIX,
    firebaseStoragePrefix: parsed.FIREBASE_STORAGE_PREFIX,
    databaseUrl: parsed.DATABASE_URL,
    dbPoolMax: parsed.DB_POOL_MAX,
    dbIdleTimeoutMs: parsed.DB_IDLE_TIMEOUT_MS,
    dbConnectionTimeoutMs: parsed.DB_CONNECTION_TIMEOUT_MS,
    dbStatementTimeoutMs: parsed.DB_STATEMENT_TIMEOUT_MS,
    supabaseUrl: baseUrl,
    supabaseJwtIssuer: parsed.SUPABASE_JWT_ISSUER ?? (baseUrl ? `${baseUrl}/auth/v1` : 'https://localhost/auth/v1'),
    supabaseJwksUrl: parsed.SUPABASE_JWKS_URL ?? (baseUrl ? `${baseUrl}/auth/v1/.well-known/jwks.json` : 'https://localhost/auth/v1/.well-known/jwks.json'),
    supabaseJwtAudience: parsed.SUPABASE_JWT_AUDIENCE,
    supabaseRequireEmailVerified: parsed.SUPABASE_REQUIRE_EMAIL_VERIFIED,
    freshAuthMaxAgeSeconds: parsed.FRESH_AUTH_MAX_AGE_SECONDS,
    shareInviteTtlHours: parsed.SHARE_INVITE_TTL_HOURS,
    exportBucket: parsed.EXPORT_BUCKET,
    feedbackBucket: parsed.FEEDBACK_BUCKET,
    exportTtlHours: parsed.EXPORT_TTL_HOURS,
    rateLimitShareCreateMax: parsed.RATE_LIMIT_SHARE_CREATE_MAX,
    rateLimitShareCreateWindowMs: parsed.RATE_LIMIT_SHARE_CREATE_WINDOW_MS,
    rateLimitShareRedeemMax: parsed.RATE_LIMIT_SHARE_REDEEM_MAX,
    rateLimitShareRedeemWindowMs: parsed.RATE_LIMIT_SHARE_REDEEM_WINDOW_MS,
    rateLimitChatMax: parsed.RATE_LIMIT_CHAT_MAX,
    rateLimitChatWindowMs: parsed.RATE_LIMIT_CHAT_WINDOW_MS,
    aiProviderOrder: aiProviderOrder.length > 0 ? aiProviderOrder : [...AI_PROVIDER_NAMES],
    aiRequestTimeoutMs: parsed.AI_REQUEST_TIMEOUT_MS,
    aiMaxRetries: parsed.AI_MAX_RETRIES,
    aiVertexEnabled: parsed.AI_VERTEX_ENABLED,
    aiVertexProjectId:
      parsed.AI_VERTEX_PROJECT_ID ??
      parsed.FIREBASE_PROJECT_ID ??
      (env['GOOGLE_CLOUD_PROJECT']?.trim() || undefined),
    aiVertexLocation: parsed.AI_VERTEX_LOCATION,
    aiVertexModel: parsed.AI_VERTEX_MODEL,
    aiGeminiEnabled: parsed.AI_GEMINI_ENABLED,
    aiGeminiApiKey: parsed.AI_GEMINI_API_KEY,
    aiGeminiModel: parsed.AI_GEMINI_MODEL,
    aiOpenrouterEnabled: parsed.AI_OPENROUTER_ENABLED,
    aiOpenrouterApiKey: parsed.AI_OPENROUTER_API_KEY,
    aiOpenrouterModel: parsed.AI_OPENROUTER_MODEL,
    aiGroqEnabled: parsed.AI_GROQ_ENABLED,
    aiGroqApiKey: parsed.AI_GROQ_API_KEY,
    aiGroqModel: parsed.AI_GROQ_MODEL,
    aiOllamaEnabled: parsed.AI_OLLAMA_ENABLED,
    aiOllamaBaseUrl: parsed.AI_OLLAMA_BASE_URL,
    aiOllamaApiKey: parsed.AI_OLLAMA_API_KEY,
    aiOllamaModel: parsed.AI_OLLAMA_MODEL,
    androidAppPackageName: parsed.ANDROID_APP_PACKAGE_NAME,
    androidAppSha256CertFingerprints: fingerprints,
    inviteFallbackDownloadUrl: parsed.INVITE_FALLBACK_DOWNLOAD_URL,
    appPublicName: parsed.APP_PUBLIC_NAME,
    supabaseServiceRoleKey: parsed.SUPABASE_SERVICE_ROLE_KEY,
    privilegedWorkerUrl: parsed.PRIVILEGED_WORKER_URL,
    privilegedWorkerToken: parsed.PRIVILEGED_WORKER_TOKEN
  };
}
