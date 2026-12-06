import { z } from 'zod';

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

  DATABASE_URL: z.string().min(1),
  DB_POOL_MAX: z.coerce.number().int().min(1).max(50).default(5),
  DB_IDLE_TIMEOUT_MS: z.coerce.number().int().min(1000).default(10_000),
  DB_CONNECTION_TIMEOUT_MS: z.coerce.number().int().min(1000).default(3_000),
  DB_STATEMENT_TIMEOUT_MS: z.coerce.number().int().min(1000).default(10_000),

  SUPABASE_URL: z.string().url(),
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

  // Android App Links & public invite fallback page
  ANDROID_APP_PACKAGE_NAME: z.string().trim().min(1).optional(),
  ANDROID_APP_SHA256_CERT_FINGERPRINTS: z.string().optional(),
  INVITE_FALLBACK_DOWNLOAD_URL: z.string().url().optional(),
  APP_PUBLIC_NAME: z.string().trim().min(1).default('Lunara'),

  // Privileged worker credentials (kept in separate Secret Manager entries; optional on read/write-only nodes).
  SUPABASE_SERVICE_ROLE_KEY: z.string().min(1).optional(),
  PRIVILEGED_WORKER_URL: z.string().url().optional(),
  PRIVILEGED_WORKER_TOKEN: z.string().min(1).optional()
});

export interface AppConfig {
  nodeEnv: 'development' | 'test' | 'production';
  host: string;
  port: number;
  logLevel: 'fatal' | 'error' | 'warn' | 'info' | 'debug' | 'trace' | 'silent';
  databaseUrl: string;
  dbPoolMax: number;
  dbIdleTimeoutMs: number;
  dbConnectionTimeoutMs: number;
  dbStatementTimeoutMs: number;
  supabaseUrl: string;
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
  const baseUrl = parsed.SUPABASE_URL.replace(/\/+$/, '');
  const fingerprints = (parsed.ANDROID_APP_SHA256_CERT_FINGERPRINTS ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item.length > 0);

  return {
    nodeEnv: parsed.NODE_ENV,
    host: parsed.HOST,
    port: parsed.PORT,
    logLevel: parsed.LOG_LEVEL,
    databaseUrl: parsed.DATABASE_URL,
    dbPoolMax: parsed.DB_POOL_MAX,
    dbIdleTimeoutMs: parsed.DB_IDLE_TIMEOUT_MS,
    dbConnectionTimeoutMs: parsed.DB_CONNECTION_TIMEOUT_MS,
    dbStatementTimeoutMs: parsed.DB_STATEMENT_TIMEOUT_MS,
    supabaseUrl: baseUrl,
    supabaseJwtIssuer: parsed.SUPABASE_JWT_ISSUER ?? `${baseUrl}/auth/v1`,
    supabaseJwksUrl: parsed.SUPABASE_JWKS_URL ?? `${baseUrl}/auth/v1/.well-known/jwks.json`,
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
    androidAppPackageName: parsed.ANDROID_APP_PACKAGE_NAME,
    androidAppSha256CertFingerprints: fingerprints,
    inviteFallbackDownloadUrl: parsed.INVITE_FALLBACK_DOWNLOAD_URL,
    appPublicName: parsed.APP_PUBLIC_NAME,
    supabaseServiceRoleKey: parsed.SUPABASE_SERVICE_ROLE_KEY,
    privilegedWorkerUrl: parsed.PRIVILEGED_WORKER_URL,
    privilegedWorkerToken: parsed.PRIVILEGED_WORKER_TOKEN
  };
}
