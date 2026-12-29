package com.kmerhosting.shared.support

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.read
import com.kmerhosting.shared.net.str
import kotlin.io.encoding.Base64
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Support requests of the account that is open. */
class SupportApi(private val backend: Backend, private val http: HttpEngine) {

    suspend fun list(): List<Ticket> =
        json.read(ListSerializer(Ticket.serializer()), call("list", repeat = Repeat.Read)["tickets"] ?: JsonArray(emptyList()))

    suspend fun view(id: String): TicketThread = thread(call("view", "ticketId" to id, repeat = Repeat.Read))

    /**
     * Never sent twice by itself: the customer would have two requests. [key] belongs to one draft: the server
     * answers a second try with the first result. An older server ignores it, [serviceId] and [priority] too.
     */
    suspend fun create(department: Department, subject: String, message: String, files: List<Upload>, serviceId: String?, priority: Priority, key: String): CreatedTicket {
        val answer = call(
            "tickets", "recipient" to department.email, "subject" to subject, "message" to message, "attachments" to files.map(::file),
            "serviceId" to serviceId, "priority" to priority.code, "requestKey" to key, timeoutMillis = timeout(files),
        )
        return CreatedTicket(answer.str("ticketId").orEmpty(), answer.str("reference").orEmpty())
    }

    /** Also opens a closed request again. [key]: same as for [create]. */
    suspend fun reply(id: String, message: String, files: List<Upload>, key: String): TicketThread =
        thread(call("reply", "ticketId" to id, "message" to message, "attachments" to files.map(::file), "requestKey" to key, timeoutMillis = timeout(files)))

    suspend fun close(id: String): TicketThread = thread(call("close", "ticketId" to id, repeat = Repeat.Write))

    /** [rating]: "up" or "down". Rating again replaces the first one. */
    suspend fun rate(id: String, rating: String, comment: String): TicketThread =
        thread(call("rate", "ticketId" to id, "rating" to rating, "comment" to comment.trim().take(SupportLimits.COMMENT), repeat = Repeat.Write))

    /** The link lives two minutes: asked at the touch, used at once, never kept. */
    suspend fun download(attachment: Attachment): ByteArray {
        val url = call("attachment", "attachmentId" to attachment.id, repeat = Repeat.Read).str("url") ?: throw ApiError("attachment_link_failed", status = 200)
        val answer = try {
            http.send(HttpRequest("GET", url, timeoutMillis = 120_000))
        } catch (_: NoAnswer) {
            throw ApiError(ApiError.NO_ANSWER)
        }
        if (answer.status !in 200..299) throw ApiError("attachment_link_failed", status = answer.status)
        return answer.bytes
    }

    private suspend fun call(path: String, vararg fields: Pair<String, Any?>, repeat: Repeat = Repeat.Never, timeoutMillis: Long = 30_000): JsonObject =
        backend.call("dashboard-auth-v2", "/account/support/$path", body(*fields), repeat, timeoutMillis = timeoutMillis)

    private fun thread(answer: JsonObject): TicketThread = json.read(TicketThread.serializer(), answer)

    private fun file(upload: Upload) = mapOf("name" to upload.name, "contentType" to upload.type, "base64" to Base64.Default.encode(upload.bytes))

    // Three photos on a slow mobile network take minutes.
    private fun timeout(files: List<Upload>) = if (files.isEmpty()) 30_000L else 240_000L
}
