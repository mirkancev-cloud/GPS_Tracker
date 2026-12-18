package com.dannylombardo.gpstracker.ui.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class TonesTest {
    private fun luminance(argb: Int): Double {
        fun ch(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun seedComesBackAtItsOwnTone() {
        for (seed in listOf(0xFFE10600, 0xFF0077B6, 0xFF6BBE1E, 0xFF7B3FE4, 0xFFF6C700)) {
            val lch = Tones.lch(seed.toInt())
            val back = Tones.argb(lch.h, lch.c, lch.l)
            for (shift in listOf(0, 8, 16)) {
                val a = (seed.toInt() shr shift) and 0xFF
                val b = (back shr shift) and 0xFF
                assertTrue("seed ${seed.toString(16)} channel $shift: $a vs $b", kotlin.math.abs(a - b) <= 2)
            }
        }
    }

    @Test
    fun endsAreBlackAndWhite() {
        assertEquals(0xFF000000.toInt(), Tones.argb(120.0, 50.0, 0.0))
        assertEquals(0xFFFFFFFF.toInt(), Tones.argb(120.0, 50.0, 100.0))
    }

    @Test
    fun tonesGetLighter() {
        val p = TonalPalette(250.0, 60.0)
        var last = -1.0
        for (t in 0..100 step 5) {
            val l = luminance(p.tone(t))
            assertTrue("tone $t", l >= last)
            last = l
        }
    }

    @Test
    fun textOnPrimaryIsReadableForEverySeedHue() {
        for (hue in 0 until 360 step 15) {
            val seed = Tones.argb(hue.toDouble(), 70.0, 50.0)
            val p = ThemePalettes.from(seed)
            // Material's pairings: primary 40 / on 100 in light, 80 / 20 in dark, surfaces 98 / 10 and 6 / 90.
            assertTrue("light primary hue $hue", contrast(p.primary.tone(40), p.primary.tone(100)) >= 4.5)
            assertTrue("dark primary hue $hue", contrast(p.primary.tone(80), p.primary.tone(20)) >= 4.5)
            assertTrue("light surface hue $hue", contrast(p.neutral.tone(98), p.neutral.tone(10)) >= 7.0)
            assertTrue("dark surface hue $hue", contrast(p.neutral.tone(6), p.neutral.tone(90)) >= 7.0)
        }
    }

    @Test
    fun contrastMatchesTheKnownEnds() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        assertEquals(21.0, Tones.contrast(black, white), 0.01)
        assertEquals(1.0, Tones.contrast(white, white), 0.0001)
        assertEquals(Tones.contrast(black, white), Tones.contrast(white, black), 0.0001)
    }

    @Test
    fun ensureContrastLeavesReadableColoursAlone() {
        val ink = 0xFF202124.toInt()
        assertEquals(ink, Tones.ensureContrast(ink, 0xFFFFFFFF.toInt()))
    }

    @Test
    fun ensureContrastFixesFaintTextOnLightAndDark() {
        for (hue in 0 until 360 step 30) {
            val p = TonalPalette(hue.toDouble(), 8.0)
            // The outline role on a card: too faint for text as it comes.
            val light = Tones.ensureContrast(p.tone(50), p.tone(94))
            assertTrue("light hue $hue", Tones.contrast(light, p.tone(94)) >= 4.5)
            assertTrue("light goes darker, hue $hue", Tones.lch(light).l < 50.5)
            val dark = Tones.ensureContrast(p.tone(40), p.tone(12))
            assertTrue("dark hue $hue", Tones.contrast(dark, p.tone(12)) >= 4.5)
            assertTrue("dark goes lighter, hue $hue", Tones.lch(dark).l > 40.0)
        }
    }

    /** The tone pairings the schemes in ColorThemes.kt use, for every theme the app offers. */
    @Test
    fun everyThemeIsReadableInLightAndDark() {
        for (theme in ColorTheme.entries) {
            val p = theme.palettes
            val name = theme.name
            // Light: text on the page and on the most tinted card, accent on both, text on accent.
            assertTrue("$name light text", contrast(p.neutral.tone(10), p.neutral.tone(90)) >= 7.0)
            assertTrue("$name light quiet text", contrast(p.neutralVariant.tone(30), p.neutral.tone(90)) >= 4.5)
            assertTrue("$name light accent", contrast(p.primary.tone(40), p.neutral.tone(94)) >= 4.5)
            assertTrue("$name light on accent", contrast(p.primary.tone(100), p.primary.tone(40)) >= 4.5)
            assertTrue("$name light container", contrast(p.primary.tone(10), p.primary.tone(90)) >= 7.0)
            // Dark.
            assertTrue("$name dark text", contrast(p.neutral.tone(90), p.neutral.tone(22)) >= 7.0)
            assertTrue("$name dark quiet text", contrast(p.neutralVariant.tone(80), p.neutral.tone(22)) >= 4.5)
            assertTrue("$name dark accent", contrast(p.primary.tone(80), p.neutral.tone(17)) >= 4.5)
            assertTrue("$name dark on accent", contrast(p.primary.tone(20), p.primary.tone(80)) >= 4.5)
            assertTrue("$name dark container", contrast(p.primary.tone(90), p.primary.tone(30)) >= 7.0)
        }
    }

    @Test
    fun surfacesStayNearNeutralAndDarkOnesStepUp() {
        for (theme in ColorTheme.entries) {
            val n = theme.palettes.neutral
            // A page is a quiet grey with a hint of the theme, never a wash of it.
            assertTrue("${theme.name} neutral", n.chroma <= 8.0)
            // Dark surfaces: near-black page, each container level visibly lighter.
            val levels = listOf(6, 10, 12, 17, 22).map { Tones.luminance(n.tone(it)) }
            assertTrue("${theme.name} dark levels", levels.zipWithNext().all { (a, b) -> b > a })
            assertTrue("${theme.name} dark page", levels.first() < 0.01)
        }
    }

    @Test
    fun whiteTextReadsOnTheHeadlineCardTone() {
        val white = 0xFFFFFFFF.toInt()
        for (theme in ColorTheme.entries) {
            val top = theme.palettes.vivid.tone(HERO_MAX_TONE)
            assertTrue("${theme.name} hero", Tones.contrast(white, top) >= 4.5)
        }
    }

    /** White text on every theme's headline cards: the darkest and lightest stop of each gradient. */
    @Test
    fun whiteTextReadsOnEveryThemesHeroCards() {
        val white = 0xFFFFFFFF.toInt()
        for (theme in ColorTheme.entries) {
            val hero = heroFor(theme)
            for ((name, ramp) in listOf("drive" to hero.drive, "fuel" to hero.fuel, "live" to hero.live, "carbon" to hero.carbon)) {
                for (stop in ramp) {
                    // Hero cards carry large, bold numbers, so the large-text bar (3:1) is the one that applies.
                    assertTrue("${theme.name} $name card", contrast(white, stop.toArgb()) >= 3.0)
                }
            }
        }
    }

    /** Gauge needles and route lines are graphics, which need 3:1 against the surface they sit on. */
    @Test
    fun accentLinesStandOutInLightAndDark() {
        for (theme in ColorTheme.entries) {
            val p = theme.palettes
            racingAccentFor(theme, dark = false)?.let { assertTrue("${theme.name} light accent line", contrast(it.toArgb(), p.neutral.tone(98)) >= 3.0) }
            racingAccentFor(theme, dark = true)?.let { assertTrue("${theme.name} dark accent line", contrast(it.toArgb(), p.neutral.tone(6)) >= 3.0) }
        }
    }
}
