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
}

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

export interface SharedViewResult {
  id: string;
  forecast: PartnerForecast | null;
  supportRequest: string | null;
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

export interface OwnerBootstrapData {
  onboarding: OnboardingState;
  periods: PeriodRecord[];
  forecast: OwnerForecast;
  carePreferences: CarePreferences;
  shares: ShareRecord[];
}
