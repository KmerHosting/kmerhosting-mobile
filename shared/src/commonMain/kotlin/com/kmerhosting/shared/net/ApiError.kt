package com.kmerhosting.shared.net

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * A refusal or a failure of the server. Screens choose their words from [code]; [text] is the server's
 * own English sentence, used when the code is unknown to the app.
 */
class ApiError(
    val code: String,
    val text: String = "",
    /** HTTP status; 0 when nobody answered. */
    val status: Int = 0,
    val details: JsonObject? = null,
) : Exception(code) {
    val offline: Boolean get() = status == 0
    val sessionEnded: Boolean get() = status == 401
    val forbidden: Boolean get() = code == "member_permission_required" || code == "member_route_not_allowed"
    val tooMany: Boolean get() = status == 429

    companion object {
        const val NO_ANSWER = "network_error"

        fun of(status: Int, body: String): ApiError {
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            // Edge Functions: {"error":{"code","message","details"}}. Supabase Auth: {"code","message"} or {"error_code","msg"}.
            val nested = root?.get("error") as? JsonObject
            val source = nested ?: root
            fun word(name: String) = (source?.get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val code = word("code") ?: word("error_code") ?: word("error") ?: "http_$status"
            val text = word("message") ?: word("msg") ?: word("error_description") ?: word("error") ?: ""
            return ApiError(code, text, status, source?.get("details") as? JsonObject)
        }
    }
}

/** True when the answer comes from a gateway and not from KmerHosting: the call may be sent again. */
internal fun unanswered(status: Int, body: String): Boolean {
    if (status !in 502..504) return false
    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return true
    val error: JsonElement? = root["error"] ?: root["code"]
    return error == null
}
