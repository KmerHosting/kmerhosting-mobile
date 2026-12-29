package com.kmerhosting.shared

import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.ContentType
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ClosedReceiveChannelException

/** Ktor on OkHttp, for Android and for the local workbench. */
class KtorEngine : HttpEngine {
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) { connectTimeoutMillis = 15_000 }
        install(WebSockets)
    }

    override suspend fun send(request: HttpRequest): HttpResponse = answering {
        val response = client.request(request.url) {
            method = HttpMethod.parse(request.method)
            timeout { requestTimeoutMillis = request.timeoutMillis; socketTimeoutMillis = request.timeoutMillis }
            headers { request.headers.forEach { (name, value) -> if (name != HttpHeaders.ContentType) append(name, value) } }
            request.body?.let { setBody(TextContent(it, ContentType.parse(request.headers[HttpHeaders.ContentType] ?: "application/json"))) }
        }
        HttpResponse(response.status.value, response.headers.entries().associate { it.key to it.value.joinToString("\n") }, response.readRawBytes())
    }

    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = answering {
        val session = client.webSocketSession(url) {
            headers.forEach { (name, value) -> this.headers.append(name, value) }
            protocol?.let { this.headers.append(HttpHeaders.SecWebSocketProtocol, it) }
        }
        KtorSocket(session)
    }

    private inline fun <T> answering(block: () -> T): T = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: IOException) {
        throw NoAnswer(error)
    }

    private class KtorSocket(private val session: DefaultClientWebSocketSession) : Socket {
        override var closeCode: Int? = null

        override suspend fun receive(): Socket.Frame? {
            while (true) {
                val frame = try {
                    session.incoming.receive()
                } catch (_: ClosedReceiveChannelException) {
                    closeCode = session.closeReason.await()?.code?.toInt()
                    return null
                } catch (_: IOException) {
                    return null
                }
                when (frame) {
                    is Frame.Text -> return Socket.Frame.Text(frame.readText())
                    is Frame.Binary -> return Socket.Frame.Binary(frame.readBytes())
                    else -> Unit
                }
            }
        }

        override suspend fun send(text: String) = session.send(Frame.Text(text))
        override suspend fun close() = session.close()
    }
}
