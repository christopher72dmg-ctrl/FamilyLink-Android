package ca.grandlake.familylink

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Direct local-network transport. It discovers other FamilyLink phones with
 * Android NSD and exchanges one versioned MessageEnvelope per TCP connection.
 *
 * This class deliberately has no access to message text or encryption keys.
 * Callers must encrypt before send() and decrypt only after onEnvelope.
 */
class LocalNetworkTransport(
    context: Context,
    private val onPeerFound: (Peer) -> Unit,
    private val onEnvelope: (MessageEnvelope) -> Unit,
    private val onStatus: (String) -> Unit
) {
    data class Peer(val name: String, val host: InetAddress, val port: Int)

    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val running = AtomicBoolean(false)
    private val executor: ExecutorService = Executors.newCachedThreadPool()
    private val resolvedPeers = mutableSetOf<String>()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var registrationListener: NsdManager.RegistrationListener? = null
    @Volatile private var discoveryListener: NsdManager.DiscoveryListener? = null
    @Volatile private var localServiceName: String? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        executor.execute {
            try {
                val server = ServerSocket(0)
                serverSocket = server
                onStatus("LOCAL")
                acceptLoop(server)
            } catch (_: Exception) {
                if (running.get()) onStatus("Wi-Fi listener unavailable")
            }
        }
        executor.execute {
            while (running.get() && serverSocket == null) {
                try { Thread.sleep(50) } catch (_: InterruptedException) { return@execute }
            }
            if (running.get()) serverSocket?.localPort?.let(::startDiscovery)
        }
    }

    fun send(peer: Peer, envelope: MessageEnvelope, onComplete: (Boolean) -> Unit = {}) {
        executor.execute {
            val success = runCatching {
                Socket().use { socket ->
                    socket.connect(java.net.InetSocketAddress(peer.host, peer.port), CONNECT_TIMEOUT_MS)
                    socket.soTimeout = READ_TIMEOUT_MS
                    OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8).use { writer ->
                        writer.write(envelope.toJson())
                        writer.write("\n")
                        writer.flush()
                    }
                }
            }.isSuccess
            onComplete(success)
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { discoveryListener?.let(nsd::stopServiceDiscovery) }
        runCatching { registrationListener?.let(nsd::unregisterService) }
        runCatching { serverSocket?.close() }
        discoveryListener = null
        registrationListener = null
        serverSocket = null
        synchronized(resolvedPeers) { resolvedPeers.clear() }
        onStatus("OFFLINE")
    }

    private fun acceptLoop(server: ServerSocket) {
        while (running.get()) {
            try {
                val socket = server.accept()
                executor.execute { receiveOne(socket) }
            } catch (_: Exception) {
                if (running.get()) onStatus("Wi-Fi receive error")
                return
            }
        }
    }

    private fun receiveOne(socket: Socket) {
        socket.use {
            runCatching {
                it.soTimeout = READ_TIMEOUT_MS
                val line = BufferedReader(InputStreamReader(it.getInputStream(), Charsets.UTF_8)).readLine()
                    ?: return
                require(line.length <= MAX_ENVELOPE_CHARS) { "Message is too large" }
                onEnvelope(MessageEnvelope.fromJson(line))
            }.onFailure {
                onStatus("Rejected invalid local message")
            }
        }
    }

    private fun startDiscovery(port: Int) {
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "FamilyLink-${android.os.Build.MODEL.take(20)}"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { localServiceName = info.serviceName }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                onStatus("Wi-Fi discovery unavailable")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = registration
        runCatching { nsd.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registration) }
            .onFailure { onStatus("Wi-Fi discovery unavailable") }

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onServiceFound(found: NsdServiceInfo) {
                if (found.serviceName == localServiceName) return
                runCatching {
                    nsd.resolveService(found, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host ?: return
                            val key = "${host.hostAddress}:${info.port}"
                            val isNew = synchronized(resolvedPeers) { resolvedPeers.add(key) }
                            if (isNew && running.get()) onPeerFound(Peer(info.serviceName, host, info.port))
                        }
                    })
                }
            }
            override fun onServiceLost(lost: NsdServiceInfo) {
                val key = "${lost.host?.hostAddress}:${lost.port}"
                synchronized(resolvedPeers) { resolvedPeers.remove(key) }
            }
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, errorCode: Int) {
                onStatus("Wi-Fi discovery unavailable")
                runCatching { nsd.stopServiceDiscovery(this) }
            }
            override fun onStopDiscoveryFailed(type: String, errorCode: Int) = Unit
        }
        discoveryListener = discovery
        runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery) }
            .onFailure { onStatus("Wi-Fi discovery unavailable") }
    }

    companion object {
        private const val SERVICE_TYPE = "_familylink._tcp."
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_ENVELOPE_CHARS = 256 * 1024
    }
}
