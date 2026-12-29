package com.kmerhosting.shared.account

import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.read
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/** What the profile page needs beyond [AccountApi]. */
class ProfileApi(private val backend: Backend) {

    /** Profile of the signed-in person, even while somebody else's account is open. */
    suspend fun own(): Profile {
        val answer = backend.call("dashboard-service-inventory-v2", "?path=%2Faccount%2Fsummary", repeat = Repeat.Read, personal = true)
        return json.read(Profile.serializer(), answer.obj("profile") ?: JsonObject(emptyMap()))
    }

    /** Address of the new picture. */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun setPhoto(type: String, bytes: ByteArray): String? = photo("dataUrl" to "data:$type;base64,${Base64.encode(bytes)}")

    suspend fun removePhoto(): String? = photo("remove" to true)

    private suspend fun photo(field: Pair<String, Any>) =
        backend.call("dashboard-auth-v2", "/account/profile/photo", body(field), Repeat.Write, personal = true, timeoutMillis = 60_000).str("profilePhotoUrl")
}

/** Fields of the profile as they are typed. */
data class ProfileForm(val name: String = "", val company: String = "", val code: String = "", val phone: String = "") {

    /** Only what differs from [saved], with the server's names. Empty: nothing to save. */
    fun changes(saved: Profile): Map<String, String> = buildMap {
        if (name.trim() != saved.fullName) put("full_name", name.trim())
        if (company.trim() != saved.companyName) put("company_name", company.trim())
        if (Countries.callingCode(code) != Countries.callingCode(saved.countryCode)) put("country_code", Countries.callingCode(code))
        if (digits(phone) != digits(saved.phone)) put("phone", digits(phone))
    }

    /** The calling code belongs to another country. Said, but accepted: a customer may have a foreign number. */
    fun foreignCode(country: String): Boolean = !Countries.match(Countries.callingCode(code), country)

    val unknownCode: Boolean get() = Countries.callingCode(code).let { it.isNotEmpty() && !Countries.knows(it) }

    companion object {
        fun of(profile: Profile) = ProfileForm(profile.fullName, profile.companyName, shownCode(profile.countryCode), profile.phone)

        /** "237" is shown "+237". */
        fun shownCode(typed: String): String = digits(typed).take(4).let { if (it.isEmpty()) "" else "+$it" }

        private fun digits(text: String) = text.filter { it in '0'..'9' }
    }
}

/**
 * The language chosen in the app follows the customer to the dashboard and to the emails. The choice waits on
 * the phone until the server has it, so it is not lost without a network; only the last one is sent.
 */
class LanguageSync(private val prefs: Prefs, private val api: AccountApi) {

    suspend fun choose(code: String): Profile? {
        prefs.set(KEY, code)
        return send()
    }

    /** Sends the choice that is waiting. Null when there is none, or when it could not be sent. */
    suspend fun send(): Profile? = lock.withLock {
        var profile: Profile? = null
        while (true) {
            val code = prefs.get(KEY) ?: break
            try {
                profile = api.updateProfile(mapOf("preferred_language" to code, "preferred_language_source" to "user"))
            } catch (error: ApiError) {
                // Refused for good: asking again would not change the answer.
                if (error.status == 400) forget()
                return@withLock null
            }
            if (prefs.get(KEY) == code) forget()
        }
        profile
    }

    fun forget() = prefs.set(KEY, null)

    private companion object {
        const val KEY = "language.unsent"
        val lock = Mutex()
    }
}
