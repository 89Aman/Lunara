export const AI_PROVIDER_NAMES = ['gemini', 'openrouter', 'groq', 'ollama'] as const;
export type ProviderName = (typeof AI_PROVIDER_NAMES)[number];

export type ChatRole = 'user' | 'assistant';

export interface ChatMessage {
  role: ChatRole;
  content: string;
}

export interface CycleContext {
  phase?: string | undefined;
  cycleDay?: number | undefined;
  delayedDays?: number | undefined;
  usualCycleLength?: number | undefined;
  irregularMode?: boolean | undefined;
}

export interface TokenUsage {
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
}

export interface ProviderGenerateRequest {
  systemPrompt: string;
  messages: ChatMessage[];
  maxOutputTokens?: number;
  temperature?: number;
}

export interface ProviderGenerateResult {
  text: string;
  provider: ProviderName;
  model: string;
  latencyMs: number;
  usage?: Partial<TokenUsage>;
}

export type ProviderErrorCode =
  | 'AUTH_ERROR'
  | 'RATE_LIMITED'
  | 'UPSTREAM_ERROR'
  | 'NETWORK_ERROR'
  | 'TIMEOUT'
  | 'VALIDATION_ERROR'
  | 'SAFETY_REFUSAL'
  | 'NOT_CONFIGURED';

export interface ProviderErrorOptions {
  statusCode?: number;
  retryable: boolean;
  isValidationOrSafetyRefusal?: boolean;
  cause?: unknown;
}

export class ProviderError extends Error {
  readonly provider: ProviderName;
  readonly code: ProviderErrorCode;
  readonly statusCode: number | undefined;
  readonly retryable: boolean;
  readonly isValidationOrSafetyRefusal: boolean;

  constructor(
    provider: ProviderName,
    code: ProviderErrorCode,
    message: string,
    options: ProviderErrorOptions
  ) {
    super(message, { cause: options.cause });
    this.name = 'ProviderError';
    this.provider = provider;
    this.code = code;
    this.statusCode = options.statusCode;
    this.retryable = options.retryable;
    this.isValidationOrSafetyRefusal = options.isValidationOrSafetyRefusal ?? false;
  }
}

export interface AiProvider {
  readonly name: ProviderName;
  isConfigured(): boolean;
  isEnabled(): boolean;
  generate(request: ProviderGenerateRequest, signal: AbortSignal): Promise<ProviderGenerateResult>;
}

export interface ProviderHealthSnapshot {
  provider: ProviderName;
  enabled: boolean;
  configured: boolean;
  healthy: boolean;
  requestCount: number;
  failureCount: number;
  lastErrorCode: ProviderErrorCode | null;
  lastSuccessAt: string | null;
  lastFailureAt: string | null;
  tokenUsage: TokenUsage;
}

export interface AiHealthSnapshot {
  status: 'ok' | 'degraded' | 'unavailable';
  configuredProviders: ProviderName[];
  providers: ProviderHealthSnapshot[];
}

export type FetchLike = typeof fetch;

const SAFETY_REFUSAL_RE = /\b(safety|blocked|prohibited|policy|content_filter|harmful)\b/i;

export async function performProviderJsonPost<T>(
  provider: ProviderName,
  url: string,
  headers: Record<string, string>,
  body: unknown,
  signal: AbortSignal,
  fetchImpl: FetchLike = fetch
): Promise<T> {
  let response: Response;
  try {
    response = await fetchImpl(url, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...headers
      },
      body: JSON.stringify(body),
      signal
    });
  } catch (error) {
    const isAbort = error instanceof Error && (error.name === 'AbortError' || error.name === 'TimeoutError');
    throw new ProviderError(
      provider,
      isAbort ? 'TIMEOUT' : 'NETWORK_ERROR',
      isAbort ? `${provider} request timed out` : `${provider} network request failed`,
      { retryable: true, cause: error }
    );
  }

  if (!response.ok) {
    const errText = await response.text().catch(() => '');
    const status = response.status;

    if (status === 401 || status === 403) {
      throw new ProviderError(provider, 'AUTH_ERROR', `${provider} authentication failed (${status})`, {
        statusCode: status,
        retryable: true
      });
    }
    if (status === 429) {
      throw new ProviderError(provider, 'RATE_LIMITED', `${provider} rate limited (${status})`, {
        statusCode: status,
        retryable: true
      });
    }
    if (status >= 500) {
      throw new ProviderError(provider, 'UPSTREAM_ERROR', `${provider} upstream error (${status})`, {
        statusCode: status,
        retryable: true
      });
    }
    if (status === 400 || status === 422) {
      const isSafety = SAFETY_REFUSAL_RE.test(errText);
      throw new ProviderError(
        provider,
        isSafety ? 'SAFETY_REFUSAL' : 'VALIDATION_ERROR',
        `${provider} rejected request (${status})`,
        {
          statusCode: status,
          retryable: false,
          isValidationOrSafetyRefusal: true
        }
      );
    }

    throw new ProviderError(provider, 'UPSTREAM_ERROR', `${provider} returned status ${status}`, {
      statusCode: status,
      retryable: false
    });
  }

  return (await response.json()) as T;
}
