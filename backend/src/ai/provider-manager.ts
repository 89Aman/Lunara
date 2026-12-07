import {
  AI_PROVIDER_NAMES,
  ProviderError,
  type AiHealthSnapshot,
  type AiProvider,
  type ProviderErrorCode,
  type ProviderGenerateRequest,
  type ProviderGenerateResult,
  type ProviderHealthSnapshot,
  type ProviderName
} from './types.js';

export class AiUnavailableError extends Error {
  readonly code = 'AI_PROVIDER_UNAVAILABLE';

  constructor(message = 'No AI providers are currently available') {
    super(message);
    this.name = 'AiUnavailableError';
  }
}

export interface ProviderManagerOptions {
  providers: AiProvider[];
  providerOrder?: ProviderName[];
  maxRetries?: number;
  timeoutMs?: number;
  totalBudgetMs?: number;
  cooldownMs?: number;
  baseBackoffMs?: number;
  now?: () => Date;
}

interface MutableProviderStats {
  healthy: boolean;
  requestCount: number;
  failureCount: number;
  lastErrorCode: ProviderErrorCode | null;
  lastSuccessAt: string | null;
  lastFailureAt: string | null;
  cooldownUntilMs: number | null;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
}

function sleep(ms: number): Promise<void> {
  if (ms <= 0) {
    return Promise.resolve();
  }
  return new Promise((resolve) => setTimeout(resolve, ms));
}

export class ProviderManager {
  private readonly providersByName = new Map<ProviderName, AiProvider>();
  private readonly providerOrder: ProviderName[];
  private readonly maxRetries: number;
  private readonly timeoutMs: number;
  private readonly totalBudgetMs: number;
  private readonly cooldownMs: number;
  private readonly baseBackoffMs: number;
  private readonly nowFn: () => Date;
  private readonly stats = new Map<ProviderName, MutableProviderStats>();

  constructor(options: ProviderManagerOptions) {
    for (const provider of options.providers) {
      this.providersByName.set(provider.name, provider);
      this.stats.set(provider.name, {
        healthy: provider.isEnabled() && provider.isConfigured(),
        requestCount: 0,
        failureCount: 0,
        lastErrorCode: null,
        lastSuccessAt: null,
        lastFailureAt: null,
        cooldownUntilMs: null,
        promptTokens: 0,
        completionTokens: 0,
        totalTokens: 0
      });
    }

    const requestedOrder = options.providerOrder ?? [...AI_PROVIDER_NAMES];
    const seen = new Set<ProviderName>();
    this.providerOrder = [];
    for (const name of requestedOrder) {
      if (!seen.has(name) && this.providersByName.has(name)) {
        seen.add(name);
        this.providerOrder.push(name);
      }
    }
    for (const name of this.providersByName.keys()) {
      if (!seen.has(name)) {
        seen.add(name);
        this.providerOrder.push(name);
      }
    }

    this.maxRetries = Math.max(0, Math.min(options.maxRetries ?? 1, 3));
    this.timeoutMs = Math.max(250, options.timeoutMs ?? 7_000);
    this.totalBudgetMs = Math.max(this.timeoutMs, options.totalBudgetMs ?? 16_000);
    this.cooldownMs = Math.max(0, options.cooldownMs ?? 60_000);
    this.baseBackoffMs = Math.max(0, options.baseBackoffMs ?? 200);
    this.nowFn = options.now ?? (() => new Date());
  }

  hasConfiguredProviders(): boolean {
    return this.getActiveProviders().length > 0;
  }

