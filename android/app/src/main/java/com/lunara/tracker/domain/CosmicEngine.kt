package com.lunara.tracker.domain

import com.lunara.tracker.model.UserProfile
import java.time.LocalDate
import kotlin.math.abs

enum class ZodiacSign(
    val displayName: String,
    val symbol: String,
    val element: String
) {
    CAPRICORN("Capricorn", "♑", "Earth"),
    AQUARIUS("Aquarius", "♒", "Air"),
    PISCES("Pisces", "♓", "Water"),
    ARIES("Aries", "♈", "Fire"),
    TAURUS("Taurus", "♉", "Earth"),
    GEMINI("Gemini", "♊", "Air"),
    CANCER("Cancer", "♋", "Water"),
    LEO("Leo", "♌", "Fire"),
    VIRGO("Virgo", "♍", "Earth"),
    LIBRA("Libra", "♎", "Air"),
    SCORPIO("Scorpio", "♏", "Water"),
    SAGITTARIUS("Sagittarius", "♐", "Fire")
}

data class PersonalType(
    val title: String,
    val summary: String
)

data class CosmicReading(
    val zodiac: ZodiacSign?,
    val zodiacLabel: String,
    val personalType: PersonalType,
    val dailyHoroscope: String,
    val energyFocus: String,
    val luckyColor: String
)

object CosmicEngine {

    private enum class Language {
        ENGLISH,
        HINDI,
        SPANISH;

        companion object {
            fun from(raw: String): Language = when (raw.trim().lowercase()) {
                "hindi", "hi", "हिन्दी", "हिंदी" -> HINDI
                "spanish", "es", "español", "espanol" -> SPANISH
                else -> ENGLISH
            }
        }
    }

    private data class ArchetypeSpec(
        val title: String,
        val englishSummary: String,
        val hindiSummary: String,
        val spanishSummary: String
    )

    private val archetypes = listOf(
        ArchetypeSpec(
            title = "Silver Earth Architect",
            englishSummary = "Grounded and methodical. You turn quiet routines into steady momentum.",
            hindiSummary = "स्थिर और व्यवस्थित। आप शांत दिनचर्या को मजबूत प्रगति में बदलती हैं।",
            spanishSummary = "Serena y metódica. Conviertes las rutinas tranquilas en un impulso firme."
        ),
        ArchetypeSpec(
            title = "Golden Lunar Weaver",
            englishSummary = "Intuitive and warm. You sense subtle emotional shifts and bring harmony.",
            hindiSummary = "संवेदनशील और सौम्य। आप सूक्ष्म भावनाओं को समझकर संतुलन बनाती हैं।",
            spanishSummary = "Intuitiva y cálida. Percibes cambios sutiles y creas armonía a tu alrededor."
        ),
        ArchetypeSpec(
            title = "Obsidian Tide Seer",
            englishSummary = "Deep and perceptive. You trust your inner rhythm and see beyond the surface.",
            hindiSummary = "गहन और दूरदर्शी। आप अपनी आंतरिक लय पर भरोसा करती हैं और गहराई से देखती हैं।",
            spanishSummary = "Profunda y perceptiva. Confías en tu ritmo interior y ves más allá de lo evidente."
        ),
        ArchetypeSpec(
            title = "Ivory Starlight Keeper",
            englishSummary = "Reflective and composed. You protect your peace and illuminate others gently.",
            hindiSummary = "चिंतनशील और शांत। आप अपनी शांति की रक्षा करती हैं और दूसरों को राह दिखाती हैं।",
            spanishSummary = "Reflexiva y serena. Proteges tu calma e iluminas con suavidad a quienes te rodean."
        ),
        ArchetypeSpec(
            title = "Amber Dawn Pathfinder",
            englishSummary = "Curious and resilient. You welcome new cycles with clarity and quiet courage.",
            hindiSummary = "जिज्ञासु और साहसी। आप हर नए चक्र का स्पष्टता और धैर्य के साथ स्वागत करती हैं।",
            spanishSummary = "Curiosa y resiliente. Recibes cada nuevo ciclo con claridad y valentía serena."
        )
    )

    private val englishHoroscopes = listOf(
        "Honor a slower pace this morning; clarity arrives when you leave space between commitments.",
        "A small conversation opens a helpful perspective. Trust your first quiet instinct.",
        "Channel your focus into one meaningful task today and let unfinished noise wait.",
        "Gentle movement and hydration will steady your energy through the afternoon.",
        "An overdue detail falls into place effortlessly once you simplify your plan.",
        "Protect an hour of unhurried rest tonight; your intuition is sharpest in stillness."
    )

