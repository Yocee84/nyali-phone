package hu.jozsi.phone.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Collator
import java.util.Locale

class AlphaIndexTest {

    private val names = listOf(
        "Ábel Tóth", "Adam Kiss", "Cukor Béla", "Czakó Ede", "Csaba Dávid", "Csóti Gábor",
        "Gábor Pál", "Gyula Kis", "Nagy Éva", "Nyúl Bence", "Ottó Kiss", "Ödön Őszi", "Őszi Anna",
        "Sütő Pál", "Szabó Cecília", "Ugor Ede", "Ürge Ilona", "Zoltán Nagy", "Zsolt Kovács",
        "06 Taxi", "+Szerviz", "Éva Tóth",
    )

    private fun sortedHu(): List<String> {
        val c = Collator.getInstance(Locale.forLanguageTag("hu")).apply { strength = Collator.SECONDARY }
        return names.sortedWith(c)
    }

    @Test fun labelFoldsAccentsAndDetectsDigraphs() {
        assertEquals("A", AlphaIndex.label("Ábel"))
        assertEquals("O", AlphaIndex.label("Ödön"))
        assertEquals("O", AlphaIndex.label("Őszi"))
        assertEquals("U", AlphaIndex.label("Ürge"))
        assertEquals("U", AlphaIndex.label("Űr"))
        assertEquals("E", AlphaIndex.label("éva"))
        assertEquals("CS", AlphaIndex.label("Csóti"))
        assertEquals("ZS", AlphaIndex.label("zsolt"))
        assertEquals("C", AlphaIndex.label("Csóti", emptyList()))
        assertEquals("#", AlphaIndex.label("06 Taxi"))
        assertEquals("#", AlphaIndex.label("+Szerviz"))
        assertEquals("#", AlphaIndex.label(""))
    }

    @Test fun hungarianCollatorGivesDigraphSections() {
        val sorted = sortedHu()
        val sections = AlphaIndex.build(sorted)
        val rail = AlphaIndex.railLabels(sections)
        // every label appears exactly once: list and rail agree
        assertEquals(rail.size, sections.size)
        assertEquals("#", rail.first())
        // the JVM hu collator sorts Cz before Cs, Gz before Gy...: digraphs are own letters
        assertTrue(rail.containsAll(listOf("A", "C", "CS", "G", "GY", "N", "NY", "O", "S", "SZ", "U", "Z", "ZS")))
        assertTrue(rail.indexOf("C") < rail.indexOf("CS"))
        assertTrue(rail.indexOf("CS") < rail.indexOf("E"))
        // Ö/Ő names sit under O, Ü under U
        val o = sections.first { it.label == "O" }
        assertEquals(setOf("Ottó Kiss", "Ödön Őszi", "Őszi Anna"), sorted.subList(o.start, o.start + o.count).toSet())
        val u = sections.first { it.label == "U" }
        assertEquals(setOf("Ugor Ede", "Ürge Ilona"), sorted.subList(u.start, u.start + u.count).toSet())
        // sections cover the list exactly, in order
        assertEquals(sorted.size, sections.sumOf { it.count })
        sections.zipWithNext().forEach { (a, b) -> assertEquals(a.start + a.count, b.start) }
    }

    @Test fun nonHungarianOrderFoldsDigraphsIntoBase() {
        // plain (English) order: Csaba < Cukor < Czakó, so CS would split C: it must fold into C
        val sorted = listOf("Csaba", "Cukor", "Czakó", "Szabó", "Sütő")
            .sortedWith(Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.SECONDARY })
        val rail = AlphaIndex.railLabels(AlphaIndex.build(sorted))
        assertEquals(listOf("C", "S", "SZ"), rail)   // Sütő < Szabó keeps SZ contiguous even in English order
    }

    @Test fun emptyInput() {
        assertTrue(AlphaIndex.build(emptyList()).isEmpty())
    }
}
