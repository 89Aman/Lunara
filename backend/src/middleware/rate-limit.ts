export interface RateLimitResult {
  allowed: boolean;
  remaining: number;
  retryAfterSeconds: number;
}

export interface RateLimiter {
  consume(key: string): RateLimitResult;
}

export interface SlidingWindowOptions {
  maxRequests: number;
  windowMs: number;
  now?: () => number;
}

export function createSlidingWindowRateLimiter(options: SlidingWindowOptions): RateLimiter {
  const hits = new Map<string, number[]>();
  const nowFn = options.now ?? (() => Date.now());

  function consume(key: string): RateLimitResult {
    const now = nowFn();
    const cutoff = now - options.windowMs;
    const existing = hits.get(key) ?? [];
    const recent = existing.filter((ts) => ts > cutoff);

    if (recent.length >= options.maxRequests) {
      const oldest = recent[0] ?? now;
      const retryAfterMs = Math.max(1000, oldest + options.windowMs - now);
      hits.set(key, recent);
      return {
        allowed: false,
        remaining: 0,
        retryAfterSeconds: Math.ceil(retryAfterMs / 1000)
      };
    }

    recent.push(now);
    hits.set(key, recent);

    // Opportunistic cleanup to keep memory bounded.
    if (hits.size > 10_000) {
      for (const [entryKey, timestamps] of hits) {
        const active = timestamps.filter((ts) => ts > cutoff);
        if (active.length === 0) {
          hits.delete(entryKey);
        } else {
          hits.set(entryKey, active);
        }
      }
    }

    return {
      allowed: true,
      remaining: Math.max(0, options.maxRequests - recent.length),
      retryAfterSeconds: 0
    };
  }

  return { consume };
}
