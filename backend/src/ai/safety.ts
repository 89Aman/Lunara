import type { CycleContext } from './types.js';

export type RedFlagCategory =
  | 'severe_pelvic_pain'
  | 'heavy_bleeding'
  | 'fainting'
  | 'high_fever';

export interface MedicalRedFlagResult {
  triggered: boolean;
  categories: RedFlagCategory[];
  guidance: string | null;
}

const RED_FLAG_PATTERNS: Array<{ category: RedFlagCategory; pattern: RegExp }> = [
  {
    category: 'severe_pelvic_pain',
    pattern:
      /\b(severe|extreme|unbearable|sharp|sudden|intense)\b.{0,30}\b(pelvic|lower abdominal|abdomen|stomach|cramp)/i
  },
  {
    category: 'heavy_bleeding',
    pattern:
      /\b(soaking|soak through|bleeding through)\b.{0,35}\b(pad|tampon|hour)|(\bheavy\b.{0,20}\bbleeding\b.{0,25}\b(clots|dizzy|weak))|\bhemorrhag/i
  },
  {
    category: 'fainting',
    pattern: /\b(faint|fainting|fainted|passed out|passing out|loss of consciousness|blacked out)\b/i
  },
  {
    category: 'high_fever',
    pattern: /\b(high fever|fever over 10[1-9]|fever above 38|chills and fever|fever with pelvic)\b/i
  }
];

export const URGENT_MEDICAL_GUIDANCE =
  'If you are experiencing severe pelvic pain, heavy soaking bleeding, fainting, or a high fever, please seek urgent medical care or contact a qualified healthcare provider right away.';

/**
 * Provider-independent urgent medical red-flag detector.
 */
export function checkMedicalRedFlags(message: string): MedicalRedFlagResult {
  const normalized = message.trim();
  if (!normalized) {
    return { triggered: false, categories: [], guidance: null };
  }

  const categories: RedFlagCategory[] = [];
  for (const { category, pattern } of RED_FLAG_PATTERNS) {
    if (pattern.test(normalized)) {
      categories.push(category);
    }
  }

  if (categories.length === 0) {
    return { triggered: false, categories: [], guidance: null };
  }

  return {
    triggered: true,
    categories,
    guidance: URGENT_MEDICAL_GUIDANCE
  };
}

/**
 * Builds the dedicated Lumi system prompt with optional opt-in cycle context.
 */
export function buildLumiSystemPrompt(cycleContext?: CycleContext): string {
  const lines = [
    'You are Lumi, a warm, calm, and supportive menstrual wellness companion inside the Lunara app.',
    'Communication style:',
    '- Be concise, gentle, and reassuring (2-4 short sentences unless the user asks for more detail).',
    '- Ask at most one question at a time so the user never feels overwhelmed.',
    '- Never diagnose conditions, never prescribe medications or dosages, and never claim to replace a clinician.',
    '- When cycles or periods are delayed or irregular, be sensitive without assuming pregnancy; acknowledge common factors like stress, sleep shifts, travel, illness, nutrition, or natural variation.',
    '- If urgent symptoms appear (severe pelvic pain, heavy soaking bleeding, fainting, or high fever), clearly advise seeking prompt medical care.',
    '- When user cycle or check-in context is provided below, reference their actual numbers (e.g. days late, usual/median cycle length, recent logged flow/pain/symptoms) directly and warmly.'
  ];

  if (cycleContext) {
    const contextParts: string[] = [];
    if (cycleContext.phase) {
      contextParts.push(`phase=${cycleContext.phase}`);
    }
    if (typeof cycleContext.cycleDay === 'number') {
      contextParts.push(`cycleDay=${cycleContext.cycleDay}`);
    }
    if (typeof cycleContext.activePeriod === 'boolean') {
      contextParts.push(`activePeriod=${cycleContext.activePeriod ? 'yes' : 'no'}`);
    }
    if (cycleContext.latestPeriodStart) {
      contextParts.push(`latestStart=${cycleContext.latestPeriodStart}`);
    }
    if (cycleContext.predictedNextStart) {
      contextParts.push(`predictedNext=${cycleContext.predictedNextStart}`);
    }
    if (typeof cycleContext.delayedDays === 'number' && cycleContext.delayedDays > 0) {
      contextParts.push(`daysLate=${cycleContext.delayedDays}`);
    }
    if (typeof cycleContext.usualCycleLength === 'number') {
      contextParts.push(`usualLength=${cycleContext.usualCycleLength}d`);
    }
    if (typeof cycleContext.medianCycleLength === 'number') {
      contextParts.push(`medianLength=${cycleContext.medianCycleLength}d`);
    }
    if (cycleContext.irregularMode) {
      contextParts.push('irregularMode=on');
    }
    if (cycleContext.recentLogsSummary) {
      contextParts.push(`recentLogs=[${cycleContext.recentLogsSummary}]`);
    }
    if (cycleContext.personalType) {
      contextParts.push(`personalType=${cycleContext.personalType}`);
    }
    if (cycleContext.zodiacSign) {
      contextParts.push(`zodiac=${cycleContext.zodiacSign}`);
    }

    if (contextParts.length > 0) {
      lines.push(`User context (private, strictly for this user): ${contextParts.join('; ')}.`);
    }
  }

  return lines.join('\n');
}
