package com.lunara.tracker.domain

import com.lunara.tracker.model.OwnerForecast
import com.lunara.tracker.model.PeriodRecord
import com.lunara.tracker.model.WellnessArticle
import com.lunara.tracker.model.WellnessFeed
import com.lunara.tracker.model.WellnessTip
import java.time.LocalDate
import java.time.temporal.ChronoUnit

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
                category = "Menstrual Health",
                url = "https://www.who.int/news-room/fact-sheets",
                imageUrl = "https://images.unsplash.com/photo-1518611012118-696072aa579a?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 4
            ),
            WellnessArticle(
                id = "art-womenshealth-cycle",
                title = "Your menstrual cycle phases explained",
                summary = "Clear breakdown of menstrual, follicular, ovulation, and luteal phases and how hormones shift across the month.",
                source = "Office on Women's Health",
                category = "Hormonal Changes",
                url = "https://womenshealth.gov/menstrual-cycle/your-menstrual-cycle",
                imageUrl = "https://images.unsplash.com/photo-1506126613408-eca07ce68773?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 5
            ),
            WellnessArticle(
                id = "art-nutrition-iron",
                title = "Iron, hydration, and cycle nutrition",
                summary = "Practical nutrition guidance for replenishing iron, supporting energy, and easing bloating through your cycle.",
                source = "NHS",
                category = "Nutrition",
                url = "https://www.nhs.uk/conditions/vitamins-and-minerals/iron/",
                imageUrl = "https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 3
            ),
            WellnessArticle(
                id = "art-acog-period",
                title = "Managing period cramps and pelvic comfort",
                summary = "Evidence-based guidance from OB-GYNs on relieving painful periods and knowing when to consult a clinician.",
                source = "ACOG",
                category = "Symptoms",
                url = "https://www.acog.org/womens-health/faqs/dysmenorrhea-painful-periods",
                imageUrl = "https://images.unsplash.com/photo-1544367567-0f2fcb009e0b?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 4
            ),
            WellnessArticle(
                id = "art-nih-sleep",
                title = "Sleep, stress, and daily rhythm",
                summary = "How consistent sleep schedules, gentle movement, and stress reduction support steadier cycles and mood.",
                source = "NIH",
                category = "Lifestyle",
                url = "https://www.nichd.nih.gov/health/topics/menstruation",
                imageUrl = "https://images.unsplash.com/photo-1511295742362-92c96b1cf484?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 3
            ),
            WellnessArticle(
                id = "art-cdc-hygiene",
                title = "Safe menstrual product care and hygiene",
                summary = "Best practices for changing pads, tampons, and cups safely, plus gentle everyday care during your period.",
                source = "CDC",
                category = "Hygiene",
                url = "https://www.cdc.gov/hygiene/about/menstrual-hygiene.html",
                imageUrl = "https://images.unsplash.com/photo-1556228720-195a672e8a03?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 3
            ),
            WellnessArticle(
                id = "art-acog-reproductive",
                title = "When to check in on cycle changes",
                summary = "What counts as a typical cycle range, common reasons a period may be late, and when to speak with a doctor.",
                source = "ACOG",
                category = "General Reproductive Health",
                url = "https://www.acog.org/womens-health/faqs/abnormal-uterine-bleeding",
                imageUrl = "https://images.unsplash.com/photo-1576091160550-2173dba999ef?auto=format&fit=crop&w=800&q=80",
                readTimeMinutes = 5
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

    /**
     * Returns the number of days past [OwnerForecast.predictedStartOn] when today is after
     * the predicted start, no open period is active, and no period has been logged on or after
     * the predicted start. Returns null otherwise.
     */
    fun delayedPeriodDays(
        today: LocalDate,
        forecast: OwnerForecast?,
        periods: List<PeriodRecord>
    ): Int? {
        val activePeriods = periods.filter { !it.deleted }
        if (activePeriods.any { it.endsOn == null }) return null
        val predictedStr = forecast?.takeIf { it.isReady }?.predictedStartOn ?: return null
        val predictedStart = runCatching { LocalDate.parse(predictedStr) }.getOrNull() ?: return null
        val startedOnOrAfterPredicted = activePeriods.any { period ->
            val start = runCatching { LocalDate.parse(period.startsOn) }.getOrNull() ?: return@any false
            !start.isBefore(predictedStart)
        }
        if (startedOnOrAfterPredicted || !today.isAfter(predictedStart)) return null
        return ChronoUnit.DAYS.between(predictedStart, today).toInt()
    }
}
