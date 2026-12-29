import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.store.Cache

/** Moment of the approved screens: Tuesday December 29, 2026, 10:24 in Douala. */
const val NOW = 1_798_536_240_000L

internal object NoStore : SecretStore, Prefs, Cache {
    override fun read(name: String): String? = null
    override fun write(name: String, value: String?) = Unit
    override fun get(name: String): String? = null
    override fun set(name: String, value: String?) = Unit
    override fun clear() = Unit
}

internal object NoNetwork : HttpEngine {
    override suspend fun send(request: HttpRequest): HttpResponse = throw NoAnswer()
    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
}
