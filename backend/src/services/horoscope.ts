import { z } from 'zod';

export const ZODIAC_SIGNS = [
  'aries',
  'taurus',
  'gemini',
  'cancer',
  'leo',
  'virgo',
  'libra',
  'scorpio',
  'sagittarius',
  'capricorn',
  'aquarius',
  'pisces'
] as const;

export type ZodiacSign = (typeof ZODIAC_SIGNS)[number];

export const HOROSCOPE_API_BASE_URL =
  'https://horoscope-app-api.vercel.app/api/v1/get-horoscope/daily';

export interface HoroscopeResult {
  sign: ZodiacSign;
  date: string;
  text: string;
  source: 'live' | 'fallback';
  cached: boolean;
}

export type HoroscopeFetcher = (
  sign: ZodiacSign,
  signal: AbortSignal
) => Promise<{ date?: string | undefined; text: string }>;

export interface HoroscopeService {
  getDailyHoroscope(sign: ZodiacSign): Promise<HoroscopeResult>;
}

const upstreamHoroscopeSchema = z.object({
  data: z.object({
    date: z.string().trim().min(1).optional(),
    horoscope_data: z.string().trim().min(1)
  })
});

const FALLBACK_HOROSCOPES: Record<ZodiacSign, string> = {
  aries: 'Take a steady breath today and pace your energy toward what matters most.',
  taurus: 'Ground yourself in small comforts and give your body unhurried rest.',
  gemini: 'Keep your plans light today so you have room for curiosity and quiet.',
  cancer: 'Honor your emotional bandwidth and lean on gentle routines.',
  leo: 'Channel your warmth into one meaningful priority without overextending.',
  virgo: 'Simplify your to-do list and let good enough be plenty today.',
  libra: 'Seek balance between helping others and protecting your own calm.',
  scorpio: 'Trust your intuition and give yourself space to recharge.',
  sagittarius: 'Stay open to a fresh perspective while keeping your schedule realistic.',
  capricorn: 'Steady, unhurried progress will carry you further than rushing today.',
  aquarius: 'Step back for a clearer view and give your mind a quiet reset.',
  pisces: 'Move gently through the day and make time for rest and reflection.'
};

interface CachedHoroscopeEntry {
  utcDate: string;
  date: string;
  text: string;
}

async function defaultHoroscopeFetcher(
  sign: ZodiacSign,
  signal: AbortSignal
): Promise<{ date?: string | undefined; text: string }> {
  const url = `${HOROSCOPE_API_BASE_URL}?sign=${encodeURIComponent(sign)}&day=TODAY`;
  const response = await fetch(url, {
    method: 'GET',
    headers: { accept: 'application/json' },
    signal
  });

  if (!response.ok) {
    throw new Error(`Horoscope upstream returned HTTP ${response.status}`);
  }

  const parsed = upstreamHoroscopeSchema.parse(await response.json());
  return {
    date: parsed.data.date,
    text: parsed.data.horoscope_data
  };
}

/**
 * Creates a lightweight daily-cached horoscope service keyed by UTC date and sign.
 * Evicts prior-day entries on write to keep memory bounded in Cloud Run.
 */
export function createHoroscopeService(options?: {
  fetcher?: HoroscopeFetcher;
  now?: () => Date;
  timeoutMs?: number;
}): HoroscopeService {
  const fetcher = options?.fetcher ?? defaultHoroscopeFetcher;
  const nowFn = options?.now ?? (() => new Date());
  const timeoutMs = options?.timeoutMs ?? 3_000;
  const cache = new Map<string, CachedHoroscopeEntry>();

  function pruneOldDates(currentUtcDate: string): void {
    for (const [key, entry] of cache.entries()) {
      if (entry.utcDate !== currentUtcDate) {
        cache.delete(key);
      }
    }
  }

  return {
    async getDailyHoroscope(sign: ZodiacSign): Promise<HoroscopeResult> {
      const utcDate = nowFn().toISOString().slice(0, 10);
      const cacheKey = `${utcDate}:${sign}`;
      const existing = cache.get(cacheKey);
      if (existing) {
        return {
          sign,
          date: existing.date,
          text: existing.text,
          source: 'live',
          cached: true
        };
      }

      try {
        const fetched = await fetcher(sign, AbortSignal.timeout(timeoutMs));
        const resolvedDate = fetched.date ?? utcDate;

        pruneOldDates(utcDate);
        cache.set(cacheKey, {
          utcDate,
          date: resolvedDate,
          text: fetched.text
        });

        return {
          sign,
          date: resolvedDate,
          text: fetched.text,
          source: 'live',
          cached: false
        };
      } catch {
        return {
          sign,
          date: utcDate,
          text: FALLBACK_HOROSCOPES[sign],
          source: 'fallback',
          cached: false
        };
      }
    }
  };
}
