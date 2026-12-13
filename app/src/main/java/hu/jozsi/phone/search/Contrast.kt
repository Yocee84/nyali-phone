package hu.jozsi.phone.search

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG contrast helpers used to pick the glass call screen's scrim/card alphas. Pure Kotlin. */
object Contrast {
    private fun lin(c: Double): Double = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    /** Relative luminance of a grey level 0..255. */
    fun luminance(grey: Double): Double = lin(grey / 255.0)

    fun ratio(greyA: Double, greyB: Double): Double {
        val a = luminance(greyA); val b = luminance(greyB)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    /** Alpha-composite [top] grey with [alpha] over [bottom] grey. */
    fun over(top: Double, alpha: Double, bottom: Double): Double = top * alpha + bottom * (1 - alpha)

    /**
     * Worst case for white text on the glass screen: the blurred photo is pure white, a black scrim with
     * [scrimAlpha] on top of it, and a white frosted card with [cardAlpha] on top of that.
     */
    fun worstCaseWhiteText(scrimAlpha: Double, cardAlpha: Double): Double {
        val bg = over(0.0, scrimAlpha, 255.0)
        val card = over(255.0, cardAlpha, bg)
        return ratio(255.0, card)
    }
}

/** Alphas of the glass call screen; checked against WCAG 4.5:1 in unit tests. */
object GlassSpec {
    const val SCRIM_ALPHA = 0.65
    const val CARD_ALPHA = 0.10
    const val CARD_BORDER_ALPHA = 0.28
}
