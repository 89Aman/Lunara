import type { LocalDate } from './date.js';
import type { OwnerForecast, PartnerForecast } from './forecast.js';

export interface PeriodRecord {
  id: string;
  ownerId: string;
  startsOn: LocalDate;
  endsOn: LocalDate | null;
  revision: number;
  deleted: boolean;
}

export interface PeriodUpsertInput {
  id: string;
  ownerId: string;
  startsOn: LocalDate;
  endsOn: LocalDate | null;
  expectedRevision: number;
  deleted: boolean;
}

export type PeriodUpsertResult =
  | { status: 'created'; period: PeriodRecord }
  | { status: 'updated'; period: PeriodRecord }
  | { status: 'conflict'; current: PeriodRecord | null }
  | { status: 'overlap' }
  | { status: 'deletion_pending' };

export interface ShareRecord {
  id: string;
  ownerId: string;
  partnerId: string | null;
  expiresAt: string;
  showWindow: boolean;
  showCare: boolean;
  supportRequest: string | null;
  revokedAt: string | null;
}

export interface OnboardingState {
  completed: boolean;
  usualCycleLength: number | null;
  irregularMode: boolean;
}

export interface DailyLogRecord {
  logDate: LocalDate;
  flow: number;
  pain: number;
  moodMask: number;
  symptomMask: number;
  customTags: string[];
  note: string | null;
  revision: number;
  deleted: boolean;
  updatedAt: string;
}

export interface DailyLogUpsertInput {
  ownerId: string;
  logDate: LocalDate;
  flow: number;
  pain: number;
  moodMask: number;
  symptomMask: number;
  customTags: string[];
  note: string | null;
  expectedRevision: number;
  deleted: boolean;
  now: Date;
}

export type DailyLogUpsertResult =
  | { status: 'created'; dailyLog: DailyLogRecord; syncVersion: number }
  | { status: 'updated'; dailyLog: DailyLogRecord; syncVersion: number }
  | { status: 'conflict'; current: DailyLogRecord | null }
  | { status: 'deletion_pending' };

export interface ProfileSettingsUpdateInput {
  ownerId: string;
  irregularMode?: boolean | undefined;
  usualCycleLength?: number | null | undefined;
  timeZone?: string | undefined;
  now: Date;
}

export type ProfileSettingsUpdateResult =
  | { status: 'ok'; onboarding: OnboardingState; syncVersion: number }
  | { status: 'deletion_pending' };

export interface CareProduct {
  id: string;
  name: string;
  packSize: string;
  category: string;
  url: string;
}

export interface CarePreferences {
  hiddenCategories: string[];
}

export interface SharedCareResult {
  active: boolean;
  products: CareProduct[];
}

export interface SharedPeriodRange {
  startsOn: LocalDate;
  endsOn: LocalDate | null;
}

export interface SharedViewResult {
  id: string;
  forecast: PartnerForecast | null;
  supportRequest: string | null;
  periods?: SharedPeriodRange[];
  usualCycleLength?: number | null;
  medianCycleLength?: number | null;
  irregularMode?: boolean;
}

export interface DeletionRecord {
  ownerId: string;
  requestedAt: string;
}

export interface ExportResult {
  bucket: string;
  objectPath: string;
  expiresAt: string;
}

export interface OwnerBootstrapOptions {
  dailyLogsSince?: LocalDate | undefined;
}

export interface OwnerBootstrapData {
  syncVersion: number;
  onboarding: OnboardingState;
  periods: PeriodRecord[];
  dailyLogs: DailyLogRecord[];
  forecast: OwnerForecast;
  carePreferences: CarePreferences;
  shares: ShareRecord[];
}
