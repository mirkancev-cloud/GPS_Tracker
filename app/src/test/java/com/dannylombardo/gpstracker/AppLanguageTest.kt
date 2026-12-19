package com.dannylombardo.gpstracker

import com.dannylombardo.gpstracker.AppLanguage.Choice
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.NumberFormat
import java.util.Locale

class AppLanguageTest {
    @Test
    fun savedTagsMapToTheThreeChoices() {
        assertEquals(Choice.SYSTEM, AppLanguage.choiceFor(null))
        assertEquals(Choice.SYSTEM, AppLanguage.choiceFor(""))
        assertEquals(Choice.FRENCH, AppLanguage.choiceFor("fr-CA"))
        assertEquals(Choice.FRENCH, AppLanguage.choiceFor("fr"))
        assertEquals(Choice.FRENCH, AppLanguage.choiceFor("FR-fr"))
        assertEquals(Choice.ENGLISH, AppLanguage.choiceFor("en-US"))
        // A language the app isn't written in follows the phone, which falls back to English text.
        assertEquals(Choice.SYSTEM, AppLanguage.choiceFor("tr-TR"))
    }

    @Test
    fun followingThePhoneKeepsThePhonesLocale() {
        val phone = Locale.forLanguageTag("fr-FR")
        assertEquals(phone, AppLanguage.localeFor(Choice.SYSTEM, phone))
        assertEquals(Locale.forLanguageTag("fr-CA"), AppLanguage.localeFor(Choice.FRENCH, Locale.US))
        assertEquals(Locale.forLanguageTag("en-CA"), AppLanguage.localeFor(Choice.ENGLISH, phone))
    }

    @Test
    fun canadianFrenchPutsTheCommaAndTheDollarWhereQuebecExpects() {
        val fr = AppLanguage.localeFor(Choice.FRENCH, Locale.US)
        assertEquals("12,1", String.format(fr, "%.1f", 12.14))
        // "1,50 $": a decimal comma and the sign after the amount, with a (non-breaking) space between.
        val money = NumberFormat.getCurrencyInstance(fr).apply { currency = java.util.Currency.getInstance("CAD") }.format(1.5)
        assertEquals("1,50 $", money.replace('\u00A0', ' ').replace('\u202F', ' '))
        val en = AppLanguage.localeFor(Choice.ENGLISH, Locale.US)
        assertEquals("12.1", String.format(en, "%.1f", 12.14))
    }

    @Test
    fun withoutAndroidTheEnglishWordingIsUsed() {
        AppText.detach()
        assertEquals("Today", txtOr("Today", 0))
        assertEquals("12 min", txtOr("%1\$d min", 0, 12))
        assertEquals("1 h 5 min", txtOr("%1\$d h %2\$d min", 0, 1, 5))
    }
}
