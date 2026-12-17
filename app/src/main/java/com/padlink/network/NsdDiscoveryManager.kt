package com.padlink.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.padlink.model.DiscoveredDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

class NsdDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var multicastLock: WifiManager.MulticastLock? = null
    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val foundMap = LinkedHashMap<String, DiscoveredDevice>()

    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private val lock = Any()

    companion object {
        private const val TYPE_ADB_CLASSIC = "_adb._tcp."
        private const val TYPE_ADB_TLS = "_adb-tls-connect._tcp."
    }

    fun startDiscovery() {
        synchronized(lock) {
            if (_isScanning.value) return
            foundMap.clear()
            _devices.value = emptyList()
            resolveQueue.clear()
            resolving = false
            _isScanning.value = true
        }

        try {
            if (multicastLock == null) {
                multicastLock = wifiManager.createMulticastLock("PadLinkNsdLock").apply {
                    setReferenceCounted(false)
                }
            }
            multicastLock?.acquire()
        } catch (_: SecurityException) {
        }

        startType(TYPE_ADB_CLASSIC, requiresPairing = false)
        startType(TYPE_ADB_TLS, requiresPairing = true)
    }

    fun stopDiscovery() {
        val toStop: List<NsdManager.DiscoveryListener>
        synchronized(lock) {
            toStop = activeListeners.toList()
            activeListeners.clear()
            resolveQueue.clear()
            resolving = false
            _isScanning.value = false
        }

        for (listener in toStop) {
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }

        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun startType(serviceType: String, requiresPairing: Boolean) {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                enqueueResolve(serviceInfo, requiresPairing)
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                synchronized(lock) {
                    val keysToRemove = foundMap.keys.filter { it.startsWith("${serviceInfo.serviceName}|") }
                    for (k in keysToRemove) foundMap.remove(k)
                    _devices.value = foundMap.values.toList()
                }
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                try {
                    nsdManager.stopServiceDiscovery(this)
                } catch (_: Exception) {
                }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

        synchronized(lock) {
            activeListeners.add(listener)
        }
        try {
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo, requiresPairing: Boolean) {
        synchronized(lock) {
            if (!_isScanning.value) return
            resolveQueue.addLast(serviceInfo)
            if (!resolving) {
                resolving = true
                resolveNext(requiresPairing)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext(defaultRequiresPairing: Boolean) {
        val next: NsdServiceInfo? = synchronized(lock) {
            if (!_isScanning.value || resolveQueue.isEmpty()) {
                resolving = false
                null
            } else {
                resolveQueue.removeFirst()
            }
        }
        if (next == null) return

        val isTls = next.serviceType.contains("tls", ignoreCase = true) || defaultRequiresPairing
        try {
            nsdManager.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    resolveNext(defaultRequiresPairing)
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val host = resolved.host?.hostAddress
                    val port = resolved.port
                    if (!host.isNullOrBlank() && port > 0) {
                        val item = DiscoveredDevice(
                            name = resolved.serviceName,
                            host = host,
                            port = port,
                            serviceType = resolved.serviceType,
                            requiresPairing = isTls
                        )
                        synchronized(lock) {
                            foundMap["${item.name}|${item.host}:${item.port}"] = item
                            _devices.value = foundMap.values.toList()
                        }
                    }
                    resolveNext(defaultRequiresPairing)
                }
            })
        } catch (_: Exception) {
            resolveNext(defaultRequiresPairing)
        }
    }
}