    private val hindiHoroscopes = listOf(
        "आज सुबह की गति थोड़ी धीमी रखें; कार्यों के बीच थोड़ा विराम लेने से स्पष्टता मिलेगी।",
        "एक छोटी बातचीत नया दृष्टिकोण दे सकती है। अपने पहले शांत अंतर्ज्ञान पर भरोसा करें।",
        "आज किसी एक महत्वपूर्ण काम पर ध्यान दें और अनावश्यक शोर को पीछे छोड़ दें।",
        "हल्की सैर और पर्याप्त पानी दोपहर में आपकी ऊर्जा को संतुलित रखेंगे।",
        "जब आप अपनी योजना को सरल बनाएंगी, तो अटका हुआ काम सहजता से पूरा हो जाएगा।",
        "आज रात थोड़ा शांत विश्राम जरूर लें; स्थिर मन में आपकी अंतर्दृष्टि सबसे तेज होती है।"
    )

    private val spanishHoroscopes = listOf(
        "Permítete un ritmo más pausado esta mañana; la claridad llega cuando dejas espacio entre tareas.",
        "Una breve conversación te dará una perspectiva útil. Confía en tu primera intuición.",
        "Enfoca tu atención en una sola tarea valiosa hoy y deja esperar el resto.",
        "El movimiento suave y una buena hidratación equilibrarán tu energía por la tarde.",
        "Un detalle pendiente se resolverá sin esfuerzo en cuanto simplifiques tu plan.",
        "Reserva una hora de descanso tranquilo esta noche; tu intuición brilla en la calma."
    )

    private val englishFocuses = listOf("Rest & Grounding", "Creative Clarity", "Emotional Balance", "Steady Momentum")
    private val hindiFocuses = listOf("विश्राम और स्थिरता", "रचनात्मक स्पष्टता", "भावनात्मक संतुलन", "निरंतर प्रगति")
    private val spanishFocuses = listOf("Descanso y Arraigo", "Claridad Creativa", "Equilibrio Emocional", "Impulso Firme")

    private val englishColors = listOf("Moonlight Silver", "Deep Indigo", "Warm Amber", "Soft Rose")
    private val hindiColors = listOf("चाँदनी सिल्वर", "गहरा नीला", "सुनहरा अंबर", "कोमल गुलाबी")
    private val spanishColors = listOf("Plata Lunar", "Índigo Profundo", "Ámbar Cálido", "Rosa Suave")

    fun zodiacForBirthday(birthdayIso: String): ZodiacSign? {
        val date = runCatching { LocalDate.parse(birthdayIso.trim()) }.getOrNull() ?: return null
        val m = date.monthValue
        val d = date.dayOfMonth
        return when {
            (m == 12 && d >= 22) || (m == 1 && d <= 19) -> ZodiacSign.CAPRICORN
            (m == 1 && d >= 20) || (m == 2 && d <= 18) -> ZodiacSign.AQUARIUS
            (m == 2 && d >= 19) || (m == 3 && d <= 20) -> ZodiacSign.PISCES
            (m == 3 && d >= 21) || (m == 4 && d <= 19) -> ZodiacSign.ARIES
            (m == 4 && d >= 20) || (m == 5 && d <= 20) -> ZodiacSign.TAURUS
            (m == 5 && d >= 21) || (m == 6 && d <= 20) -> ZodiacSign.GEMINI
            (m == 6 && d >= 21) || (m == 7 && d <= 22) -> ZodiacSign.CANCER
            (m == 7 && d >= 23) || (m == 8 && d <= 22) -> ZodiacSign.LEO
            (m == 8 && d >= 23) || (m == 9 && d <= 22) -> ZodiacSign.VIRGO
            (m == 9 && d >= 23) || (m == 10 && d <= 22) -> ZodiacSign.LIBRA
            (m == 10 && d >= 23) || (m == 11 && d <= 21) -> ZodiacSign.SCORPIO
            else -> ZodiacSign.SAGITTARIUS
        }
    }

