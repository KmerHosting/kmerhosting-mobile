package com.kmerhosting.shared.billing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One movement of the account credit. [amountMicros] is negative when credit was used. */
@Serializable
data class CreditEntry(
    val id: String,
    val type: String = "",
    val amountMicros: Long = 0,
    val product: String = "",
    val description: String = "",
    val createdAt: String? = null,
)

@Serializable
data class CreditPage(val entries: List<CreditEntry> = emptyList(), val total: Int = 0)

@Serializable
data class BillingDocument(
    val id: String,
    @SerialName("kind") val kindCode: String = "",
    val number: String = "",
    val product: String = "",
    val status: String = "",
    @SerialName("amount_usd_micros") val amountMicros: Long = 0,
    val description: String = "",
    @SerialName("issued_at") val issuedAt: String? = null,
    /** Service it is about, when the server says it. */
    val serviceId: String? = null,
    /** Period paid, when there is one. */
    val billingMonths: Int? = null,
) {
    enum class Kind(val code: String, val word: String) {
        Invoice("invoice", "Invoice"),
        Receipt("receipt", "Receipt"),
        CreditNote("credit_note", "Credit note"),
    }

    val kind: Kind get() = Kind.entries.firstOrNull { it.code == kindCode } ?: Kind.Receipt

    /** Name of the PDF, without a character that a file system refuses. */
    val fileName: String get() = number.replace(Regex("[^A-Za-z0-9._-]"), "-").ifEmpty { id } + ".pdf"
}

/** English name of the product of a document, key of the translations. */
fun productName(code: String): String = when (code.lowercase()) {
    "dash", "dashboard" -> "Account credit"
    "hosting" -> "Shared hosting"
    "reseller" -> "Reseller hosting"
    "domain" -> "Domains"
    "emails" -> "Email"
    "lxc" -> "LXC VPS"
    "kvm" -> "KVM VPS"
    "runverse" -> "Runverse"
    "webcpl" -> "WebCPL"
    "convertsuite" -> "ConvertSuite"
    else -> "KmerHosting"
}