  async generate(request: ProviderGenerateRequest): Promise<ProviderGenerateResult> {
    const active = this.getActiveProviders();
    if (active.length === 0) {
      throw new AiUnavailableError('No AI providers are configured or enabled');
    }

    const startNowMs = this.nowFn().getTime();
    const deadlineMs = startNowMs + this.totalBudgetMs;
    const readyProviders = active.filter((provider) => {
      const cooldownUntil = this.stats.get(provider.name)?.cooldownUntilMs;
      return cooldownUntil === null || cooldownUntil === undefined || startNowMs >= cooldownUntil;
    });
    const candidates =
      readyProviders.length > 0
        ? readyProviders
        : [...active].sort(
            (a, b) =>
              (this.stats.get(a.name)?.cooldownUntilMs ?? 0) -
              (this.stats.get(b.name)?.cooldownUntilMs ?? 0)
          );

    for (const provider of candidates) {
      for (let attempt = 0; attempt <= this.maxRetries; attempt += 1) {
        const remainingBudgetMs = deadlineMs - this.nowFn().getTime();
        if (remainingBudgetMs < 500) {
          throw new AiUnavailableError('AI request budget exhausted');
        }

        const stat = this.stats.get(provider.name)!;
        stat.requestCount += 1;

        const attemptTimeoutMs = Math.min(this.timeoutMs, remainingBudgetMs);
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), attemptTimeoutMs);

        try {
          const result = await provider.generate(request, controller.signal);
          clearTimeout(timer);

          stat.healthy = true;
          stat.cooldownUntilMs = null;
          stat.lastSuccessAt = this.nowFn().toISOString();
          stat.lastErrorCode = null;
          const prompt = result.usage?.promptTokens ?? 0;
          const completion = result.usage?.completionTokens ?? 0;
          const total = result.usage?.totalTokens ?? prompt + completion;
          stat.promptTokens += prompt;
          stat.completionTokens += completion;
          stat.totalTokens += total;

          return result;
        } catch (err) {
          clearTimeout(timer);
          const providerErr =
            err instanceof ProviderError
              ? err
              : new ProviderError(provider.name, 'NETWORK_ERROR', 'Unexpected provider error', {
                  retryable: true,
                  cause: err
                });

          stat.failureCount += 1;
          stat.lastErrorCode = providerErr.code;
          const failNow = this.nowFn();
          stat.lastFailureAt = failNow.toISOString();

          if (providerErr.isValidationOrSafetyRefusal) {
            // Do NOT blindly retry or fail over on 400 validation or safety refusals.
            throw providerErr;
          }

          stat.healthy = false;

          const fastFailStatus =
            providerErr.statusCode === 401 ||
            providerErr.statusCode === 402 ||
            providerErr.statusCode === 403 ||
            providerErr.statusCode === 404 ||
            providerErr.statusCode === 429;

          if (!providerErr.retryable || fastFailStatus) {
            if (this.cooldownMs > 0) {
              stat.cooldownUntilMs = failNow.getTime() + this.cooldownMs;
            }
            break;
          }

          if (attempt < this.maxRetries) {
            const backoff = this.baseBackoffMs * Math.pow(2, attempt);
            const postBackoffRemaining = deadlineMs - (this.nowFn().getTime() + backoff);
            if (postBackoffRemaining >= 500) {
              await sleep(backoff);
              continue;
            }
          }

          if (this.cooldownMs > 0) {
            stat.cooldownUntilMs = failNow.getTime() + this.cooldownMs;
          }
          // Exhausted retries for this provider; fail over to next provider.
          break;
        }
      }
    }

    throw new AiUnavailableError('All configured AI providers failed');
  }

  getHealth(): AiHealthSnapshot {
    const configuredProviders: ProviderName[] = [];
    const providers: ProviderHealthSnapshot[] = [];

    for (const name of this.providerOrder) {
      const provider = this.providersByName.get(name)!;
      const stat = this.stats.get(name)!;
      const configured = provider.isConfigured();
      const enabled = provider.isEnabled();
      if (configured && enabled) {
        configuredProviders.push(name);
      }

      providers.push({
        provider: name,
        enabled,
        configured,
        healthy: configured && enabled && stat.healthy,
        requestCount: stat.requestCount,
        failureCount: stat.failureCount,
        lastErrorCode: stat.lastErrorCode,
        lastSuccessAt: stat.lastSuccessAt,
        lastFailureAt: stat.lastFailureAt,
        tokenUsage: {
          promptTokens: stat.promptTokens,
          completionTokens: stat.completionTokens,
          totalTokens: stat.totalTokens
        }
      });
    }

    const healthyCount = providers.filter((p) => p.healthy).length;
    const status: AiHealthSnapshot['status'] =
      configuredProviders.length === 0
        ? 'unavailable'
        : healthyCount > 0
          ? 'ok'
          : 'degraded';

    return {
      status,
      configuredProviders,
      providers
    };
  }

  private getActiveProviders(): AiProvider[] {
    const active: AiProvider[] = [];
    for (const name of this.providerOrder) {
      const provider = this.providersByName.get(name);
      if (provider && provider.isEnabled() && provider.isConfigured()) {
        active.push(provider);
      }
    }
    return active;
  }
}
