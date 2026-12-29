package com.kmerhosting.shared.format

import kotlin.test.Test
import kotlin.test.assertEquals

class TranslatorTest {
    @Test
    fun aDateThatEndsWithAPeriodKeepsOne() {
        val texts = Translator("fr", mapOf("{0} expires on {1}." to "{0} expire le {1}."))
        assertEquals("a.cm expire le 4 janv.", texts.text("{0} expires on {1}.", "a.cm", "4 janv."))
        assertEquals("a.cm expire le 2 mars.", texts.text("{0} expires on {1}.", "a.cm", "2 mars"))
        assertEquals("4 janv. {1}", Translator("en").text("{0} {1}", "4 janv."))
    }
}
