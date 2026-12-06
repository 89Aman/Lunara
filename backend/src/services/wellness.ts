export interface WellnessTip {
  id: string;
  phase: 'period' | 'follicular' | 'ovulation' | 'luteal' | 'general';
  title: string;
  body: string;
  tag: string;
}

export interface WellnessArticle {
  id: string;
  title: string;
  summary: string;
  source: string;
  category: string;
  url: string;
}

export interface WellnessFeed {
  tips: WellnessTip[];
  articles: WellnessArticle[];
  suggestions: string[];
}

const WELLNESS_FEED: WellnessFeed = {
  tips: [
    {
      id: 'tip-period-warmth',
      phase: 'period',
      title: 'Gentle warmth for cramps',
      body: 'A warm compress on your lower abdomen for 15-20 minutes helps relax uterine muscles and ease discomfort.',
      tag: 'Comfort'
    },
    {
      id: 'tip-period-iron',
      phase: 'period',
      title: 'Replenish iron and fluids',
      body: 'Pair iron-rich foods like spinach, lentils, or dates with vitamin C and warm herbal tea to stay steady.',
      tag: 'Nutrition'
    },
    {
      id: 'tip-follicular-energy',
      phase: 'follicular',
      title: 'Build gentle momentum',
      body: 'As energy rises after your period, try light strength work, brisk walks, and fresh protein-rich meals.',
      tag: 'Movement'
    },
    {
      id: 'tip-ovulation-hydrate',
      phase: 'ovulation',
      title: 'Stay cool and hydrated',
      body: 'Mid-cycle energy often peaks. Keep water nearby, eat fiber-rich greens, and note how your body feels.',
      tag: 'Balance'
    },
    {
      id: 'tip-luteal-rest',
      phase: 'luteal',
      title: 'Protect evening rest',
      body: 'Magnesium-rich snacks like dark chocolate, pumpkin seeds, or oats and an earlier bedtime help ease pre-period tension.',
      tag: 'Rest'
    },
    {
      id: 'tip-general-breath',
      phase: 'general',
      title: 'Two-minute calm reset',
      body: 'Inhale slowly for 4 seconds, hold for 4, and exhale for 6 to settle your nervous system anytime.',
      tag: 'Mindfulness'
    }
  ],
  articles: [
    {
      id: 'art-who-menstrual',
      title: 'Menstrual health and cycle literacy',
      summary: 'World Health Organization overview on menstrual health, hygiene, and understanding normal cycle variation.',
      source: 'WHO',
      category: 'Cycle Health',
      url: 'https://www.who.int/news-room/fact-sheets'
    },
    {
      id: 'art-acog-period',
      title: 'Managing period cramps and pelvic comfort',
      summary: 'Evidence-based guidance from OB-GYNs on relieving dysmenorrhea and knowing when to consult a clinician.',
      source: 'ACOG',
      category: 'Symptom Care',
      url: 'https://www.acog.org/womens-health/faqs/dysmenorrhea-painful-periods'
    },
    {
      id: 'art-womenshealth-cycle',
      title: 'Your menstrual cycle phases explained',
      summary: 'Clear breakdown of menstrual, follicular, ovulation, and luteal phases and how hormones shift across the month.',
      source: 'Office on Women\'s Health',
      category: 'Education',
      url: 'https://womenshealth.gov/menstrual-cycle/your-menstrual-cycle'
    },
    {
      id: 'art-nih-sleep',
      title: 'Sleep, stress, and hormonal balance',
      summary: 'How consistent sleep schedules and stress reduction support steadier cycles and mood.',
      source: 'NIH',
      category: 'Wellness',
      url: 'https://www.nichd.nih.gov/health/topics/menstruation'
    }
  ],
  suggestions: [
    'Keep a warm water bottle and favorite herbal tea ready two days before your period starts.',
    'Log cycle start dates consistently so your 2-day reminder and phase calendar stay accurate.',
    'Gentle stretching or a 15-minute walk can ease bloating and low back stiffness.',
    'If pain interferes with daily life or cycles shift sharply, reach out to a healthcare professional.'
  ]
};

export function getWellnessFeed(): WellnessFeed {
  return WELLNESS_FEED;
}
