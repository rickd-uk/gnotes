package dev.rickd.gnotes.online

import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class HttpReply(val status: Int, val headers: Map<String, List<String>>, val body: ByteArray) {
    fun header(name: String) = headers.entries.filter { it.key.equals(name, true) }.flatMap { it.value }
}

fun interface MobileTransport {
    fun request(method: String, path: String, body: ByteArray?, cookie: String?, csrf: String?): HttpReply
}

/** Fixed origin, platform TLS validation, no redirects or global cookie jar. */
class HttpsTransport : MobileTransport {
    override fun request(method: String, path: String, body: ByteArray?, cookie: String?, csrf: String?): HttpReply {
        require(path.startsWith("/api/") && !path.contains('#') && !path.contains('\r') && !path.contains('\n'))
        val connection = URL(GNOTES_ORIGIN + path).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.requestMethod = method
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            if (cookie != null) connection.setRequestProperty("Cookie", "gnotes_session=$cookie")
            if (csrf != null) connection.setRequestProperty("X-CSRF-Token", csrf)
            if (body != null) {
                require(body.size <= if (method == "POST" && path == "/api/mobile/v1/operations") 2 * 1024 * 1024 else 16 * 1024)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            if (status in 300..399) throw OnlineFailure("The server redirected the request. Sign-in was stopped.")
            val maximum = if (status in 200..299) 8 * 1024 * 1024 else 16 * 1024
            val input = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = input?.use {
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = it.read(buffer)
                    if (count < 0) break
                    require(output.size().toLong() + count <= maximum) { "Response exceeds protocol limit" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: byteArrayOf()
            val headers = linkedMapOf<String, List<String>>()
            for (entry in connection.headerFields.entries) {
                val name: String? = entry.key
                if (name != null) headers[name] = entry.value
            }
            return HttpReply(status, headers, bytes)
        } finally { connection.disconnect() }
    }
}
