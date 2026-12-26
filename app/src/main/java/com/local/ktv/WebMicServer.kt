package com.local.ktv

import com.local.phoneaudio.Vban
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.DataInputStream
import java.security.SecureRandom

/** A dedicated HTTPS origin for Safari. Audio uses same-origin, bounded POST requests. */
internal class WebMicServer(
    private val ip: String,
    val identity: MicIdentity,
    private val assets: Map<String, String>,
    private val consume: (String, Long, ByteArray) -> Boolean,
    port: Int = 8764
) : NanoHTTPD(ip, port) {
    private val token = ByteArray(16).also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }
    private val origin get() = "https://$ip:$listeningPort"
    val url get() = "$origin/#$token"

    init {
        val protocols = identity.tls.supportedSSLParameters.protocols.filter {
            it == "TLSv1.2" || it == "TLSv1.3"
        }.toTypedArray()
        makeSecure(identity.tls.serverSocketFactory, protocols)
        setAsyncRunner(object : DefaultAsyncRunner() {
            private val clients = HashSet<ClientHandler>()
            @Synchronized override fun exec(handler: ClientHandler) {
                if (clients.size >= 12) return handler.close()
                clients.add(handler)
                super.exec(handler)
            }
            @Synchronized override fun closed(handler: ClientHandler) {
                clients.remove(handler)
                super.closed(handler)
            }
        })
    }

    override fun serve(session: IHTTPSession): Response {
        fun reply(status: Status, text: String = "", mime: String = "text/plain") =
            newFixedLengthResponse(status, "$mime; charset=utf-8", text).apply {
                addHeader("Cache-Control", "no-store")
                addHeader("X-Content-Type-Options", "nosniff")
                addHeader("Referrer-Policy", "same-origin")
                addHeader("Content-Security-Policy", "default-src 'none'; connect-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; worker-src 'self'; frame-ancestors 'none'; base-uri 'none'")
                if (status != Status.OK) closeConnection(true)
            }

        val h = session.headers
        val peer = session.remoteIpAddress
        if (Vban.privateAddress(peer) == null || h["host"] != "$ip:$listeningPort" ||
            h["transfer-encoding"] != null) return reply(Status.FORBIDDEN)
        val route = session.uri
        if (session.method == Method.GET && route in assets) {
            val mime = when (route) {
                "/" -> "text/html"
                "/mic.css" -> "text/css"
                else -> "application/javascript"
            }
            return reply(Status.OK, assets.getValue(route), mime)
        }
        if (session.method != Method.POST || h["origin"] != origin || h["x-mic-key"] != token)
            return reply(Status.FORBIDDEN)
        if (route == "/ready" && (h["content-length"] ?: "0") == "0") return reply(Status.OK, "ready")
        val size = h["content-length"]?.toIntOrNull() ?: return reply(Status.BAD_REQUEST)
        if (route != "/pcm" || size != 960 || h["content-type"] != "application/octet-stream")
            return reply(Status.BAD_REQUEST)
        val seq = h["x-frame"]?.toLongOrNull() ?: return reply(Status.BAD_REQUEST)
        if (seq !in 0..Int.MAX_VALUE.toLong()) return reply(Status.BAD_REQUEST)
        val data = ByteArray(size)
        DataInputStream(session.inputStream).readFully(data)
        return if (consume(peer, seq, data)) reply(Status.OK, "ok") else reply(Status.CONFLICT)
    }
}
