package hu.jozsi.phone.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fictitious numbers only (20 555 0142 style test data), no real people. */
class PhoneNumberExtractTest {

    private val nat = "205550142"

    @Test fun extractsCommonHungarianFormats() {
        for (t in listOf(
            "Hívd: +36 20 555 0142",
            "tel. 06-20/555-0142 délután",
            "0036205550142",
            "20 555 0142",
            "205550142",
            "(+36) 20 555-0142",
            "06 20 555 01 42",
            "36205550142",
            "06.20.555.0142",
        )) {
            assertEquals("for '$t'", listOf(nat), PhoneNumbers.extractAll(t))
        }
    }

    @Test fun budapestEightDigits() {
        assertEquals(listOf("12345678"), PhoneNumbers.extractAll("Iroda: 06 1 234 5678"))
        assertEquals(listOf("12345678"), PhoneNumbers.extractAll("+36 1 234 5678"))
    }

    @Test fun foreignWithPlus() {
        assertEquals(listOf("00442079460000"), PhoneNumbers.extractAll("UK: +44 20 7946 0000"))
    }

    @Test fun negatives() {
        assertTrue(PhoneNumbers.extractAll("Határidő 2026.12.13").isEmpty())
        assertTrue(PhoneNumbers.extractAll("2026. 12. 13. 14:30").isEmpty())
        assertTrue(PhoneNumbers.extractAll("Ár: 45 000 Ft").isEmpty())
        assertTrue(PhoneNumbers.extractAll("Ár: 12 500 000 Ft").isEmpty())
        assertTrue(PhoneNumbers.extractAll("2230 Gyömrő, Fő utca 12.").isEmpty())
        assertTrue(PhoneNumbers.extractAll("Rendelés #483920").isEmpty())
        assertTrue(PhoneNumbers.extractAll("").isEmpty())
        assertTrue(PhoneNumbers.extractAll(null).isEmpty())
    }

    @Test fun dateNextToNumberDoesNotMerge() {
        assertEquals(listOf(nat), PhoneNumbers.extractAll("2026.12.13 06-20/555-0142"))
        assertEquals(listOf(nat), PhoneNumbers.extractAll("2230 Gyömrő, 06 20 555 0142"))
    }

    @Test fun twoNumbersInOneRun() {
        assertEquals(listOf(nat, "301234567"), PhoneNumbers.extractAll("06 20 555 0142 06 30 123 4567"))
        assertEquals(listOf(nat, "301234567"), PhoneNumbers.extractAll("06205550142, 06301234567"))
    }

    @Test fun mentionedInComparesNormalized() {
        assertTrue(PhoneNumbers.mentionedIn("Kazánjavítás, tel: 06-20/555-0142", "+36205550142"))
        assertFalse(PhoneNumbers.mentionedIn("Kazánjavítás, tel: 06-20/555-0143", "+36205550142"))
        assertFalse(PhoneNumbers.mentionedIn("anything 205550142", "112"))
    }

    // --- calendar matching by number -----------------------------------------------------------

    private val d = CallerContextMatcher.DAY
    private val now = 1_000L * d

    @Test fun unknownCallerMatchedByNumberInLocation() {
        val events = listOf(
            EventInfo(1, "Kazánjavítás", null, now - 15 * d, location = "Gyömrő, 06 20 555 0142"),
            EventInfo(2, "Egyéb", "06 30 123 4567", now - 2 * d),
            EventInfo(3, "Visszahívni +36 20 555 0142", null, now + 5 * d),
            EventInfo(4, "Régi 06205550142", null, now - 120 * d),      // outside 90 days
        )
        val (last, next) = CallerContextMatcher.lastAndNext(events, emptyList(), null, now, "+36205550142")
        assertEquals(1L, last?.event?.eventId)
        assertEquals(EventMatchReason.NUMBER, last?.reason)
        assertEquals("Gyömrő, 06 20 555 0142", last?.event?.location)
        assertEquals(3L, next?.event?.eventId)
    }

    @Test fun knownContactMergesAndNumberIsStrongest() {
        val events = listOf(
            // matches by name AND by number: kept once, reason NUMBER
            EventInfo(1, "Csóti kazán", "tel 06 20 555 0142", now - 3 * d),
            EventInfo(2, "Csóti felmérés", null, now - 10 * d),
            // same start time: number match wins over name match
            EventInfo(3, "Csóti átadás", null, now + 4 * d),
            EventInfo(4, "Átadás", "+36205550142", now + 4 * d),
        )
        val (last, next) = CallerContextMatcher.lastAndNext(events, emptyList(), "Csóti", now, "06205550142")
        assertEquals(1L, last?.event?.eventId)
        assertEquals(EventMatchReason.NUMBER, last?.reason)
        assertEquals(4L, next?.event?.eventId)
        assertEquals(EventMatchReason.NUMBER, next?.reason)
    }

    @Test fun noNumberNoMatch() {
        val e = EventInfo(1, "Kazán 2026.12.13", "45 000 Ft", now - d, location = "2230")
        assertNull(CallerContextMatcher.reason(e, emptyList(), null, "+36205550142"))
    }

    // Field report: a caller "Xné Y" was shown the event of another "X" with a different number.
    @Test fun sharedGivenNameDoesNotMatch() {
        val caller = "+36305550177"
        val other = EventInfo(1, "Bodó Teréz kazánjavítás 06205550199", null, now - d)
        assertNull(CallerContextMatcher.reason(other, emptyList(), "Tóthné Teréz", caller))
        val onlyGiven = EventInfo(2, "Teréz kazán", null, now - d)
        assertNull(CallerContextMatcher.reason(onlyGiven, emptyList(), "Tóthné Teréz", caller))
    }

    @Test fun fullNameMatchesAndMarriedNameFoldsToFamily() {
        val caller = "+36305550177"
        val full = EventInfo(1, "Tóthné Teréz kazán", null, now - d)
        assertEquals(EventMatchReason.NAME, CallerContextMatcher.reason(full, emptyList(), "Tóthné Teréz", caller))
        val plain = EventInfo(2, "Tóth Teréz átadás", null, now - d)
        assertEquals(EventMatchReason.NAME, CallerContextMatcher.reason(plain, emptyList(), "Tóthné Teréz", caller))
    }

    @Test fun nameMatchRejectedWhenEventListsAnotherNumber() {
        val e = EventInfo(1, "Tóthné Teréz kazán", "tel 06 20 555 0199", now - d)
        assertNull(CallerContextMatcher.reason(e, emptyList(), "Tóthné Teréz", "+36305550177"))
        // the caller's own number still wins
        val own = EventInfo(2, "Tóthné Teréz kazán", "tel 06 30 555 0177", now - d)
        assertEquals(EventMatchReason.NUMBER, CallerContextMatcher.reason(own, emptyList(), "Tóthné Teréz", "+36305550177"))
    }
}
