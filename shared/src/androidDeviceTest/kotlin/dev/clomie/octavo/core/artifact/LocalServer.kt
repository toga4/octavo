package dev.clomie.octavo.core.artifact

import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 端末の中で接続を待つ。応答はせず、TCP の接続か UDP のパケットが 1 つでも届いたかを覚える */
internal class LocalServer : Closeable {
    private val address = InetAddress.getByName("127.0.0.1")
    private val tcp = ServerSocket(0, 0, address)
    private val udp = DatagramSocket(0, address)

    val tcpHost = "127.0.0.1:${tcp.localPort}"
    val udpHost = "127.0.0.1:${udp.localPort}"

    @Volatile
    var isReached = false
        private set

    init {
        await { tcp.accept().close() }
        await { udp.receive(DatagramPacket(ByteArray(1), 1)) }
    }

    /** [close] で閉じると、待っている処理が例外で終わる */
    private fun await(receive: () -> Unit) {
        val _ =
            thread(isDaemon = true) {
                try {
                    receive()
                    isReached = true
                } catch (_: IOException) {
                    // 何も届かないまま閉じた
                }
            }
    }

    override fun close() {
        tcp.close()
        udp.close()
    }
}
