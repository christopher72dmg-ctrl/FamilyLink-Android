package ca.grandlake.familylink

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap

/**
 * Announces this FamilyLink installation on the current Wi-Fi network and
 * discovers other FamilyLink installations. This is discovery only: it does
 * not send messages or mark an unpaired phone as trusted.
 */
data class NearbyFamilyDevice(
    val deviceId: String,
    val displayName: String,
    val host: String,
    val port: Int,
    val publicKeyBase64: String
)

class LocalPeerDiscovery(
    context: Context,
    private val identityStore: DeviceIdentityStore,
    private val onDevicesChanged: (List<NearbyFamilyDevice>) -> Unit
) {
    companion object {
        private const val SERVICE_TYPE = "_familylink._tcp."
        private const val SERVICE_PORT = 38473
    }

    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val identity = identityStore.getOrCreate()
    private val peers = ConcurrentHashMap<String, NearbyFamilyDevice>()
    private var started = false
    private var serverSocket: ServerSocket? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    @Synchronized
    fun start() {
        if (started) return
        started = true

        try {
            serverSocket = ServerSocket(SERVICE_PORT)
        } catch (_: Exception) {
            started = false
            return
        }

        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "FamilyLink-${identity.deviceId.take(8)}"
            serviceType = SERVICE_TYPE
            port = SERVICE_PORT
            setAttribute("deviceId", identity.deviceId)
            setAttribute("displayName", identity.displayName.take(50))
            setAttribute("publicKey", identity.publicKeyBase64)
        }

        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }

        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                stop()
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                stop()
            }
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType.trimEnd('.') != SERVICE_TYPE.trimEnd('.')) return
                if (serviceInfo.serviceName == "FamilyLink-${identity.deviceId.take(8)}") return
                try {
                    nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val deviceId = info.attributes["deviceId"]?.toString(Charsets.UTF_8).orEmpty()
                            if (deviceId.isBlank() || deviceId == identity.deviceId) return
                            val device = NearbyFamilyDevice(
                                deviceId = deviceId,
                                displayName = info.attributes["displayName"]?.toString(Charsets.UTF_8)
                                    ?.ifBlank { "FamilyLink device" } ?: "FamilyLink device",
                                host = info.host?.hostAddress.orEmpty(),
                                port = info.port,
                                publicKeyBase64 = info.attributes["publicKey"]?.toString(Charsets.UTF_8).orEmpty()
                            )
                            if (device.host.isNotBlank() && device.port > 0) {
                                peers[device.deviceId] = device
                                onDevicesChanged(peers.values.sortedBy { it.displayName })
                            }
                        }
                    })
                } catch (_: Exception) {
                    // A service can disappear while Android is resolving it.
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                // A fresh discovery cycle will rebuild the list; avoid guessing
                // which device was lost from the service name alone.
            }
        }

        try {
            nsd.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        } catch (_: Exception) {
            stop()
        }
    }

    @Synchronized
    fun stop() {
        if (!started) return
        started = false
        discoveryListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        registrationListener?.let { runCatching { nsd.unregisterService(it) } }
        discoveryListener = null
        registrationListener = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        peers.clear()
        onDevicesChanged(emptyList())
    }
}
