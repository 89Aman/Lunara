export type LocalDate = string;

const LOCAL_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;
const MS_PER_DAY = 86_400_000;

export function parseLocalDateToEpochDay(value: string): number {
  const match = LOCAL_DATE_PATTERN.exec(value);
  if (!match) {
    throw new Error(`Invalid local date format: ${value}`);
  }

  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);

  if (month < 1 || month > 12 || day < 1 || day > 31) {
    throw new Error(`Invalid calendar date: ${value}`);
  }

  const utcMs = Date.UTC(year, month - 1, day);
  const check = new Date(utcMs);

  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() + 1 !== month ||
    check.getUTCDate() !== day
  ) {
    throw new Error(`Non-existent calendar date: ${value}`);
  }

  return Math.floor(utcMs / MS_PER_DAY);
}

export function isValidLocalDate(value: string): boolean {
  try {
    parseLocalDateToEpochDay(value);
    return true;
  } catch {
    return false;
  }
}

export function formatEpochDayToLocalDate(epochDay: number): LocalDate {
  if (!Number.isInteger(epochDay)) {
    throw new Error(`Epoch day must be an integer: ${epochDay}`);
  }
  const date = new Date(epochDay * MS_PER_DAY);
  const year = String(date.getUTCFullYear()).padStart(4, '0');
  const month = String(date.getUTCMonth() + 1).padStart(2, '0');
  const day = String(date.getUTCDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function diffDays(later: LocalDate, earlier: LocalDate): number {
  return parseLocalDateToEpochDay(later) - parseLocalDateToEpochDay(earlier);
}

export function addDays(date: LocalDate, days: number): LocalDate {
  return formatEpochDayToLocalDate(parseLocalDateToEpochDay(date) + days);
}

export function compareLocalDates(a: LocalDate, b: LocalDate): number {
  return parseLocalDateToEpochDay(a) - parseLocalDateToEpochDay(b);
}

export function rangesOverlap(
  aStart: LocalDate,
  aEnd: LocalDate | null,
  bStart: LocalDate,
  bEnd: LocalDate | null
): boolean {
  const aS = parseLocalDateToEpochDay(aStart);
  const aE = aEnd === null ? aS : parseLocalDateToEpochDay(aEnd);
  const bS = parseLocalDateToEpochDay(bStart);
  const bE = bEnd === null ? bS : parseLocalDateToEpochDay(bEnd);
  return aS <= bE && bS <= aE;
}
