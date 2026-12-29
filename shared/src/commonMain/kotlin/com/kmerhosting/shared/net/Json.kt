package com.kmerhosting.shared.net

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Unknown fields and new values never break an older version of the app. */
val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = true
}

/** Reads an answer of the server. One that is not in the expected form is an error like the others: the screen says it, the app goes on. */
fun <T> Json.read(form: DeserializationStrategy<T>, answer: JsonElement?): T = try {
    decodeFromJsonElement(form, answer ?: JsonNull)
} catch (_: IllegalArgumentException) {
    throw ApiError("unreadable_answer", status = 200)
}

/** Builds a request body: `body("ticketId" to id, "attachments" to listOf(...))`. Null values are left out. */
fun body(vararg fields: Pair<String, Any?>): JsonObject =
    JsonObject(fields.filter { it.second != null }.associate { (key, value) -> key to element(value) })

private fun element(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to element(v) })
    is Iterable<*> -> JsonArray(value.map(::element))
    else -> error("Not a JSON value: $value")
}

// Tolerant readers, for the answers whose numbers arrive as text or as numbers.
fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toDoubleOrNull()?.toLong() }
fun JsonObject.int(name: String): Int? = long(name)?.toInt()
fun JsonObject.num(name: String): Double? = (this[name] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
fun JsonObject.bool(name: String): Boolean = (this[name] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull == "true") } ?: false
fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject
fun JsonObject.list(name: String): List<JsonObject> = (this[name] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
fun JsonObject.words(name: String): List<String> = (this[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
