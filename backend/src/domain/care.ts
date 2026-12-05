import { diffDays, formatDateInTimeZone } from './date.js';
import type { CareProduct, PeriodRecord } from './types.js';

export const CARE_ACTIVE_WINDOW_DAYS = 7;
export const CARE_PRODUCTS_MAX_COUNT = 4;

export const DEFAULT_CARE_PRODUCTS: readonly CareProduct[] = [
  {
    id: '19501',
    name: 'Amul dark chocolate',
    packSize: '150 g',
    category: 'chocolate',
    url: 'https://blinkit.com/prn/product/prid/19501'
  },
  {
    id: '20227',
    name: 'Whisper Ultra Sanitary pads',
    packSize: '15 pcs',
    category: 'pads',
    url: 'https://blinkit.com/prn/product/prid/20227'
  },
  {
    id: '480464',
    name: 'Hicks C-19 Comfort hot water bag',
    packSize: '1 pc',
    category: 'heat',
    url: 'https://blinkit.com/prn/product/prid/480464'
  }
];

/**
 * Care is active only when the owner's latest non-deleted confirmed period start
 * is not in the future, has not ended, and falls within 7 local-calendar days
 * (days 0..6 inclusive) in the tracker's IANA timezone.
 */
export function isCarePeriodActive(
  latestPeriod: PeriodRecord | null,
  now: Date,
  timeZone: string
): boolean {
  if (!latestPeriod || latestPeriod.deleted || latestPeriod.endsOn !== null) {
    return false;
  }

  const todayLocalDate = formatDateInTimeZone(now, timeZone);
  const daysSinceStart = diffDays(todayLocalDate, latestPeriod.startsOn);
  return daysSinceStart >= 0 && daysSinceStart < CARE_ACTIVE_WINDOW_DAYS;
}

export function filterCareProducts(
  products: readonly CareProduct[],
  hiddenCategories: readonly string[] = []
): CareProduct[] {
  if (hiddenCategories.length === 0) {
    return products.slice(0, CARE_PRODUCTS_MAX_COUNT).map((product) => ({ ...product }));
  }

  const hidden = new Set(hiddenCategories.map((c) => c.trim().toLowerCase()));
  return products
    .filter((product) => !hidden.has(product.category.trim().toLowerCase()))
    .slice(0, CARE_PRODUCTS_MAX_COUNT)
    .map((product) => ({ ...product }));
}
