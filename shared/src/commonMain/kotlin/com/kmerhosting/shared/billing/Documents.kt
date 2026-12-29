package com.kmerhosting.shared.billing

/** Choices above the list of documents. Null means all. The server gives the whole list, so the phone filters. */
data class DocumentFilter(
    val text: String = "",
    val kind: BillingDocument.Kind? = null,
    val year: String? = null,
    /** Name shown to the customer: two products may share one. */
    val product: String? = null,
)

val BillingDocument.year: String get() = issuedAt.orEmpty().take(4)

/** Years that have a document, the newest first. */
fun years(documents: List<BillingDocument>): List<String> = documents.map { it.year }.filter { it.length == 4 }.distinct().sortedDescending()

/** Products that have a document, by the name [nameOf] gives them. */
fun products(documents: List<BillingDocument>, nameOf: (String) -> String = ::productName): List<String> = documents.map { nameOf(it.product) }.distinct().sorted()

/** Every word of the search must be in the number, the product or the description. */
fun List<BillingDocument>.matching(filter: DocumentFilter, nameOf: (String) -> String = ::productName): List<BillingDocument> {
    val words = filter.text.lowercase().split(' ').filter { it.isNotEmpty() }
    return filter { document ->
        val product = nameOf(document.product)
        (filter.kind == null || document.kind == filter.kind) &&
            (filter.year == null || document.year == filter.year) &&
            (filter.product == null || product == filter.product) &&
            "${document.number} $product ${document.description}".lowercase().let { text -> words.all { it in text } }
    }
}