    fun personalTypeFor(profile: UserProfile): PersonalType {
        val lang = Language.from(profile.language)
        val seedInput = listOf(
            profile.name.trim().lowercase(),
            profile.birthdayIso.trim(),
            profile.birthLocation.trim().lowercase()
        ).joinToString("|")

        val index = if (seedInput == "||") {
            0
        } else {
            stableIndex(seedInput, archetypes.size)
        }
        val spec = archetypes[index]
        val summary = when (lang) {
            Language.ENGLISH -> spec.englishSummary
            Language.HINDI -> spec.hindiSummary
            Language.SPANISH -> spec.spanishSummary
        }
        return PersonalType(title = spec.title, summary = summary)
    }

    fun readingFor(profile: UserProfile, date: LocalDate = LocalDate.now()): CosmicReading {
        val lang = Language.from(profile.language)
        val zodiac = zodiacForBirthday(profile.birthdayIso)
        val personalType = personalTypeFor(profile)

        val daySeed = "${zodiac?.name ?: "LUNAR"}:${date.toEpochDay()}"
        val horoscopeIndex = stableIndex(daySeed, englishHoroscopes.size)
        val focusIndex = stableIndex("$daySeed:focus", englishFocuses.size)
        val colorIndex = stableIndex("$daySeed:color", englishColors.size)

        val dailyHoroscope = when (lang) {
            Language.ENGLISH -> englishHoroscopes[horoscopeIndex]
            Language.HINDI -> hindiHoroscopes[horoscopeIndex]
            Language.SPANISH -> spanishHoroscopes[horoscopeIndex]
        }
        val energyFocus = when (lang) {
            Language.ENGLISH -> englishFocuses[focusIndex]
            Language.HINDI -> hindiFocuses[focusIndex]
            Language.SPANISH -> spanishFocuses[focusIndex]
        }
        val luckyColor = when (lang) {
            Language.ENGLISH -> englishColors[colorIndex]
            Language.HINDI -> hindiColors[colorIndex]
            Language.SPANISH -> spanishColors[colorIndex]
        }
        val zodiacLabel = if (zodiac != null) {
            "${zodiac.symbol} ${localizedZodiacName(zodiac, lang)}"
        } else {
            when (lang) {
                Language.ENGLISH -> "🌙 Add birthday for Zodiac"
                Language.HINDI -> "🌙 राशि के लिए जन्मतिथि जोड़ें"
                Language.SPANISH -> "🌙 Añade tu fecha para tu signo"
            }
        }

        return CosmicReading(
            zodiac = zodiac,
            zodiacLabel = zodiacLabel,
            personalType = personalType,
            dailyHoroscope = dailyHoroscope,
            energyFocus = energyFocus,
            luckyColor = luckyColor
        )
    }

    private fun localizedZodiacName(sign: ZodiacSign, lang: Language): String = when (lang) {
        Language.ENGLISH -> sign.displayName
        Language.HINDI -> when (sign) {
            ZodiacSign.CAPRICORN -> "मकर (Capricorn)"
            ZodiacSign.AQUARIUS -> "कुंभ (Aquarius)"
            ZodiacSign.PISCES -> "मीन (Pisces)"
            ZodiacSign.ARIES -> "मेष (Aries)"
            ZodiacSign.TAURUS -> "वृषभ (Taurus)"
            ZodiacSign.GEMINI -> "मिथुन (Gemini)"
            ZodiacSign.CANCER -> "कर्क (Cancer)"
            ZodiacSign.LEO -> "सिंह (Leo)"
            ZodiacSign.VIRGO -> "कन्या (Virgo)"
            ZodiacSign.LIBRA -> "तुला (Libra)"
            ZodiacSign.SCORPIO -> "वृश्चिक (Scorpio)"
            ZodiacSign.SAGITTARIUS -> "धनु (Sagittarius)"
        }
        Language.SPANISH -> when (sign) {
            ZodiacSign.CAPRICORN -> "Capricornio"
            ZodiacSign.AQUARIUS -> "Acuario"
            ZodiacSign.PISCES -> "Piscis"
            ZodiacSign.ARIES -> "Aries"
            ZodiacSign.TAURUS -> "Tauro"
            ZodiacSign.GEMINI -> "Géminis"
            ZodiacSign.CANCER -> "Cáncer"
            ZodiacSign.LEO -> "Leo"
            ZodiacSign.VIRGO -> "Virgo"
            ZodiacSign.LIBRA -> "Libra"
            ZodiacSign.SCORPIO -> "Escorpio"
            ZodiacSign.SAGITTARIUS -> "Sagitario"
        }
    }

    private fun stableIndex(seed: String, size: Int): Int {
        var hash = 0x811c9dc5.toInt()
        for (ch in seed) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return abs(hash) % size
    }
}
