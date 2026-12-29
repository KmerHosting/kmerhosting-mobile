package com.kmerhosting.app.ui.common

import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.shared.net.ApiError

/** [ApiError.code] of an action that was not even sent, because the phone has no network. */
const val OFFLINE = "offline"

/**
 * One sentence for any failure of a call, in the language of the app. An area first maps the codes of its own
 * calls, then ends with this. The server's English sentence is shown only for a code nobody maps.
 */
fun errorText(error: ApiError): String = when (error.code) {
    OFFLINE -> t("This action needs a connection. Nothing was sent.")
    ApiError.NO_ANSWER -> t("The service did not answer. Your servers are not affected.")
    "member_permission_required", "member_route_not_allowed" -> t("Your account is not allowed to open this page.")
    "member_access_ended" -> t("Its owner removed your access. You are back on your own account.")
    "account_unavailable" -> t("Your account is suspended. Contact support to know why and how to reactivate it.")
    "service_not_found" -> t("Service not found")
    "internal_error", "unreadable_answer", "member_access_unavailable" -> t("Something went wrong")
    else -> when {
        error.sessionEnded -> t("Your session has ended")
        error.tooMany -> tooManyText(error)
        // Some refusals repeat their code instead of a sentence: nothing a customer should read.
        error.text.isBlank() || error.text == error.code || ' ' !in error.text.trim() -> t("Something went wrong")
        else -> error.text
    }
}

/** With the time to wait when the server gives it. */
fun tooManyText(error: ApiError): String {
    val minutes = error.waitMinutes ?: return t("Too many attempts")
    return tn(minutes, "For your security, wait 1 minute before you try again.", "For your security, wait {0} minutes before you try again.")
}
