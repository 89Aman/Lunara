import { addDays, compareLocalDates, diffDays, type LocalDate } from './date.js';

export const FORECAST_MAX_STARTS = 7;
export const FORECAST_MIN_INTERVALS = 1;
export const FORECAST_RANGE_MIN_INTERVALS = 3;
export const FORECAST_MIN_STARTS = FORECAST_MIN_INTERVALS + 1;

export interface InsufficientForecast {
  status: 'insufficient_history';
  requiredStarts: number;
  observedStarts: number;
  startsNeeded: number;
  observedIntervals: number;
}

export interface ReadyForecast {
  status: 'ready';
  latestStartOn: LocalDate;
  predictedStartOn: LocalDate;
  windowStartOn: LocalDate | null;
  windowEndOn: LocalDate | null;
  medianIntervalDays: number;
  shortestIntervalDays: number | null;
  longestIntervalDays: number | null;
  observedStarts: number;
  observedIntervals: number;
}

export type OwnerForecast = InsufficientForecast | ReadyForecast;

export type PartnerForecast =
  | InsufficientForecast
  | {
      status: 'ready';
      predictedStartOn: LocalDate;
      windowStartOn: LocalDate | null;
      windowEndOn: LocalDate | null;
      medianIntervalDays: number;
      shortestIntervalDays: number | null;
      longestIntervalDays: number | null;
      observedIntervals: number;
    };

/**
 * Compute cycle forecast from confirmed period start dates and optional user usual cycle length.
 * Uses up to the latest seven confirmed starts (up to six intervals).
 * Requires at least one observed interval, or one confirmed start plus usualCycleLength.
 * Includes descriptive window bounds only when at least three observed intervals exist.
 */
export function computeForecast(
  confirmedStartDates: readonly LocalDate[],
  usualCycleLength: number | null = null
): OwnerForecast {
  // Deduplicate and sort descending to take the latest 7 confirmed starts.
  const uniqueDescending = Array.from(new Set(confirmedStartDates)).sort((a, b) =>
    compareLocalDates(b, a)
  );
  const latestStarts = uniqueDescending.slice(0, FORECAST_MAX_STARTS);
  const hasUsualCycleLength =
    typeof usualCycleLength === 'number' &&
    Number.isInteger(usualCycleLength) &&
    usualCycleLength > 0;

  if (latestStarts.length === 0) {
    const requiredStarts = hasUsualCycleLength ? 1 : FORECAST_MIN_STARTS;
    return {
      status: 'insufficient_history',
      requiredStarts,
      observedStarts: 0,
      startsNeeded: requiredStarts,
      observedIntervals: 0
    };
  }

  // Sort ascending to calculate consecutive cycle intervals.
  const chronological = [...latestStarts].reverse();
  const intervals: number[] = [];

  for (let i = 1; i < chronological.length; i += 1) {
    const prev = chronological[i - 1];
    const curr = chronological[i];
    if (prev !== undefined && curr !== undefined) {
      const interval = diffDays(curr, prev);
      if (interval > 0) {
        intervals.push(interval);
      }
    }
  }

  const latestStartOn = chronological[chronological.length - 1]!;

  if (intervals.length < FORECAST_MIN_INTERVALS) {
    if (hasUsualCycleLength) {
      return {
        status: 'ready',
        latestStartOn,
        predictedStartOn: addDays(latestStartOn, usualCycleLength),
        windowStartOn: null,
        windowEndOn: null,
        medianIntervalDays: usualCycleLength,
        shortestIntervalDays: null,
        longestIntervalDays: null,
        observedStarts: chronological.length,
        observedIntervals: 0
      };
    }

    return {
      status: 'insufficient_history',
      requiredStarts: FORECAST_MIN_STARTS,
      observedStarts: chronological.length,
      startsNeeded: Math.max(1, FORECAST_MIN_STARTS - chronological.length),
      observedIntervals: intervals.length
    };
  }

  const sortedIntervals = [...intervals].sort((a, b) => a - b);
  const mid = Math.floor(sortedIntervals.length / 2);
  const rawMedian =
    sortedIntervals.length % 2 === 1
      ? sortedIntervals[mid]!
      : (sortedIntervals[mid - 1]! + sortedIntervals[mid]!) / 2;

  const medianIntervalDays = Math.round(rawMedian);
  const hasRange = intervals.length >= FORECAST_RANGE_MIN_INTERVALS;
  const shortestIntervalDays = hasRange ? sortedIntervals[0]! : null;
  const longestIntervalDays = hasRange ? sortedIntervals[sortedIntervals.length - 1]! : null;

  return {
    status: 'ready',
    latestStartOn,
    predictedStartOn: addDays(latestStartOn, medianIntervalDays),
    windowStartOn: shortestIntervalDays !== null ? addDays(latestStartOn, shortestIntervalDays) : null,
    windowEndOn: longestIntervalDays !== null ? addDays(latestStartOn, longestIntervalDays) : null,
    medianIntervalDays,
    shortestIntervalDays,
    longestIntervalDays,
    observedStarts: chronological.length,
    observedIntervals: intervals.length
  };
}

/**
 * Strip historical anchor date (latestStartOn) when projecting forecast to a partner.
 */
export function toPartnerForecast(forecast: OwnerForecast): PartnerForecast {
  if (forecast.status === 'insufficient_history') {
    return forecast;
  }

  return {
    status: 'ready',
    predictedStartOn: forecast.predictedStartOn,
    windowStartOn: forecast.windowStartOn,
    windowEndOn: forecast.windowEndOn,
    medianIntervalDays: forecast.medianIntervalDays,
    shortestIntervalDays: forecast.shortestIntervalDays,
    longestIntervalDays: forecast.longestIntervalDays,
    observedIntervals: forecast.observedIntervals
  };
}
