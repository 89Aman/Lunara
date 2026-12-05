package com.lunara.tracker

import com.lunara.tracker.domain.CosmicEngine
import com.lunara.tracker.domain.ZodiacSign
import com.lunara.tracker.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CosmicEngineTest {

    @Test
    fun zodiacForBirthdayMapsBoundaryDatesAccurately() {
        assertEquals(ZodiacSign.CAPRICORN, CosmicEngine.zodiacForBirthday("1995-12-22"))
        assertEquals(ZodiacSign.CAPRICORN, CosmicEngine.zodiacForBirthday("1996-01-19"))
        assertEquals(ZodiacSign.AQUARIUS, CosmicEngine.zodiacForBirthday("1996-01-20"))
        assertEquals(ZodiacSign.PISCES, CosmicEngine.zodiacForBirthday("1996-02-19"))
        assertEquals(ZodiacSign.ARIES, CosmicEngine.zodiacForBirthday("1996-03-21"))
        assertEquals(ZodiacSign.LEO, CosmicEngine.zodiacForBirthday("1996-08-15"))
        assertEquals(ZodiacSign.SCORPIO, CosmicEngine.zodiacForBirthday("1996-11-05"))
        assertNull(CosmicEngine.zodiacForBirthday(""))
        assertNull(CosmicEngine.zodiacForBirthday("not-a-date"))
    }

    @Test
    fun personalTypeIsDeterministicForSameProfile() {
        val profile = UserProfile(
            name = "Aria",
            birthdayIso = "1996-08-15",
            birthLocation = "Tokyo",
            email = "aria@example.com",
            language = "English"
        )
        val first = CosmicEngine.personalTypeFor(profile)
        val second = CosmicEngine.personalTypeFor(profile.copy(name = "  aria  ", birthLocation = "TOKYO"))
        assertEquals(first, second)
        assertTrue(first.title.isNotBlank())
        assertTrue(first.summary.isNotBlank())
    }

    @Test
    fun readingForLocalizesForEnglishHindiAndSpanish() {
        val base = UserProfile(
            name = "Luna",
            birthdayIso = "1997-04-25",
            birthLocation = "Madrid",
            language = "English"
        )
        val date = LocalDate.parse("2026-12-05")
        val en = CosmicEngine.readingFor(base, date)
        val hi = CosmicEngine.readingFor(base.copy(language = "Hindi"), date)
        val es = CosmicEngine.readingFor(base.copy(language = "Spanish"), date)

        assertEquals(ZodiacSign.TAURUS, en.zodiac)
        assertEquals(ZodiacSign.TAURUS, hi.zodiac)
        assertEquals(ZodiacSign.TAURUS, es.zodiac)

        assertEquals(en.personalType.title, hi.personalType.title)
        assertEquals(en.personalType.title, es.personalType.title)

        assertNotEquals(en.dailyHoroscope, hi.dailyHoroscope)
        assertNotEquals(en.dailyHoroscope, es.dailyHoroscope)
        assertTrue(hi.zodiacLabel.contains("वृषभ"))
        assertTrue(es.zodiacLabel.contains("Tauro"))
    }
}
