package com.zonadecapa.game

import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class ClientNetInput(
    val playerId: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val isCrouching: Boolean,
    val isMoving: Boolean,
    val isSprinting: Boolean,
    val weaponName: String,
    val isReloading: Boolean,
    val lastSeenMs: Long
)

data class ClientFireEvent(
    val playerId: Int,
    val ox: Float,
    val oy: Float,
    val oz: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val weaponName: String
)

data class ClientGlooEvent(
    val playerId: Int,
    val x: Float,
    val z: Float,
    val yawDeg: Float
)

data class RemoteCombatantSnap(
    val id: Int,
    val name: String,
    val skinName: String,
    val styleId: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    val hp: Int,
    val armor: Int,
    val alive: Boolean,
    val animName: String,
    val weaponName: String,
    val isFiring: Boolean,
    val isReloading: Boolean,
    val isHuman: Boolean,
    val kills: Int,
    val headshots: Int,
    val damageDealt: Int,
    val pingMs: Int
)

data class RemoteMatchSnapshot(
    val combatants: List<RemoteCombatantSnap>,
    val glooWalls: List<GlooWallInstance>,
    val safeZone: SafeZoneState,
    val killFeed: List<KillFeedEntry>,
    val matchEnded: Boolean,
    val winnerId: Int
)

interface LanEventListener {
    fun onLanStateChanged(state: LanRoomState)
    fun onLanMatchStarted(myPlayerId: Int, peers: List<LanPeerInfo>)
    fun onClientInputReceived(input: ClientNetInput)
    fun onClientFireReceived(event: ClientFireEvent)
    fun onClientGlooReceived(event: ClientGlooEvent)
    fun onHostSnapshotReceived(snapshot: RemoteMatchSnapshot)
    fun onHostClosedRoom(reason: String)
}

/**
 * Pure Kotlin Wi-Fi / Hotspot LAN Multiplayer engine using UDP:
 * - Port 45678: automatic room discovery broadcasts
 * - Port 45679: low-latency room lobby, RTT ping/pong, client inputs & 20Hz host snapshots
 * Works offline on any shared Wi-Fi or phone Hotspot with optional manual IP fallback.
 */
