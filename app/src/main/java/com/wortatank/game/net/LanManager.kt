package com.wortatank.game.net

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class DiscoveredRoom(
    val roomName: String,
    val code: String,
    val hostIp: String,
    val port: Int,
    val playersCount: Int,
    val maxPlayers: Int
)

/**
 * Newline-delimited JSON packet protocol built strictly on Android SDK's org.json.
 * Every encoded packet is guaranteed to be a single line safe for BufferedReader.readLine().
 */
data class LanPacket(
    val type: String,
    val payload: JSONObject = JSONObject()
) {
    fun encode(): String {
        val root = JSONObject()
        root.put("t", type)
        root.put("p", payload)
        return root.toString().replace("\r", "").replace("\n", "")
    }

    // Typed convenience accessors
    val playerName: String get() = payload.optString("playerName", "")
    val players: JSONArray get() = payload.optJSONArray("players") ?: JSONArray()
    val roomName: String get() = payload.optString("roomName", "")
    val code: String get() = payload.optString("code", "")
    val maxPlayers: Int get() = payload.optInt("maxPlayers", 2)
    val playerIdx: Int get() = payload.optInt("playerIdx", -1)
    val ready: Boolean get() = payload.optBoolean("ready", false)
    val seed: Long get() = payload.optLong("seed", 0L)
    val themeKey: String get() = payload.optString("themeKey", "aurora")
    val tankCount: Int get() = payload.optInt("tankCount", 2)
    val baseHp: Int get() = payload.optInt("baseHp", 100)
    val teamsMode: Boolean get() = payload.optBoolean("teamsMode", false)
    val idx: Int get() = payload.optInt("idx", 0)
    val x: Float get() = payload.optDouble("x", 0.0).toFloat()
    val y: Float get() = payload.optDouble("y", 0.0).toFloat()
    val slope: Float get() = payload.optDouble("slope", 0.0).toFloat()
    val aimAngle: Float get() = payload.optDouble("aimAngle", 0.0).toFloat()
    val power: Float get() = payload.optDouble("power", 0.0).toFloat()
    val weaponId: String get() = payload.optString("weaponId", "shell")
    val targetX: Float get() = payload.optDouble("targetX", 0.0).toFloat()
    val timestamp: Long get() = payload.optLong("ts", 0L)

    companion object {
        const val TYPE_HELLO = "HELLO"
        const val TYPE_LOBBY = "LOBBY"
        const val TYPE_READY = "READY"
        const val TYPE_START = "START"
        const val TYPE_MOVE = "MOVE"
        const val TYPE_FIRE = "FIRE"
        const val TYPE_PING = "PING"
        const val TYPE_PONG = "PONG"

        fun decode(rawLine: String): LanPacket? {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
            return try {
                val root = JSONObject(trimmed)
                val type = root.optString("t", root.optString("type", "")).trim()
                if (type.isEmpty()) return null
                val payload = root.optJSONObject("p")
                    ?: root.optJSONObject("payload")
                    ?: JSONObject()
                LanPacket(type = type, payload = payload)
            } catch (_: Throwable) {
                null
            }
        }

        fun hello(playerName: String): LanPacket {
            val p = JSONObject().apply {
                put("playerName", playerName)
            }
            return LanPacket(TYPE_HELLO, p)
        }

        fun lobby(
            players: JSONArray,
            roomName: String,
            code: String,
            maxPlayers: Int
        ): LanPacket {
            val p = JSONObject().apply {
                put("players", players)
                put("roomName", roomName)
                put("code", code)
                put("maxPlayers", maxPlayers)
            }
            return LanPacket(TYPE_LOBBY, p)
        }

        fun lobby(
            playersJson: String,
            roomName: String,
            code: String,
            maxPlayers: Int
        ): LanPacket {
            val arr = try {
                JSONArray(playersJson)
            } catch (_: Throwable) {
                JSONArray()
            }
            return lobby(arr, roomName, code, maxPlayers)
        }

        fun ready(playerIdx: Int, ready: Boolean): LanPacket {
            val p = JSONObject().apply {
                put("playerIdx", playerIdx)
                put("ready", ready)
            }
            return LanPacket(TYPE_READY, p)
        }

        fun start(
            seed: Long,
            themeKey: String,
            tankCount: Int,
            baseHp: Int,
            players: JSONArray,
            teamsMode: Boolean = false
        ): LanPacket {
            val p = JSONObject().apply {
                put("seed", seed)
                put("themeKey", themeKey)
                put("tankCount", tankCount)
                put("baseHp", baseHp)
                put("teamsMode", teamsMode)
                put("players", players)
            }
            return LanPacket(TYPE_START, p)
        }

        fun start(
            seed: Long,
            themeKey: String,
            tankCount: Int,
            baseHp: Int,
            playersJson: String
        ): LanPacket {
            val arr = try {
                JSONArray(playersJson)
            } catch (_: Throwable) {
                JSONArray()
            }
            return start(seed, themeKey, tankCount, baseHp, arr)
        }

        fun move(
            idx: Int,
            x: Float,
            y: Float,
            slope: Float,
            aimAngle: Float
        ): LanPacket {
            val p = JSONObject().apply {
                put("idx", idx)
                put("x", x.toDouble())
                put("y", y.toDouble())
                put("slope", slope.toDouble())
                put("aimAngle", aimAngle.toDouble())
            }
            return LanPacket(TYPE_MOVE, p)
        }

        fun fire(
            idx: Int,
            aimAngle: Float,
            power: Float,
            weaponId: String,
            targetX: Float
        ): LanPacket {
            val p = JSONObject().apply {
                put("idx", idx)
                put("aimAngle", aimAngle.toDouble())
                put("power", power.toDouble())
                put("weaponId", weaponId)
                put("targetX", targetX.toDouble())
            }
            return LanPacket(TYPE_FIRE, p)
        }

        fun ping(ts: Long = System.currentTimeMillis()): LanPacket {
            val p = JSONObject().apply {
                put("ts", ts)
            }
            return LanPacket(TYPE_PING, p)
        }

        fun pong(ts: Long = System.currentTimeMillis()): LanPacket {
            val p = JSONObject().apply {
                put("ts", ts)
            }
            return LanPacket(TYPE_PONG, p)
        }
    }
}

