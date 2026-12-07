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
  imageUrl: string;
  readTimeMinutes: number;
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
      summary: 'World Health Organization overview on menstrual health, cycle tracking, and understanding normal variation.',
      source: 'WHO',
      category: 'Menstrual Health',
      url: 'https://www.who.int/news-room/fact-sheets',
      imageUrl: 'https://images.unsplash.com/photo-1518611012118-696072aa579a?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 4
    },
    {
      id: 'art-womenshealth-hormones',
      title: 'How hormones shift across your cycle',
      summary: 'Clear breakdown of estrogen and progesterone patterns across menstrual, follicular, ovulation, and luteal phases.',
      source: 'Office on Women\'s Health',
      category: 'Hormonal Changes',
      url: 'https://womenshealth.gov/menstrual-cycle/your-menstrual-cycle',
      imageUrl: 'https://images.unsplash.com/photo-1506126613408-eca07ce68773?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 5
    },
    {
      id: 'art-nutrition-iron',
      title: 'Iron, magnesium, and cycle-steady nutrition',
      summary: 'Practical ways to replenish iron, hydration, and key micronutrients before and during your period.',
      source: 'NIH',
      category: 'Nutrition',
      url: 'https://ods.od.nih.gov/factsheets/Iron-Consumer/',
      imageUrl: 'https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 4
    },
    {
      id: 'art-acog-symptoms',
      title: 'Managing period cramps and pelvic comfort',
      summary: 'Evidence-based guidance from OB-GYNs on relieving dysmenorrhea and knowing when to consult a clinician.',
      source: 'ACOG',
      category: 'Symptoms',
      url: 'https://www.acog.org/womens-health/faqs/dysmenorrhea-painful-periods',
      imageUrl: 'https://images.unsplash.com/photo-1544367567-0f2fcb009e0b?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 5
    },
    {
      id: 'art-nih-lifestyle',
      title: 'Sleep, stress, and cycle steadiness',
      summary: 'How consistent sleep schedules, gentle movement, and stress reduction support steadier cycles and mood.',
      source: 'NIH',
      category: 'Lifestyle',
      url: 'https://www.nichd.nih.gov/health/topics/menstruation',
      imageUrl: 'https://images.unsplash.com/photo-1515377905703-c4788e51af15?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 4
    },
    {
      id: 'art-cdc-hygiene',
      title: 'Safe period care and daily hygiene',
      summary: 'Practical hygiene habits for pads, tampons, and menstrual cups, plus signs that warrant a medical check.',
      source: 'CDC',
      category: 'Hygiene',
      url: 'https://www.cdc.gov/hygiene/personal-hygiene/menstrual.html',
      imageUrl: 'https://images.unsplash.com/photo-1556228720-195a672e8a03?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 3
    },
    {
      id: 'art-acog-reproductive',
      title: 'Understanding irregular cycles and when to check in',
      summary: 'Overview of common reasons cycles shift, what routine checkups cover, and questions to bring to your clinician.',
      source: 'ACOG',
      category: 'General Reproductive Health',
      url: 'https://www.acog.org/womens-health/faqs/abnormal-uterine-bleeding',
      imageUrl: 'https://images.unsplash.com/photo-1576091160550-2173dba999ef?auto=format&fit=crop&w=900&q=80',
      readTimeMinutes: 6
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
