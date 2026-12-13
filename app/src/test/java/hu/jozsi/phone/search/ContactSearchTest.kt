package hu.jozsi.phone.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSearchTest {

    private val csoti = SearchContact(
        id = 1, displayName = "Csóti Gábor", givenName = "Gábor", familyName = "Csóti",
        organization = "Példa Építő Kft.", note = "kazáncsere ügyfél",
        numbers = listOf("+36 30 123 4567"), emails = listOf("csoti@example.com"),
    )
    private val anna = SearchContact(
        id = 2, displayName = "Hosszú Anna", givenName = "Anna", familyName = "Hosszú",
        numbers = listOf("06 20 555 1122"),
    )
    private val otto = SearchContact(
        id = 3, displayName = "Ottó Kiss", givenName = "Ottó", familyName = "Kiss",
        numbers = listOf("+36 1 234 5678"), starred = true,
    )
    private val oszi = SearchContact(
        id = 4, displayName = "Őszi Ödön", givenName = "Ödön", familyName = "Őszi",
        organization = "Ősz Bt.", numbers = listOf("0036709998877"), callCount = 12,
    )
    private val cecil = SearchContact(id = 5, displayName = "Cecília Szabó", givenName = "Cecília", familyName = "Szabó")
    private val abel = SearchContact(id = 6, displayName = "Ábel Tóth", givenName = "Ábel", familyName = "Tóth")
    private val csaba = SearchContact(id = 7, displayName = "Csaba Dávid", givenName = "Csaba", familyName = "Dávid", callCount = 3)

    private val search = ContactSearch(listOf(csoti, anna, otto, oszi, cecil, abel, csaba))

    private fun ids(hits: List<SearchHit>) = hits.map { it.contact.id }

    // --- folding -------------------------------------------------------------------------------

    @Test fun foldStripsHungarianAccents() {
        assertEquals("aeiooouuu", TextFold.fold("áéíóöőúüű"))
        assertEquals("aeiooouuu", TextFold.fold("ÁÉÍÓÖŐÚÜŰ"))
        assertEquals(listOf("csoti", "gabor"), TextFold.words("Csóti, Gábor"))
    }

    @Test fun t9EncodesFoldedLetters() {
        assertEquals("2", T9.encode("á"))
        assertEquals("3", T9.encode("é"))
        assertEquals("4", T9.encode("í"))
        assertEquals("666", T9.encode("óöő"))
        assertEquals("888", T9.encode("úüű"))
        assertEquals("27684", T9.encode("Csóti"))
        assertEquals("2662", T9.encode("Anna"))
        assertEquals("6886", T9.encode("Ottó"))
        assertEquals("467798", T9.encode("Hosszú"))
    }

    // --- text search ---------------------------------------------------------------------------

    @Test fun textBothNameOrders() {
        assertEquals(listOf(1L), ids(search.searchText("Csóti Gábor")))
        assertEquals(listOf(1L), ids(search.searchText("Gábor Csóti")))
    }

    @Test fun textAccentInsensitiveAndPrefix() {
        assertEquals(listOf(1L), ids(search.searchText("csoti")))
        assertEquals(listOf(1L), ids(search.searchText("gabo cso")))
        assertEquals(listOf(4L), ids(search.searchText("oszi odon")))
        assertEquals(listOf(4L), ids(search.searchText("ŐSZ")).take(1))
        assertEquals(listOf(2L), ids(search.searchText("hossz")))
    }

    @Test fun textMatchesOrganizationAndNote() {
        val byOrg = search.searchText("epito")
        assertEquals(listOf(1L), ids(byOrg))
        assertEquals(MatchKind.ORG_OR_NOTE, byOrg[0].kind)
        assertEquals(listOf(1L), ids(search.searchText("kazan")))
        assertEquals(listOf(1L), ids(search.searchText("gábor példa")))
    }

    @Test fun textNameMatchRanksBeforeOrgMatch() {
        // "ősz" is a name word start for Őszi Ödön; nobody else has it in org only, so add one
        val other = SearchContact(id = 9, displayName = "Béla Nagy", organization = "Őszi Kft.", starred = true)
        val s = ContactSearch(listOf(other, oszi))
        assertEquals(listOf(4L, 9L), ids(s.searchText("oszi")))
    }

    @Test fun textNumberSearchWithPrefixEquivalence() {
        assertEquals(listOf(1L), ids(search.searchText("06301234567")))
        assertEquals(listOf(1L), ids(search.searchText("+36 30 123")))
        assertEquals(listOf(1L), ids(search.searchText("301234")))
        assertEquals(listOf(2L), ids(search.searchText("+36205551122")))
        assertEquals(listOf(4L), ids(search.searchText("06 70 999")))
    }

    @Test fun emptyQueryReturnsAllHungarianOrder() {
        val names = search.searchText("").map { it.contact.displayName }
        assertEquals(7, names.size)
        assertEquals("Ábel Tóth", names.first())
        // Hungarian order: C before Cs
        assertTrue(names.indexOf("Cecília Szabó") < names.indexOf("Csaba Dávid"))
        assertTrue(names.indexOf("Csóti Gábor") < names.indexOf("Hosszú Anna"))
    }

    // --- T9 ------------------------------------------------------------------------------------

    @Test fun t9MatchesAnyWordStartBothOrders() {
        assertEquals(listOf(1L), ids(search.searchT9("2768")))   // csot(i)
        assertEquals(listOf(1L), ids(search.searchT9("42267")))  // gabor
        // joined across words, both orders
        assertTrue(1L in ids(search.searchT9("2768442")))         // csoti + ga
        assertTrue(1L in ids(search.searchT9("422672")))         // gabor + c
    }

    @Test fun t9DoubleLetterNames() {
        assertTrue(2L in ids(search.searchT9("2662")))     // anna
        assertTrue(2L in ids(search.searchT9("467798")))  // hosszu
        assertTrue(3L in ids(search.searchT9("6886")))     // otto
        assertTrue(3L in ids(search.searchT9("5477")))     // kiss
    }

    @Test fun t9AccentedLetters() {
        assertTrue(4L in ids(search.searchT9("6794")))  // oszi (Ő -> 6)
        assertTrue(4L in ids(search.searchT9("6366")))  // odon (Ö, ö -> 6)
        assertTrue(6L in ids(search.searchT9("2235")))  // abel (Á -> 2)
    }

    @Test fun t9Initials() {
        val hits = search.searchT9("24") // C(sóti) G(ábor)
        val hit = hits.first { it.contact.id == 1L }
        assertEquals(MatchKind.INITIALS, hit.kind)
        assertTrue(1L in ids(search.searchT9("42"))) // G C, other order
    }

    @Test fun t9NumberSubstring() {
        val hits = search.searchT9("301234567")
        assertEquals(1L, hits.first().contact.id)
        assertEquals(MatchKind.NUMBER, hits.first().kind)
        assertTrue(2L in ids(search.searchT9("5551122")))
        assertFalse(1L in ids(search.searchT9("99")))
    }

    @Test fun t9RankingWordStartThenStarredThenFrequentThenAlpha() {
        // "2" hits: Csóti(2..), Cecília(2..), Csaba(2..), Ábel(2..), Anna(2..) by word start
        val hits = search.searchT9("2")
        val wordStart = hits.filter { it.kind == MatchKind.NAME_WORD_START }.map { it.contact.id }
        // Csaba has callCount 3 -> first among non-starred; then alphabetical: Ábel, Cecília, Csóti, Hosszú
        assertEquals(listOf(7L, 6L, 5L, 1L, 2L), wordStart)

        // starred Ottó wins over frequent Őszi when both match "6"
        assertEquals(listOf(3L, 4L), ids(search.searchT9("6")).filter { it == 3L || it == 4L })
    }

    @Test fun t9WordStartBeatsNumberMatch() {
        val numGuy = SearchContact(id = 20, displayName = "Zoltán", numbers = listOf("+36 30 276 8200"), starred = true)
        val s = ContactSearch(listOf(numGuy, csoti))
        val hits = s.searchT9("2768")
        assertEquals(listOf(1L, 20L), ids(hits))
        assertEquals(MatchKind.NUMBER, hits[1].kind)
    }

    // --- numbers -------------------------------------------------------------------------------

    @Test fun numberNormalization() {
        assertEquals("301234567", PhoneNumbers.normalize("+36 30 123 4567"))
        assertEquals("301234567", PhoneNumbers.normalize("06-30/123-4567"))
        assertEquals("301234567", PhoneNumbers.normalize("0036301234567"))
        assertTrue(PhoneNumbers.same("+36301234567", "06 30 123 4567"))
        assertFalse(PhoneNumbers.same("+36301234567", "+36301234568"))
        assertEquals("+36 30 123 4567", PhoneNumbers.format("06301234567"))
        assertEquals("+36 1 234 5678", PhoneNumbers.format("+3612345678"))
        assertEquals("+44 20 7946 0000", PhoneNumbers.format("+44 20 7946 0000"))
    }

    // --- caller context ------------------------------------------------------------------------

    @Test fun calendarLastAndNext() {
        val now = 1_000L * CallerContextMatcher.DAY
        val d = CallerContextMatcher.DAY
        val events = listOf(
            EventInfo(1, "Felmérés Csótinál", null, now - 10 * d),           // "csotinal" is not the word "csoti"
            EventInfo(2, "Csóti kazán", null, now - 20 * d),
            EventInfo(3, "Megbeszélés", null, now - 5 * d, listOf("CSOTI@example.com")),
            EventInfo(4, "Régi Csóti", null, now - 100 * d),                  // outside 90 days
            EventInfo(5, "Csóti átadás", null, now + 70 * d),                 // outside 60 days
            EventInfo(6, "Bejárás", "Csóti úr hívott", now + 3 * d),
            EventInfo(7, "Csóti garancia", null, now + 30 * d),
            EventInfo(8, "Kovács", null, now + 1 * d),
        )
        val (last, next) = CallerContextMatcher.lastAndNext(events, listOf("csoti@example.com"), "Csóti", now)
        assertEquals(3L, last?.event?.eventId)
        assertEquals(EventMatchReason.EMAIL, last?.reason)
        assertEquals(6L, next?.event?.eventId)
        assertEquals(EventMatchReason.NAME, next?.reason)
    }

    @Test fun calendarShortFamilyNameIgnored() {
        val e = EventInfo(1, "Ma dél", null, 0)
        assertFalse(CallerContextMatcher.related(e, emptyList(), "Ma"))
        val (l, n) = CallerContextMatcher.lastAndNext(listOf(e), emptyList(), null, 1)
        assertNull(l); assertNull(n)
    }

    @Test fun smsPreviewCuts() {
        val long = "a".repeat(200)
        assertEquals(121, CallerContextMatcher.smsPreview(long).length)
        assertEquals("szia hogy vagy", CallerContextMatcher.smsPreview("szia\n hogy   vagy "))
    }
}
