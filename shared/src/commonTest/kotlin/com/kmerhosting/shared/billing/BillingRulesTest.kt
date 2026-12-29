package com.kmerhosting.shared.billing

import com.kmerhosting.shared.account.Renewal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BillingRulesTest {
    private val day = 86_400_000L

    /** Dates are given as a number of days from now. */
    private fun plan(vararg renewals: Renewal) = RenewalPlan.of(renewals.toList(), 0) { it?.toLong()?.times(day) }
    private fun renewal(name: String, inDays: Int?, price: Double?, auto: Boolean = true, status: String = "active", plan: String? = null) =
        Renewal(name = "LXC VPS · $name", renewsAt = inDays?.toString(), renewalPriceUsd = price, autoRenew = auto, status = status, plan = plan)

    @Test fun countsOnlyWhatIsTakenFromTheCredit() {
        val plan = plan(
            renewal("api-staging", 22, 4.99), renewal("boutique-nguemo.cm", 6, 11.50), renewal("vps-douala-01", 13, 4.99),
            renewal("off", 3, 9.0, auto = false), renewal("late", 31, 9.0), renewal("past", -1, 9.0), renewal("undated", null, 9.0),
            renewal("ended", 5, 9.0, status = "cancelled"), renewal("gift", 5, 0.0), renewal("free", 5, 3.0, plan = "Free VPS"), renewal("unknown", 7, null),
        )
        assertEquals(listOf("off", "boutique-nguemo.cm", "unknown", "vps-douala-01", "api-staging"), plan.due.map { it.renewal.title })
        assertEquals(4, plan.charged.size)
        assertEquals(21_480_000, plan.totalMicros)
        assertTrue(plan.exceeds(18_400_000))
        assertFalse(plan.exceeds(21_480_000))
    }

    @Test fun recognizesTheUsualMovements() {
        assertEquals(Movement.Renewal("agence-nguemo.com"), Movement.of("Automatic renewal for agence-nguemo.com"))
        assertEquals(Movement.Renewal("vps-1"), Movement.of("Automatic KVM VPS renewal for KVM VPS · vps-1"))
        assertEquals(Movement.Refund("test-node"), Movement.of("Refund (72-hour guarantee): test-node"))
        assertEquals(Movement.CreditAdded, Movement.of("Card account credit top-up KH-1", "manual_credit"))
        assertEquals(Movement.CreditAdded, Movement.of("", "manual_credit"))
        assertEquals(Movement.Other("Tiny 4G 1-month renewal"), Movement.of("Tiny 4G 1-month renewal", "service_debit"))
        assertEquals(Movement.Other("Purchase"), Movement.of("", "service_debit"))
    }

    @Test fun filtersDocumentsOnThePhone() {
        val documents = listOf(
            BillingDocument("1", "invoice", "INV-20261211-7F21A9C4B0", "lxc", "paid", 4_990_000, "Tiny 4G", "2026-12-11T06:00:00Z"),
            BillingDocument("2", "receipt", "RCT-20251209-1", "dash", "paid", 20_000_000, "Credit", "2025-12-09T06:00:00Z"),
            BillingDocument("3", "credit_note", "CRN-20261128-2", "hosting", "issued", 1_990_000, "Refund", "2026-11-28T06:00:00Z"),
        )
        fun ids(filter: DocumentFilter) = documents.matching(filter).joinToString("") { it.id }
        assertEquals(listOf("2026", "2025"), years(documents))
        assertEquals("123", ids(DocumentFilter()))
        assertEquals("13", ids(DocumentFilter(year = "2026")))
        assertEquals("1", ids(DocumentFilter("7f21a9")))
        assertEquals("3", ids(DocumentFilter("shared refund", BillingDocument.Kind.CreditNote)))
        assertEquals("", ids(DocumentFilter("hosting 2024")))
        assertEquals("2", ids(DocumentFilter(product = "Account credit")))
    }
}