class LanMultiplayerManager(
    private val listener: LanEventListener
) {
    private val running = AtomicBoolean(false)
    private var gameSocket: DatagramSocket? = null
    private var discoverySocket: DatagramSocket? = null

    @Volatile var role: LanRole = LanRole.OFFLINE
        private set
    @Volatile var myPlayerId: Int = 0
        private set
    @Volatile var roomCode: String = ""
        private set
    @Volatile var inMatch: Boolean = false
        private set
    @Volatile var currentPingMs: Int = 0
        private set

    private var hostAddress: InetAddress? = null
    private var myNickname: String = "CapaBR"
    private var mySkin: CharacterSkin = CharacterSkin.SOLDIER
    private var myStyleId: String = "classic"

    private data class RemoteClientSlot(
        val id: Int,
        val address: InetAddress,
        val port: Int,
        var nickname: String,
        var skin: CharacterSkin,
        var styleId: String,
        var pingMs: Int = 0,
        var lastSeenMs: Long = System.currentTimeMillis(),
        var lastPingSentMs: Long = 0L
    )

    private val hostClients = ConcurrentHashMap<Int, RemoteClientSlot>()
    private val discoveredMap = ConcurrentHashMap<String, Pair<LanRoomEntry, Long>>()
    private val peerList = CopyOnWriteArrayList<LanPeerInfo>()

    private var workerThread: Thread? = null
    private var discoveryThread: Thread? = null
    private var heartbeatThread: Thread? = null
    private var clientLastPingSentMs = 0L
    private var clientLastHostSeenMs = 0L

    fun getLocalIpAddress(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            var bestIp: String? = null
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (addr in ni.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                            return ip
                        }
                        if (bestIp == null) bestIp = ip
                    }
                }
            }
            bestIp ?: "127.0.0.1"
        } catch (_: Throwable) {
            "127.0.0.1"
        }
    }

    fun startDiscovery(nickname: String, skin: CharacterSkin, styleId: String) {
        updateIdentity(nickname, skin, styleId)
        if (role == LanRole.HOST || role == LanRole.CLIENT) return
        stopAll()
        running.set(true)
        try {
            discoverySocket = DatagramSocket(DISCOVERY_PORT).apply {
                broadcast = true
                reuseAddress = true
                soTimeout = 500
            }
        } catch (_: Throwable) {
            emitState(error = "Não foi possível escutar a rede Wi-Fi/Hotspot.")
            return
        }
        emitState(status = "Procurando salas na rede...")

        discoveryThread = Thread {
            val buf = ByteArray(2048)
            while (running.get() && role == LanRole.OFFLINE) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    discoverySocket?.receive(pkt)
                    val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val json = JSONObject(msg)
                    if (json.optString("t") == "ANNOUNCE") {
                        val code = json.optString("code", "").take(6)
                        val hostIp = pkt.address.hostAddress ?: continue
                        val entry = LanRoomEntry(
                            roomCode = code,
                            hostIp = hostIp,
                            hostName = json.optString("host", "Sala").take(16),
                            playerCount = json.optInt("count", 1).coerceIn(1, 4),
                            maxPlayers = 4,
                            inMatch = json.optBoolean("inMatch", false)
                        )
                        discoveredMap[hostIp] = entry to System.currentTimeMillis()
                    }
                } catch (_: Throwable) {
                    // Timeout or parse ignore
                }
                val now = System.currentTimeMillis()
                discoveredMap.entries.removeIf { now - it.value.second > 4500L }
                emitState(status = if (discoveredMap.isEmpty()) "Procurando salas no Wi-Fi/Hotspot..." else "${discoveredMap.size} sala(s) encontrada(s)")
            }
        }.apply { isDaemon = true; start() }
    }

    fun hostRoom(nickname: String, skin: CharacterSkin, styleId: String) {
        stopAll()
        updateIdentity(nickname, skin, styleId)
        running.set(true)
        role = LanRole.HOST
        myPlayerId = 0
        inMatch = false
        roomCode = ((1000..9999).random()).toString()
        hostClients.clear()
        refreshHostPeers()

        try {
            gameSocket = DatagramSocket(GAME_PORT).apply {
                reuseAddress = true
                soTimeout = 400
            }
            discoverySocket = DatagramSocket().apply {
                broadcast = true
            }
        } catch (_: Throwable) {
            role = LanRole.OFFLINE
            running.set(false)
            emitState(error = "Erro ao abrir porta LAN ($GAME_PORT).")
            return
        }

        val ip = getLocalIpAddress()
        emitState(status = "Aguardando jogadores em $ip (Código $roomCode)")

        workerThread = Thread { runHostReceiver() }.apply { isDaemon = true; start() }
        heartbeatThread = Thread { runHostHeartbeat() }.apply { isDaemon = true; start() }
    }

    fun joinRoom(ipInput: String, nickname: String, skin: CharacterSkin, styleId: String) {
        val cleanIp = ipInput.trim()
        if (cleanIp.isBlank()) {
            emitState(error = "Digite o IP local do Host.")
            return
        }
        stopAll()
        updateIdentity(nickname, skin, styleId)
        running.set(true)
        role = LanRole.CLIENT
        inMatch = false
        currentPingMs = 0

        try {
            hostAddress = InetAddress.getByName(cleanIp)
            gameSocket = DatagramSocket().apply {
                soTimeout = 400
            }
        } catch (_: Throwable) {
            role = LanRole.OFFLINE
            running.set(false)
            emitState(error = "IP inválido: $cleanIp")
            return
        }

        clientLastHostSeenMs = System.currentTimeMillis()
        emitState(status = "Conectando a $cleanIp...")

        sendToHost(
            JSONObject().apply {
                put("t", "JOIN")
                put("nick", myNickname)
                put("skin", mySkin.name)
                put("style", myStyleId)
            }
        )

        workerThread = Thread { runClientReceiver() }.apply { isDaemon = true; start() }
        heartbeatThread = Thread { runClientHeartbeat() }.apply { isDaemon = true; start() }
    }

    fun updateIdentity(nickname: String, skin: CharacterSkin, styleId: String) {
        myNickname = nickname.take(16).ifBlank { "CapaBR" }
        mySkin = skin
        myStyleId = styleId
        if (role == LanRole.HOST) {
            refreshHostPeers()
            broadcastLobbyState()
        }
    }

    fun startLanMatch() {
        if (role != LanRole.HOST) return
        inMatch = true
        val startJson = JSONObject().apply {
            put("t", "START")
            put("peers", buildPeersJson())
        }
        repeat(3) {
            sendToAllClients(startJson)
        }
        val peers = peerList.toList()
        emitState(status = "Partida iniciada!")
        listener.onLanMatchStarted(0, peers)
    }

    fun getCurrentPeers(): List<LanPeerInfo> = peerList.toList()

    fun sendHostSnapshot(
        combatants: List<Combatant>,
        glooWalls: List<GlooWallInstance>,
        safeZone: SafeZoneState,
        killFeed: List<KillFeedEntry>,
        matchEnded: Boolean,
        winnerId: Int
    ) {
        if (role != LanRole.HOST || !running.get()) return
        val cArr = JSONArray()
        for (c in combatants) {
            cArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("n", c.name.take(16))
                    put("sk", c.skin.name)
                    put("st", c.skinStyleId)
                    put("x", round2(c.x))
                    put("y", round2(c.y))
                    put("z", round2(c.z))
                    put("yw", round1(c.yawDeg))
                    put("hp", c.hp)
                    put("ar", c.armor)
                    put("al", c.alive)
                    put("an", c.animState.name)
                    put("wp", c.activeWeapon.type.name)
                    put("fr", c.muzzleFlashTimer > 0f)
                    put("rl", c.reloadTimer > 0f)
                    put("hu", c.isPlayer || c.isRemotePlayer)
                    put("k", c.kills)
                    put("hs", c.headshots)
                    put("dm", c.damageDealt)
                    put("pg", c.pingMs)
                }
            )
        }
        val gArr = JSONArray()
        for (g in glooWalls) {
            gArr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("x", round2(g.x))
                    put("y", round2(g.y))
                    put("z", round2(g.z))
                    put("yw", round1(g.yawDeg))
                    put("hp", g.hp)
                }
            )
        }
        val kfArr = JSONArray()
        for (k in killFeed.take(4)) {
            kfArr.put(
                JSONObject().apply {
                    put("id", k.id)
                    put("kl", k.killer)
                    put("vc", k.victim)
                    put("wp", k.weapon)
                    put("hs", k.isHeadshot)
                }
            )
        }
        val snap = JSONObject().apply {
            put("t", "SNAP")
            put("c", cArr)
            put("g", gArr)
            put("sz", JSONObject().apply {
                put("ph", safeZone.phase)
                put("cx", round2(safeZone.currentX))
                put("cz", round2(safeZone.currentZ))
                put("cr", round2(safeZone.currentRadius))
                put("nx", round2(safeZone.nextX))
                put("nz", round2(safeZone.nextZ))
                put("nr", round2(safeZone.nextRadius))
                put("sh", safeZone.isShrinking)
                put("tr", round1(safeZone.timeRemaining))
                put("dm", round1(safeZone.damagePerSecond))
            })
            put("kf", kfArr)
            put("end", matchEnded)
            put("win", winnerId)
        }
        sendToAllClients(snap)
    }

    fun sendClientState(p: Combatant) {
        if (role != LanRole.CLIENT || !running.get()) return
        sendToHost(
            JSONObject().apply {
                put("t", "CSTATE")
                put("id", myPlayerId)
                put("x", round2(p.x))
                put("y", round2(p.y))
                put("z", round2(p.z))
                put("yw", round1(p.yawDeg))
                put("pt", round1(p.pitchDeg))
                put("cr", p.isCrouching)
                put("mv", p.isMoving)
                put("sp", p.isSprinting)
                put("wp", p.activeWeapon.type.name)
                put("rl", p.reloadTimer > 0f)
            }
        )
    }

    fun sendClientFire(ox: Float, oy: Float, oz: Float, yawDeg: Float, pitchDeg: Float, weapon: WeaponType) {
        if (role != LanRole.CLIENT || !running.get()) return
        sendToHost(
            JSONObject().apply {
                put("t", "CFIRE")
                put("id", myPlayerId)
                put("ox", round2(ox))
                put("oy", round2(oy))
                put("oz", round2(oz))
                put("yw", round1(yawDeg))
                put("pt", round1(pitchDeg))
                put("wp", weapon.name)
            }
        )
    }

    fun sendClientGloo(x: Float, z: Float, yawDeg: Float) {
        if (role != LanRole.CLIENT || !running.get()) return
        sendToHost(
            JSONObject().apply {
                put("t", "CGLOO")
                put("id", myPlayerId)
                put("x", round2(x))
                put("z", round2(z))
                put("yw", round1(yawDeg))
            }
        )
    }

    fun leaveRoom() {
        if (role == LanRole.HOST) {
            sendToAllClients(JSONObject().apply { put("t", "CLOSE") })
        }
        stopAll()
        emitState(status = "")
    }

    fun stopAll() {
        running.set(false)
        role = LanRole.OFFLINE
        inMatch = false
        roomCode = ""
        currentPingMs = 0
        hostClients.clear()
        peerList.clear()
        try { gameSocket?.close() } catch (_: Throwable) {}
        try { discoverySocket?.close() } catch (_: Throwable) {}
        gameSocket = null
        discoverySocket = null
        hostAddress = null
    }

    private fun runHostReceiver() {
        val buf = ByteArray(16_384)
        while (running.get() && role == LanRole.HOST) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                gameSocket?.receive(pkt)
                if (pkt.length <= 0 || pkt.length > 8192) continue
                val json = JSONObject(String(pkt.data, 0, pkt.length, Charsets.UTF_8))
                val type = json.optString("t")
                when (type) {
                    "JOIN" -> handleClientJoin(pkt, json)
                    "PING" -> {
                        val cid = json.optInt("id", -1)
                        hostClients[cid]?.lastSeenMs = System.currentTimeMillis()
                        val pong = JSONObject().apply {
                            put("t", "PONG")
                            put("ts", json.optLong("ts", 0L))
                        }
                        sendRaw(pong.toString(), pkt.address, pkt.port)
                    }
                    "PONG" -> {
                        val cid = json.optInt("id", -1)
                        val sent = json.optLong("ts", 0L)
                        val slot = hostClients[cid]
                        if (slot != null && sent > 0L) {
                            slot.pingMs = (System.currentTimeMillis() - sent).toInt().coerceIn(1, 999)
                            slot.lastSeenMs = System.currentTimeMillis()
                        }
                    }
                    "CSTATE" -> {
                        val cid = json.optInt("id", -1)
                        val slot = hostClients[cid] ?: continue
                        slot.lastSeenMs = System.currentTimeMillis()
                        listener.onClientInputReceived(
                            ClientNetInput(
                                playerId = cid,
                                x = json.optDouble("x", 0.0).toFloat().coerceIn(-105f, 105f),
                                y = json.optDouble("y", 0.0).toFloat().coerceIn(-2f, 25f),
                                z = json.optDouble("z", 0.0).toFloat().coerceIn(-105f, 105f),
                                yawDeg = json.optDouble("yw", 0.0).toFloat(),
                                pitchDeg = json.optDouble("pt", 0.0).toFloat().coerceIn(-55f, 55f),
                                isCrouching = json.optBoolean("cr", false),
                                isMoving = json.optBoolean("mv", false),
                                isSprinting = json.optBoolean("sp", false),
                                weaponName = json.optString("wp", "SCAR"),
                                isReloading = json.optBoolean("rl", false),
                                lastSeenMs = slot.lastSeenMs
                            )
                        )
                    }
                    "CFIRE" -> {
                        val cid = json.optInt("id", -1)
                        if (!hostClients.containsKey(cid)) continue
                        listener.onClientFireReceived(
                            ClientFireEvent(
                                playerId = cid,
                                ox = json.optDouble("ox", 0.0).toFloat().coerceIn(-105f, 105f),
                                oy = json.optDouble("oy", 0.0).toFloat().coerceIn(-2f, 25f),
                                oz = json.optDouble("oz", 0.0).toFloat().coerceIn(-105f, 105f),
                                yawDeg = json.optDouble("yw", 0.0).toFloat(),
                                pitchDeg = json.optDouble("pt", 0.0).toFloat().coerceIn(-55f, 55f),
                                weaponName = json.optString("wp", "SCAR")
                            )
                        )
                    }
                    "CGLOO" -> {
                        val cid = json.optInt("id", -1)
                        if (!hostClients.containsKey(cid)) continue
                        listener.onClientGlooReceived(
                            ClientGlooEvent(
                                playerId = cid,
                                x = json.optDouble("x", 0.0).toFloat().coerceIn(-100f, 100f),
                                z = json.optDouble("z", 0.0).toFloat().coerceIn(-100f, 100f),
                                yawDeg = json.optDouble("yw", 0.0).toFloat()
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
                // Socket timeout or malformed packet ignored safely
            }
        }
    }

    private fun handleClientJoin(pkt: DatagramPacket, json: JSONObject) {
        val nick = json.optString("nick", "Jogador").take(16).ifBlank { "Jogador" }
        val skinName = json.optString("skin", CharacterSkin.SOLDIER.name)
        val skin = CharacterSkin.entries.firstOrNull { it.name == skinName } ?: CharacterSkin.SOLDIER
        val styleId = json.optString("style", "classic").take(24)

        val existing = hostClients.values.firstOrNull { it.address == pkt.address && it.port == pkt.port }
        val assignedId = if (existing != null) {
            existing.nickname = nick
            existing.skin = skin
            existing.styleId = styleId
            existing.lastSeenMs = System.currentTimeMillis()
            existing.id
        } else {
            if (hostClients.size >= 3 || inMatch) {
                sendRaw(
                    JSONObject().apply {
                        put("t", "JOIN_ERR")
                        put("msg", if (inMatch) "Partida já começou." else "Sala cheia (4/4).")
                    }.toString(),
                    pkt.address, pkt.port
                )
                return
            }
            val newId = (1..3).firstOrNull { !hostClients.containsKey(it) } ?: return
            hostClients[newId] = RemoteClientSlot(
                id = newId,
                address = pkt.address,
                port = pkt.port,
                nickname = nick,
                skin = skin,
                styleId = styleId
            )
            newId
        }

        refreshHostPeers()
        val ok = JSONObject().apply {
            put("t", "JOIN_OK")
            put("id", assignedId)
            put("code", roomCode)
            put("peers", buildPeersJson())
        }
        sendRaw(ok.toString(), pkt.address, pkt.port)
        broadcastLobbyState()
        emitState(status = "${peerList.size}/4 jogadores na sala")
    }

    private fun runHostHeartbeat() {
        while (running.get() && role == LanRole.HOST) {
            val now = System.currentTimeMillis()
            // 1. Broadcast room discovery on LAN
            try {
                val ann = JSONObject().apply {
                    put("t", "ANNOUNCE")
                    put("code", roomCode)
                    put("host", myNickname)
                    put("count", 1 + hostClients.size)
                    put("inMatch", inMatch)
                }.toString().toByteArray(Charsets.UTF_8)
                discoverySocket?.send(
                    DatagramPacket(ann, ann.size, InetAddress.getByName("255.255.255.255"), DISCOVERY_PORT)
                )
            } catch (_: Throwable) {}

            // 2. Evict timed-out clients (> 9s)
            val removed = hostClients.entries.removeIf { now - it.value.lastSeenMs > 9000L }
            if (removed) refreshHostPeers()

            // 3. Ping active clients & sync lobby peers
            for (slot in hostClients.values) {
                slot.lastPingSentMs = now
                sendRaw(
                    JSONObject().apply {
                        put("t", "HOST_PING")
                        put("ts", now)
                        put("cid", slot.id)
                    }.toString(),
                    slot.address, slot.port
                )
            }
            if (!inMatch) {
                broadcastLobbyState()
            }
            emitState()
            try { Thread.sleep(1100L) } catch (_: Throwable) { break }
        }
    }

    private fun runClientReceiver() {
        val buf = ByteArray(16_384)
        while (running.get() && role == LanRole.CLIENT) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                gameSocket?.receive(pkt)
                if (pkt.length <= 0 || pkt.length > 15_500) continue
                clientLastHostSeenMs = System.currentTimeMillis()
                val json = JSONObject(String(pkt.data, 0, pkt.length, Charsets.UTF_8))
                when (json.optString("t")) {
                    "JOIN_OK" -> {
                        myPlayerId = json.optInt("id", 1)
                        roomCode = json.optString("code", "")
                        parsePeersJson(json.optJSONArray("peers"))
                        emitState(status = "Conectado na sala $roomCode!")
                    }
                    "JOIN_ERR" -> {
                        val msg = json.optString("msg", "Não foi possível entrar.")
                        stopAll()
                        emitState(error = msg)
                        return
                    }
                    "LOBBY" -> {
                        roomCode = json.optString("code", roomCode)
                        parsePeersJson(json.optJSONArray("peers"))
                        emitState(status = "Na sala $roomCode (${peerList.size}/4)")
                    }
                    "START" -> {
                        parsePeersJson(json.optJSONArray("peers"))
                        inMatch = true
                        emitState(status = "Partida em andamento")
                        listener.onLanMatchStarted(myPlayerId, peerList.toList())
                    }
                    "PONG" -> {
                        val sent = json.optLong("ts", 0L)
                        if (sent > 0L) {
                            currentPingMs = (System.currentTimeMillis() - sent).toInt().coerceIn(1, 999)
                        }
                    }
                    "HOST_PING" -> {
                        val ts = json.optLong("ts", 0L)
                        sendToHost(
                            JSONObject().apply {
                                put("t", "PONG")
                                put("id", myPlayerId)
                                put("ts", ts)
                            }
                        )
                    }
                    "SNAP" -> {
                        val snap = parseSnapshot(json)
                        listener.onHostSnapshotReceived(snap)
                    }
                    "CLOSE" -> {
                        stopAll()
                        listener.onHostClosedRoom("O Host encerrou a sala local.")
                        return
                    }
                }
            } catch (_: Throwable) {
                // Ignore timeout / malformed packet
            }
        }
    }

    private fun runClientHeartbeat() {
        while (running.get() && role == LanRole.CLIENT) {
            val now = System.currentTimeMillis()
            if (now - clientLastHostSeenMs > 9500L) {
                stopAll()
                listener.onHostClosedRoom("Conexão perdida com o Host.")
                return
            }
            clientLastPingSentMs = now
            sendToHost(
                JSONObject().apply {
                    put("t", "PING")
                    put("id", myPlayerId)
                    put("ts", now)
                }
            )
            try { Thread.sleep(1000L) } catch (_: Throwable) { break }
        }
    }

    private fun parseSnapshot(json: JSONObject): RemoteMatchSnapshot {
        val cList = mutableListOf<RemoteCombatantSnap>()
        val cArr = json.optJSONArray("c")
        if (cArr != null) {
            for (i in 0 until cArr.length()) {
                val o = cArr.getJSONObject(i)
                cList += RemoteCombatantSnap(
                    id = o.optInt("id"),
                    name = o.optString("n", "Bot"),
                    skinName = o.optString("sk", CharacterSkin.SOLDIER.name),
                    styleId = o.optString("st", "classic"),
                    x = o.optDouble("x", 0.0).toFloat(),
                    y = o.optDouble("y", 0.0).toFloat(),
                    z = o.optDouble("z", 0.0).toFloat(),
                    yawDeg = o.optDouble("yw", 0.0).toFloat(),
                    hp = o.optInt("hp", 0),
                    armor = o.optInt("ar", 0),
                    alive = o.optBoolean("al", true),
                    animName = o.optString("an", AnimState.IDLE.name),
                    weaponName = o.optString("wp", WeaponType.SCAR.name),
                    isFiring = o.optBoolean("fr", false),
                    isReloading = o.optBoolean("rl", false),
                    isHuman = o.optBoolean("hu", false),
                    kills = o.optInt("k", 0),
                    headshots = o.optInt("hs", 0),
                    damageDealt = o.optInt("dm", 0),
                    pingMs = o.optInt("pg", 0)
                )
            }
        }
        val gList = mutableListOf<GlooWallInstance>()
        val gArr = json.optJSONArray("g")
        if (gArr != null) {
            for (i in 0 until gArr.length()) {
                val o = gArr.getJSONObject(i)
                gList += GlooWallInstance(
                    id = o.optInt("id"),
                    x = o.optDouble("x").toFloat(),
                    y = o.optDouble("y").toFloat(),
                    z = o.optDouble("z").toFloat(),
                    yawDeg = o.optDouble("yw").toFloat(),
                    hp = o.optInt("hp", 120)
                )
            }
        }
        val szObj = json.optJSONObject("sz")
        val sz = if (szObj != null) {
            SafeZoneState(
                phase = szObj.optInt("ph", 1),
                currentX = szObj.optDouble("cx", 0.0).toFloat(),
                currentZ = szObj.optDouble("cz", 0.0).toFloat(),
                currentRadius = szObj.optDouble("cr", 98.0).toFloat(),
                nextX = szObj.optDouble("nx", 0.0).toFloat(),
                nextZ = szObj.optDouble("nz", 0.0).toFloat(),
                nextRadius = szObj.optDouble("nr", 60.0).toFloat(),
                isShrinking = szObj.optBoolean("sh", false),
                timeRemaining = szObj.optDouble("tr", 20.0).toFloat(),
                damagePerSecond = szObj.optDouble("dm", 4.0).toFloat()
            )
        } else SafeZoneState()

        val kfList = mutableListOf<KillFeedEntry>()
        val kfArr = json.optJSONArray("kf")
        if (kfArr != null) {
            for (i in 0 until kfArr.length()) {
                val o = kfArr.getJSONObject(i)
                val killer = o.optString("kl", "")
                val victim = o.optString("vc", "")
                kfList += KillFeedEntry(
                    id = o.optLong("id", i.toLong()),
                    killer = killer,
                    victim = victim,
                    weapon = o.optString("wp", ""),
                    isHeadshot = o.optBoolean("hs", false),
                    isPlayerInvolved = killer == myNickname || victim == myNickname
                )
            }
        }
        return RemoteMatchSnapshot(
            combatants = cList,
            glooWalls = gList,
            safeZone = sz,
            killFeed = kfList,
            matchEnded = json.optBoolean("end", false),
            winnerId = json.optInt("win", -1)
        )
    }

    private fun refreshHostPeers() {
        val list = mutableListOf(
            LanPeerInfo(0, myNickname, mySkin, myStyleId, pingMs = 0, isHost = true, isReady = true)
        )
        hostClients.values.sortedBy { it.id }.forEach { slot ->
            list += LanPeerInfo(slot.id, slot.nickname, slot.skin, slot.styleId, slot.pingMs, isHost = false, isReady = true)
        }
        peerList.clear()
        peerList.addAll(list)
    }

    private fun buildPeersJson(): JSONArray {
        val arr = JSONArray()
        for (p in peerList) {
            arr.put(
                JSONObject().apply {
                    put("id", p.playerId)
                    put("n", p.nickname)
                    put("sk", p.skin.name)
                    put("st", p.skinStyleId)
                    put("pg", p.pingMs)
                    put("h", p.isHost)
                }
            )
        }
        return arr
    }

    private fun parsePeersJson(arr: JSONArray?) {
        if (arr == null) return
        val list = mutableListOf<LanPeerInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val sk = CharacterSkin.entries.firstOrNull { it.name == o.optString("sk") } ?: CharacterSkin.SOLDIER
            list += LanPeerInfo(
                playerId = o.optInt("id"),
                nickname = o.optString("n", "Jogador"),
                skin = sk,
                skinStyleId = o.optString("st", "classic"),
                pingMs = o.optInt("pg", 0),
                isHost = o.optBoolean("h", false),
                isReady = true
            )
        }
        peerList.clear()
        peerList.addAll(list)
    }

    private fun broadcastLobbyState() {
        val msg = JSONObject().apply {
            put("t", "LOBBY")
            put("code", roomCode)
            put("peers", buildPeersJson())
        }
        sendToAllClients(msg)
    }

    private fun sendToAllClients(json: JSONObject) {
        val raw = json.toString()
        for (slot in hostClients.values) {
            sendRaw(raw, slot.address, slot.port)
        }
    }

    private fun sendToHost(json: JSONObject) {
        val addr = hostAddress ?: return
        sendRaw(json.toString(), addr, GAME_PORT)
    }

    private fun sendRaw(text: String, addr: InetAddress, port: Int) {
        val sock = gameSocket ?: return
        try {
            val bytes = text.toByteArray(Charsets.UTF_8)
            sock.send(DatagramPacket(bytes, bytes.size, addr, port))
        } catch (_: Throwable) {}
    }

    private fun emitState(status: String? = null, error: String? = null) {
        listener.onLanStateChanged(
            LanRoomState(
                role = role,
                roomCode = roomCode,
                localIp = getLocalIpAddress(),
                statusText = status ?: "",
                errorText = error,
                peers = peerList.toList(),
                discoveredRooms = discoveredMap.values.map { it.first }.sortedBy { it.roomCode },
                inMatch = inMatch
            )
        )
    }

    private fun round2(v: Float): Double = (kotlin.math.round(v * 100f) / 100.0)
    private fun round1(v: Float): Double = (kotlin.math.round(v * 10f) / 10.0)

    companion object {
        const val DISCOVERY_PORT = 45678
        const val GAME_PORT = 45679
    }
}
