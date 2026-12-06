package com.lunara.tracker.domain

import com.lunara.tracker.model.WellnessArticle
import com.lunara.tracker.model.WellnessFeed
import com.lunara.tracker.model.WellnessTip

object WellnessEngine {

    val defaultFeed: WellnessFeed = WellnessFeed(
        tips = listOf(
            WellnessTip(
                id = "tip-period-warmth",
                phase = "period",
                title = "Gentle warmth for cramps",
                body = "A warm compress on your lower abdomen for 15-20 minutes helps relax uterine muscles and ease discomfort.",
                tag = "Comfort"
            ),
            WellnessTip(
                id = "tip-period-iron",
                phase = "period",
                title = "Replenish iron and fluids",
                body = "Pair iron-rich foods like spinach, lentils, or dates with vitamin C and warm herbal tea to stay steady.",
                tag = "Nutrition"
            ),
            WellnessTip(
                id = "tip-follicular-energy",
                phase = "follicular",
                title = "Build gentle momentum",
                body = "As energy rises after your period, try light strength work, brisk walks, and fresh protein-rich meals.",
                tag = "Movement"
            ),
            WellnessTip(
                id = "tip-ovulation-hydrate",
                phase = "ovulation",
                title = "Stay cool and hydrated",
                body = "Mid-cycle energy often peaks. Keep water nearby, eat fiber-rich greens, and note how your body feels.",
                tag = "Balance"
            ),
            WellnessTip(
                id = "tip-luteal-rest",
                phase = "luteal",
                title = "Protect evening rest",
                body = "Magnesium-rich snacks like dark chocolate, pumpkin seeds, or oats and an earlier bedtime help ease pre-period tension.",
                tag = "Rest"
            ),
            WellnessTip(
                id = "tip-general-breath",
                phase = "general",
                title = "Two-minute calm reset",
                body = "Inhale slowly for 4 seconds, hold for 4, and exhale for 6 to settle your nervous system anytime.",
                tag = "Mindfulness"
            )
        ),
        articles = listOf(
            WellnessArticle(
                id = "art-who-menstrual",
                title = "Menstrual health and cycle literacy",
                summary = "World Health Organization overview on menstrual health, hygiene, and understanding normal cycle variation.",
                source = "WHO",
                category = "Cycle Health",
                url = "https://www.who.int/news-room/fact-sheets"
            ),
            WellnessArticle(
                id = "art-acog-period",
                title = "Managing period cramps and pelvic comfort",
                summary = "Evidence-based guidance from OB-GYNs on relieving painful periods and knowing when to consult a clinician.",
                source = "ACOG",
                category = "Symptom Care",
                url = "https://www.acog.org/womens-health/faqs/dysmenorrhea-painful-periods"
            ),
            WellnessArticle(
                id = "art-womenshealth-cycle",
                title = "Your menstrual cycle phases explained",
                summary = "Clear breakdown of menstrual, follicular, ovulation, and luteal phases and how hormones shift across the month.",
                source = "Office on Women's Health",
                category = "Education",
                url = "https://womenshealth.gov/menstrual-cycle/your-menstrual-cycle"
            ),
            WellnessArticle(
                id = "art-nih-sleep",
                title = "Sleep, stress, and hormonal balance",
                summary = "How consistent sleep schedules and stress reduction support steadier cycles and mood.",
                source = "NIH",
                category = "Wellness",
                url = "https://www.nichd.nih.gov/health/topics/menstruation"
            )
        ),
        suggestions = listOf(
            "Keep a warm water bottle and favorite herbal tea ready two days before your period starts.",
            "Log cycle start dates consistently so your 2-day reminder and phase calendar stay accurate.",
            "Gentle stretching or a 15-minute walk can ease bloating and low back stiffness.",
            "If pain interferes with daily life or cycles shift sharply, reach out to a healthcare professional."
        )
    )

    fun phaseKey(phase: CyclePhase): String = when (phase) {
        CyclePhase.CONFIRMED_PERIOD, CyclePhase.PREDICTED_PERIOD -> "period"
        CyclePhase.FOLLICULAR -> "follicular"
        CyclePhase.HIGH_PREGNANCY_CHANCE -> "ovulation"
        CyclePhase.LUTEAL -> "luteal"
        CyclePhase.NONE -> "general"
    }

    fun prioritizedTips(feed: WellnessFeed, currentPhase: CyclePhase): List<WellnessTip> {
        val key = phaseKey(currentPhase)
        val matching = feed.tips.filter { it.phase == key }
        val others = feed.tips.filter { it.phase != key }
        return matching + others
    }
}