/**
 * Native Kotlin LAN Discovery (UDP Broadcast) & Low-Latency Room Sync (TCP)
 * for direct Wi-Fi / Hotspot multiplayer with TCP_NODELAY, SO_KEEPALIVE,
 * newline-delimited JSON packets, and 2000ms PING/PONG heartbeat detection.
 */
class LanManager {
    companion object {
        const val UDP_PORT = 45889
        const val TCP_PORT = 45890
        const val HEARTBEAT_INTERVAL_MS = 2000L
        const val HEARTBEAT_TIMEOUT_MS = 30000L
        const val CONNECT_TIMEOUT_MS = 5000
        private const val MAGIC = "WORTA_TANK_V2"

        private fun daemonThreadFactory(prefix: String): ThreadFactory {
            val counter = AtomicInteger(1)
            return ThreadFactory { runnable ->
                Thread(runnable, "$prefix-${counter.getAndIncrement()}").apply {
                    isDaemon = true
                }
            }
        }
    }

    private class ClientSession(
        val id: Long,
        val ip: String,
        val socket: Socket,
        val writer: PrintWriter
    ) {
        val lastSeenMs = AtomicLong(System.currentTimeMillis())
        private val writeLock = Any()

        fun sendLine(line: String): Boolean {
            return synchronized(writeLock) {
                try {
                    if (socket.isClosed) return false
                    writer.println(line)
                    !writer.checkError()
                } catch (_: Throwable) {
                    false
                }
            }
        }

        fun closeQuietly() {
            try {
                writer.close()
            } catch (_: Throwable) {
            }
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
    }

    private val ioPool = Executors.newCachedThreadPool(daemonThreadFactory("WortaLan-IO"))
    private val txExecutor = Executors.newSingleThreadExecutor(daemonThreadFactory("WortaLan-TX"))
    private val heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(daemonThreadFactory("WortaLan-HB"))

    private val running = AtomicBoolean(false)
    private val isHostMode = AtomicBoolean(false)
    private val sessionGen = AtomicLong(0L)
    private val clientIdSeq = AtomicLong(1L)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var udpBroadcastSocket: DatagramSocket? = null

    @Volatile
    private var udpDiscoverSocket: DatagramSocket? = null

    @Volatile
    private var guestSocket: Socket? = null

    @Volatile
    private var guestWriter: PrintWriter? = null

    private val guestWriteLock = Any()
    private val guestLastSeenMs = AtomicLong(0L)

    @Volatile
    private var heartbeatFuture: ScheduledFuture<*>? = null

    private val clients = CopyOnWriteArrayList<ClientSession>()

    val isHost: Boolean get() = running.get() && isHostMode.get()
    val isConnected: Boolean get() = running.get() && (isHostMode.get() || (guestSocket?.isConnected == true && guestSocket?.isClosed == false))
    val connectedClientCount: Int get() = clients.size

    /**
     * Scans active network interfaces to return the device's Wi-Fi / Hotspot IPv4 address.
     */
    fun getLocalIpv4Address(): String {
        var preferredWifiIp: String? = null
        var siteLocalIp: String? = null
        var fallbackIp: String? = null

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val isUp = try {
                    iface.isUp
                } catch (_: Throwable) {
                    false
                }
                if (!isUp || iface.isLoopback) continue

                val name = (iface.name ?: "").lowercase()
                val isPreferredLan = name.startsWith("wlan") ||
                    name.startsWith("ap") ||
                    name.startsWith("swlan") ||
                    name.startsWith("softap") ||
                    name.startsWith("wifi") ||
                    name.startsWith("p2p") ||
                    name.startsWith("eth")
                val isCellularOrTunnel = name.startsWith("rmnet") ||
                    name.startsWith("ccmni") ||
                    name.startsWith("tun") ||
                    name.startsWith("ppp") ||
                    name.startsWith("dummy")

                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val hostAddr = addr.hostAddress ?: continue
                        if (isPreferredLan && addr.isSiteLocalAddress) {
                            preferredWifiIp = hostAddr
                            break
                        }
                        if (!isCellularOrTunnel && addr.isSiteLocalAddress && siteLocalIp == null) {
                            siteLocalIp = hostAddr
                        }
                        if (!isCellularOrTunnel && fallbackIp == null) {
                            fallbackIp = hostAddr
                        }
                    }
                }
                if (preferredWifiIp != null) break
            }
        } catch (_: Throwable) {
        }

        return preferredWifiIp ?: siteLocalIp ?: fallbackIp ?: "127.0.0.1"
    }

    fun startHost(
        roomName: String,
        roomCode: String,
        maxPlayers: Int,
        onClientConnected: (String) -> Unit,
        onMessage: (String) -> Unit,
        onPacket: (LanPacket, String) -> Unit = { _, _ -> },
        onClientDisconnected: (String) -> Unit = {}
    ) {
        stop()
        val gen = sessionGen.incrementAndGet()
        running.set(true)
        isHostMode.set(true)

        // 1. UDP Broadcast Beacon so nearby phones auto-discover the room
        ioPool.execute {
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket().apply {
                    broadcast = true
                }
                udpBroadcastSocket = sock
                val broadcastAddr = InetAddress.getByName("255.255.255.255")
                while (isActiveSession(gen)) {
                    val payload = "$MAGIC|$roomName|$roomCode|$TCP_PORT|${clients.size + 1}|$maxPlayers"
                    val bytes = payload.toByteArray(Charsets.UTF_8)
                    val pkt = DatagramPacket(bytes, bytes.size, broadcastAddr, UDP_PORT)
                    try {
                        sock.send(pkt)
                    } catch (_: Throwable) {
                    }
                    try {
                        Thread.sleep(1200)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    sock?.close()
                } catch (_: Throwable) {
                }
                if (udpBroadcastSocket === sock) {
                    udpBroadcastSocket = null
                }
            }
        }

        // 2. Host Heartbeat Watchdog (PING every 2000ms + fast disconnect detection)
        heartbeatFuture = heartbeatExecutor.scheduleAtFixedRate(
            {
                if (!isActiveSession(gen)) return@scheduleAtFixedRate
                val now = System.currentTimeMillis()
                val pingLine = LanPacket.ping(now).encode()
                for (session in clients) {
                    if (now - session.lastSeenMs.get() > HEARTBEAT_TIMEOUT_MS) {
                        session.closeQuietly()
                    } else if (!session.sendLine(pingLine)) {
                        session.closeQuietly()
                    }
                }
            },
            HEARTBEAT_INTERVAL_MS,
            HEARTBEAT_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        )

        // 3. TCP Room Server with TCP_NODELAY & SO_KEEPALIVE
        ioPool.execute {
            var srv: ServerSocket? = null
            try {
                srv = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(TCP_PORT))
                }
                serverSocket = srv

                while (isActiveSession(gen)) {
                    val client = try {
                        srv.accept()
                    } catch (_: Throwable) {
                        break
                    }

                    if (clients.size >= (maxPlayers.coerceIn(2, 6) - 1)) {
                        client.close()
                        continue
                    }
                    try {
                        client.tcpNoDelay = true
                        client.keepAlive = true
                    } catch (_: Throwable) {
                    }

                    val writer = PrintWriter(
                        BufferedWriter(OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8)),
                        true
                    )
                    val clientIp = client.inetAddress?.hostAddress ?: "لاعب"
                    val session = ClientSession(
                        id = clientIdSeq.getAndIncrement(),
                        ip = clientIp,
                        socket = client,
                        writer = writer
                    )
                    clients.add(session)
                    onClientConnected(clientIp)

                    ioPool.execute {
                        try {
                            BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8)).use { reader ->
                                var line: String? = null
                                while (isActiveSession(gen) && reader.readLine().also { line = it } != null) {
                                    val msg = line ?: continue
                                    session.lastSeenMs.set(System.currentTimeMillis())

                                    val packet = LanPacket.decode(msg)
                                    if (packet != null) {
                                        when (packet.type) {
                                            LanPacket.TYPE_PING -> {
                                                val pongLine = LanPacket.pong(packet.timestamp).encode()
                                                txExecutor.execute {
                                                    if (isActiveSession(gen)) {
                                                        session.sendLine(pongLine)
                                                    }
                                                }
                                                continue
                                            }
                                            LanPacket.TYPE_PONG -> {
                                                continue
                                            }
                                            else -> {
                                                onPacket(packet, session.ip)
                                                onMessage(msg)
                                                broadcastFromHost(msg, excludeClientId = session.id)
                                            }
                                        }
                                    } else {
                                        onMessage(msg)
                                        broadcastFromHost(msg, excludeClientId = session.id)
                                    }
                                }
                            }
                        } catch (_: Throwable) {
                        } finally {
                            val removed = clients.remove(session)
                            session.closeQuietly()
                            if (removed && isActiveSession(gen)) {
                                onClientDisconnected(session.ip)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    srv?.close()
                } catch (_: Throwable) {
                }
                if (serverSocket === srv) {
                    serverSocket = null
                }
            }
        }
    }

    fun discoverRooms(timeoutMs: Int = 2200, onResult: (List<DiscoveredRoom>) -> Unit) {
        ioPool.execute {
            val found = linkedMapOf<String, DiscoveredRoom>()
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(UDP_PORT))
                    soTimeout = 450
                }
                udpDiscoverSocket = sock
                val end = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(1024)
                while (System.currentTimeMillis() < end) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val str = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val parts = str.split("|")
                        if (parts.size >= 6 && parts[0] == MAGIC) {
                            val ip = pkt.address?.hostAddress ?: continue
                            found[ip] = DiscoveredRoom(
                                roomName = parts[1],
                                code = parts[2],
                                hostIp = ip,
                                port = parts[3].toIntOrNull() ?: TCP_PORT,
                                playersCount = parts[4].toIntOrNull() ?: 1,
                                maxPlayers = parts[5].toIntOrNull() ?: 2
                            )
                        }
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    sock?.close()
                } catch (_: Throwable) {
                }
                if (udpDiscoverSocket === sock) {
                    udpDiscoverSocket = null
                }
            }
            onResult(found.values.toList())
        }
    }

    fun joinRoom(
        hostIp: String,
        port: Int = TCP_PORT,
        onConnected: () -> Unit,
        onMessage: (String) -> Unit,
        onError: (String) -> Unit,
        onPacket: (LanPacket) -> Unit = {},
        onDisconnected: (String) -> Unit = {}
    ) {
        stop()
        val gen = sessionGen.incrementAndGet()
        running.set(true)
        isHostMode.set(false)

        ioPool.execute {
            var sock: Socket? = null
            var connected = false
            try {
                val activeSock = Socket().apply {
                    tcpNoDelay = true
                    keepAlive = true
                }
                sock = activeSock
                activeSock.connect(InetSocketAddress(hostIp, port), CONNECT_TIMEOUT_MS)
                activeSock.tcpNoDelay = true
                activeSock.keepAlive = true

                if (!isActiveSession(gen)) {
                    try {
                        activeSock.close()
                    } catch (_: Throwable) {
                    }
                    return@execute
                }

                guestSocket = activeSock
                guestWriter = PrintWriter(
                    BufferedWriter(OutputStreamWriter(activeSock.getOutputStream(), Charsets.UTF_8)),
                    true
                )
                guestLastSeenMs.set(System.currentTimeMillis())
                connected = true

                // Guest Heartbeat Watchdog (PING every 2000ms + fast disconnect detection)
                heartbeatFuture = heartbeatExecutor.scheduleAtFixedRate(
                    {
                        if (!isActiveSession(gen)) return@scheduleAtFixedRate
                        val now = System.currentTimeMillis()
                        if (now - guestLastSeenMs.get() > HEARTBEAT_TIMEOUT_MS) {
                            try {
                                activeSock.close()
                            } catch (_: Throwable) {
                            }
                        } else {
                            if (!sendToHostDirect(LanPacket.ping(now).encode())) {
                                try {
                                    activeSock.close()
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    },
                    HEARTBEAT_INTERVAL_MS,
                    HEARTBEAT_INTERVAL_MS,
                    TimeUnit.MILLISECONDS
                )

                onConnected()

                BufferedReader(InputStreamReader(activeSock.getInputStream(), Charsets.UTF_8)).use { reader ->
                    var line: String? = null
                    while (isActiveSession(gen) && reader.readLine().also { line = it } != null) {
                        val msg = line ?: continue
                        guestLastSeenMs.set(System.currentTimeMillis())

                        val packet = LanPacket.decode(msg)
                        if (packet != null) {
                            when (packet.type) {
                                LanPacket.TYPE_PING -> {
                                    val pongLine = LanPacket.pong(packet.timestamp).encode()
                                    txExecutor.execute {
                                        if (isActiveSession(gen)) {
                                            sendToHostDirect(pongLine)
                                        }
                                    }
                                    continue
                                }
                                LanPacket.TYPE_PONG -> {
                                    continue
                                }
                                else -> {
                                    onPacket(packet)
                                    onMessage(msg)
                                }
                            }
                        } else {
                            onMessage(msg)
                        }
                    }
                }

                if (isActiveSession(gen)) {
                    onDisconnected("انقطع الاتصال بالمضيف")
                }
            } catch (e: Throwable) {
                if (isActiveSession(gen)) {
                    if (!connected) {
                        onError(e.message ?: "تعذر الاتصال بالمضيف")
                    } else {
                        onDisconnected(e.message ?: "انقطع الاتصال بالمضيف")
                    }
                }
            } finally {
                heartbeatFuture?.cancel(false)
                try {
                    sock?.close()
                } catch (_: Throwable) {
                }
                if (guestSocket === sock) {
                    guestSocket = null
                    guestWriter = null
                }
            }
        }
    }

    fun sendPacket(packet: LanPacket) {
        send(packet.encode())
    }

    fun send(message: String) {
        val sanitized = message.replace("\r", "").replace("\n", "")
        if (sanitized.isEmpty()) return
        val gen = sessionGen.get()
        txExecutor.execute {
            if (!isActiveSession(gen)) return@execute
            if (isHostMode.get()) {
                broadcastFromHost(sanitized)
            } else {
                sendToHostDirect(sanitized)
            }
        }
    }

    private fun sendToHostDirect(line: String): Boolean {
        return synchronized(guestWriteLock) {
            val writer = guestWriter ?: return false
            val sock = guestSocket ?: return false
            if (sock.isClosed) return false
            try {
                writer.println(line)
                !writer.checkError()
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun broadcastFromHost(message: String, excludeClientId: Long? = null) {
        for (session in clients) {
            if (excludeClientId != null && session.id == excludeClientId) continue
            if (!session.sendLine(message)) {
                session.closeQuietly()
            }
        }
    }

    private fun isActiveSession(gen: Long): Boolean {
        return running.get() && sessionGen.get() == gen
    }

    /**
     * Stops active LAN hosting/joining and closes all sockets cleanly.
     * The LanManager instance remains reusable for subsequent sessions.
     */
    fun stop() {
        running.set(false)
        isHostMode.set(false)
        sessionGen.incrementAndGet()

        heartbeatFuture?.cancel(true)
        heartbeatFuture = null

        try {
            udpBroadcastSocket?.close()
        } catch (_: Throwable) {
        }
        udpBroadcastSocket = null

        try {
            udpDiscoverSocket?.close()
        } catch (_: Throwable) {
        }
        udpDiscoverSocket = null

        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null

        for (session in clients) {
            session.closeQuietly()
        }
        clients.clear()

        synchronized(guestWriteLock) {
            try {
                guestWriter?.close()
            } catch (_: Throwable) {
            }
            guestWriter = null
            try {
                guestSocket?.close()
            } catch (_: Throwable) {
            }
            guestSocket = null
        }
    }

    /**
     * Permanent teardown (e.g., Activity onDestroy) that stops all sockets and
     * terminates background executors with zero leaked threads.
     */
    fun shutdown() {
        stop()
        try {
            heartbeatExecutor.shutdownNow()
        } catch (_: Throwable) {
        }
        try {
            txExecutor.shutdownNow()
        } catch (_: Throwable) {
        }
        try {
            ioPool.shutdownNow()
        } catch (_: Throwable) {
        }
    }
}
