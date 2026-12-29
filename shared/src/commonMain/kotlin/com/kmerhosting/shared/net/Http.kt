package com.kmerhosting.shared.net

/** One HTTP exchange. The platform gives the engine; the rest of the shared code never sees it. */
data class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val timeoutMillis: Long = 30_000,
)

class HttpResponse(val status: Int, val headers: Map<String, String>, val bytes: ByteArray) {
    val text: String get() = bytes.decodeToString()
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

/** Nobody answered: no network, connection lost, time out. */
class NoAnswer(cause: Throwable? = null) : Exception("No answer", cause)

interface HttpEngine {
    /** Throws [NoAnswer] when there is no answer. Any HTTP status is a normal return. */
    suspend fun send(request: HttpRequest): HttpResponse

    /** Opens a web socket. The flow of the returned [Socket] ends when it closes. */
    suspend fun socket(url: String, headers: Map<String, String> = emptyMap(), protocol: String? = null): Socket
}

interface Socket {
    /** Text or binary frames, in order. Null means closed; [closeCode] is then set. */
    suspend fun receive(): Frame?
    suspend fun send(text: String)
    suspend fun close()
    val closeCode: Int?

    sealed interface Frame {
        data class Text(val value: String) : Frame
        class Binary(val value: ByteArray) : Frame
    }
}
