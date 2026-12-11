package com.mini.pi.core.support

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList

data class RecordedRequest(
    val method: String,
    val path: String,
    val authorization: String?,
    val contentType: String?,
    val body: String,
)

sealed interface FakeResponse {
    data class Stream(val chunks: List<String>) : FakeResponse

    data class Error(val status: Int, val body: String) : FakeResponse
}

class RecordingHttpServer : AutoCloseable {
    private val responses = ConcurrentLinkedQueue<FakeResponse>()
    private val recorded = CopyOnWriteArrayList<RecordedRequest>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

    init {
        server.createContext("/") { exchange -> respond(exchange) }
        server.start()
    }

    val baseUrl: String
        get() = "http://127.0.0.1:${server.address.port}/v1/chat/completions"

    val requests: List<RecordedRequest>
        get() = recorded.toList()

    fun enqueue(response: FakeResponse) {
        responses.add(response)
    }

    override fun close() {
        server.stop(0)
    }

    private fun respond(exchange: HttpExchange) {
        try {
            recorded.add(readRequest(exchange))
            when (val response = responses.poll() ?: FakeResponse.Error(500, "no scripted response")) {
                is FakeResponse.Error -> writeJson(exchange, response)
                is FakeResponse.Stream -> writeStream(exchange, response)
            }
        } finally {
            exchange.close()
        }
    }

    private fun readRequest(exchange: HttpExchange): RecordedRequest {
        val body = exchange.requestBody.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        return RecordedRequest(
            method = exchange.requestMethod,
            path = exchange.requestURI.path,
            authorization = exchange.requestHeaders.getFirst("Authorization"),
            contentType = exchange.requestHeaders.getFirst("Content-Type"),
            body = body,
        )
    }

    private fun writeJson(exchange: HttpExchange, response: FakeResponse.Error) {
        val bytes = response.body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(response.status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun writeStream(exchange: HttpExchange, response: FakeResponse.Stream) {
        exchange.responseHeaders.add("Content-Type", "text/event-stream")
        exchange.sendResponseHeaders(200, 0)
        exchange.responseBody.use { out ->
            response.chunks.forEach { chunk ->
                out.write(chunk.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
        }
    }
}

fun sseEvent(payload: String): String = "data: $payload\n\n"

fun sseDone(): String = "data: [DONE]\n\n"

fun sseTextDelta(text: String): String =
    sseEvent("{\"choices\":[{\"index\":0,\"delta\":{\"content\":\"$text\"}}]}")
