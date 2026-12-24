package ai.antigem.data.runtime

import java.net.InetAddress
import java.net.ServerSocket

/**
 * Loopback port allocation manager for local gateways (claudecode proxy,
 * llama.cpp / vLLM / MLX local servers). Ports are taken from the
 * ephemeral range (bound on 127.0.0.1) and tracked so they can be released;
 * nothing is hard-coded.
 */
object LoopbackPortAllocator {

    private val allocated = sortedSetOf<Int>()

    /** Allocates a free loopback port (binds on 127.0.0.1, then releases). */
    fun allocate(): Int {
        val socket = ServerSocket(0, InetAddress.getByName("127.0.0.1").address)
        val port = socket.localPort
        socket.close()
        allocated.add(port)
        return port
    }

    /** Releases a previously allocated port. */
    fun release(port: Int) {
        allocated.remove(port)
    }
}
