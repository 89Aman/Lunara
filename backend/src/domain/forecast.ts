import { addDays, compareLocalDates, diffDays, type LocalDate } from './date.js';

export const FORECAST_MAX_STARTS = 7;
export const FORECAST_MIN_INTERVALS = 3;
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
  windowStartOn: LocalDate;
  windowEndOn: LocalDate;
  medianIntervalDays: number;
  shortestIntervalDays: number;
  longestIntervalDays: number;
  observedStarts: number;
  observedIntervals: number;
}

export type OwnerForecast = InsufficientForecast | ReadyForecast;

export type PartnerForecast =
  | InsufficientForecast
  | {
      status: 'ready';
      predictedStartOn: LocalDate;
      windowStartOn: LocalDate;
      windowEndOn: LocalDate;
      medianIntervalDays: number;
      shortestIntervalDays: number;
      longestIntervalDays: number;
      observedIntervals: number;
    };

/**
 * Compute cycle forecast from confirmed period start dates.
 * Uses the latest seven confirmed starts, requires at least three completed intervals,
 * adds the median interval (rounded to nearest day) to the latest start, and sets
 * descriptive window bounds from the shortest and longest observed intervals.
 */
export function computeForecast(confirmedStartDates: readonly LocalDate[]): OwnerForecast {
  // Deduplicate and sort descending to take the latest 7 confirmed starts.
  const uniqueDescending = Array.from(new Set(confirmedStartDates)).sort((a, b) =>
    compareLocalDates(b, a)
  );
  const latestStarts = uniqueDescending.slice(0, FORECAST_MAX_STARTS);

  if (latestStarts.length < FORECAST_MIN_STARTS) {
    const observedStarts = latestStarts.length;
    return {
      status: 'insufficient_history',
      requiredStarts: FORECAST_MIN_STARTS,
      observedStarts,
      startsNeeded: FORECAST_MIN_STARTS - observedStarts,
      observedIntervals: Math.max(0, observedStarts - 1)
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

  if (intervals.length < FORECAST_MIN_INTERVALS) {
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
  const shortestIntervalDays = sortedIntervals[0]!;
  const longestIntervalDays = sortedIntervals[sortedIntervals.length - 1]!;
  const latestStartOn = chronological[chronological.length - 1]!;

  return {
    status: 'ready',
    latestStartOn,
    predictedStartOn: addDays(latestStartOn, medianIntervalDays),
    windowStartOn: addDays(latestStartOn, shortestIntervalDays),
    windowEndOn: addDays(latestStartOn, longestIntervalDays),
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
