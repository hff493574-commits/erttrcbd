package com.example.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Multi-socket real-time WebSocket client for London Strategic Edge (LSE Data 3.0).
 *
 * Supports BOTH LSE streaming protocols documented at londonstrategicedge.com/api-documentation/:
 * 1. Standard LSE sockets (`chicago-ws`, `data-ws`, `london-ws`, `tsx-ws`):
 *    - Connect -> `welcome` -> send `{"action":"auth","api_key":"..."}` -> `authenticated`
 *    - Subscribe: `{"action":"subscribe","symbol":"..."}`
 *    - Heartbeat: `{"action":"ping"}` every 25s
 *
 * 2. Dedicated CME Group Futures stream (`wss://cme.londonstrategicedge.com/v1/stream`):
 *    - Auth via HTTP upgrade headers (`X-API-Key` & `Authorization: Bearer`) + `?key=` query fallback
 *    - Subscribe within 5s of open using `{"op":"subscribe","symbols":[...],"channels":["trades","bbo"]}`
 *    - Handles L1/L2/L3 trade, BBO, and top-of-book orderbook tick frames.
 */
class LseRealtimeClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _ticks = MutableSharedFlow<RealtimeTick>(extraBufferCapacity = 512)
    val ticks: SharedFlow<RealtimeTick> = _ticks.asSharedFlow()

    private val _connectionState = MutableStateFlow(WsConnectionState.DISCONNECTED)
    val connectionState: StateFlow<WsConnectionState> = _connectionState.asStateFlow()

    private val sockets = ConcurrentHashMap<LseWsEndpoint, WebSocket>()
    private val authenticatedEndpoints = ConcurrentHashMap.newKeySet<LseWsEndpoint>()
    private val subscribedByEndpoint = ConcurrentHashMap<LseWsEndpoint, MutableSet<String>>()
    private val unauthorizedEndpoints = ConcurrentHashMap.newKeySet<LseWsEndpoint>()
    private val heartbeatJobs = ConcurrentHashMap<LseWsEndpoint, Job>()
    private val reconnectJobs = ConcurrentHashMap<LseWsEndpoint, Job>()

    @Volatile
    private var activeApiKey: String = ""

    @Volatile
    private var desiredSymbols: Map<LseWsEndpoint, Set<String>> = emptyMap()

    fun connectAndSubscribe(apiKey: String, symbols: List<MarketSymbol>) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            disconnectAll()
            return
        }

        val keyChanged = activeApiKey != cleanKey
        activeApiKey = cleanKey

        if (keyChanged) {
            unauthorizedEndpoints.clear()
            disconnectAll(keepKey = true)
        }

        // Route every symbol to its documented LSE socket(s).
        // Futures route across CME dedicated stream (exchange codes like ESZ6/NQZ6/GCZ6),
        // chicago-ws (futures + major FX), and data-ws (general futures/commodities) so live
        // futures load regardless of whether the user holds a CME-tier or standard LSE key!
        val routeMap = mutableMapOf<LseWsEndpoint, MutableSet<String>>()
        for (sym in symbols) {
            if (sym.isFutures) {
                val root = FuturesContractResolver.rootSymbol(sym.lseSymbol)
                val frontCode = FuturesContractResolver.frontMonthShortCode(root)
                val candidates = FuturesContractResolver.wsSubscriptionCandidates(sym)

                routeMap.getOrPut(LseWsEndpoint.CME) { linkedSetOf() }.add(frontCode)
                routeMap.getOrPut(LseWsEndpoint.CHICAGO) { linkedSetOf() }.addAll(candidates)
                routeMap.getOrPut(LseWsEndpoint.DATA) { linkedSetOf() }.addAll(candidates)
            } else {
                routeMap.getOrPut(sym.wsEndpoint) { linkedSetOf() }.add(sym.wsSymbol)
                // Forex pairs also stream on data-ws as secondary route if chicago-ws doesn't route an exotic pair
                if (sym.lseMarket.equals("forex", ignoreCase = true) && sym.wsEndpoint == LseWsEndpoint.CHICAGO) {
                    routeMap.getOrPut(LseWsEndpoint.DATA) { linkedSetOf() }.add(sym.wsSymbol)
                }
            }
        }
        desiredSymbols = routeMap.mapValues { it.value.toSet() }

        desiredSymbols.forEach { (endpoint, symbolSet) ->
            if (symbolSet.isEmpty() || unauthorizedEndpoints.contains(endpoint)) return@forEach
            val existingSocket = sockets[endpoint]
            if (existingSocket == null) {
                openSocket(endpoint, cleanKey)
            } else if (authenticatedEndpoints.contains(endpoint)) {
                sendMissingSubscriptions(endpoint, existingSocket, symbolSet)
            }
        }
    }

    private fun openSocket(endpoint: LseWsEndpoint, apiKey: String) {
        reconnectJobs.remove(endpoint)?.cancel()
        if (_connectionState.value != WsConnectionState.AUTHENTICATED) {
            _connectionState.value = WsConnectionState.CONNECTING
        }

        val request = if (endpoint == LseWsEndpoint.CME) {
            val encKey = URLEncoder.encode(apiKey, "UTF-8")
            Request.Builder()
                .url("${endpoint.url}?key=$encKey")
                .header("X-API-Key", apiKey)
                .header("Authorization", "Bearer $apiKey")
                .build()
        } else {
            Request.Builder()
                .url(endpoint.url)
                .header("X-API-Key", apiKey)
                .build()
        }

        val ws = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (endpoint == LseWsEndpoint.CME) {
                        // CME dedicated stream authenticates on upgrade handshake;
                        // must send `{"op":"subscribe",...}` within 5 seconds of open!
                        authenticatedEndpoints.add(endpoint)
                        _connectionState.value = WsConnectionState.AUTHENTICATED
                        startHeartbeat(endpoint, webSocket)
                        val toSub = desiredSymbols[endpoint].orEmpty()
                        sendMissingSubscriptions(endpoint, webSocket, toSub)
                    } else {
                        // Standard LSE socket: wait briefly for `welcome`, or proactively send auth
                        scope.launch {
                            delay(1200L)
                            if (!authenticatedEndpoints.contains(endpoint) && sockets[endpoint] === webSocket) {
                                sendStandardAuth(webSocket, apiKey)
                            }
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(endpoint, webSocket, apiKey, text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (code == 4001 || code == 4003 || code == 1008) {
                        markEndpointUnauthorizedIfSecondary(endpoint)
                    }
                    handleDisconnect(endpoint, webSocket)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val code = response?.code ?: 0
                    if (code == 401 || code == 403) {
                        markEndpointUnauthorizedIfSecondary(endpoint)
                    }
                    handleDisconnect(endpoint, webSocket)
                }
            },
        )
        sockets[endpoint] = ws
    }

    private fun markEndpointUnauthorizedIfSecondary(endpoint: LseWsEndpoint) {
        if (endpoint == LseWsEndpoint.CME) {
            // Standard LSE keys don't have CME L3 tier access; fall back cleanly to chicago-ws & data-ws
            unauthorizedEndpoints.add(endpoint)
        }
    }

    private fun handleMessage(
        endpoint: LseWsEndpoint,
        webSocket: WebSocket,
        apiKey: String,
        text: String,
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        try {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { emitTickFromObject(endpoint, it) }
                }
                return
            }

            val obj = JSONObject(trimmed)
            val type = obj.optString("type").ifBlank { obj.optString("op") }.lowercase()
            val status = obj.optString("status").lowercase()

            when {
                type == "welcome" || status == "welcome" -> {
                    if (endpoint != LseWsEndpoint.CME) {
                        sendStandardAuth(webSocket, apiKey)
                    }
                }

                type == "authenticated" || status == "authenticated" || type == "auth_ok" || status == "ok" && obj.has("authenticated") -> {
                    authenticatedEndpoints.add(endpoint)
                    _connectionState.value = WsConnectionState.AUTHENTICATED
                    startHeartbeat(endpoint, webSocket)
                    val toSub = desiredSymbols[endpoint].orEmpty()
                    sendMissingSubscriptions(endpoint, webSocket, toSub)
                }

                type == "error" || status == "error" -> {
                    val msg = obj.optString("message").ifBlank { obj.optString("error") }.lowercase()
                    if (msg.contains("auth") || msg.contains("key") || msg.contains("unauthor") || msg.contains("tier") || msg.contains("plan")) {
                        if (endpoint == LseWsEndpoint.CME) {
                            unauthorizedEndpoints.add(endpoint)
                        } else if (authenticatedEndpoints.isEmpty()) {
                            _connectionState.value = WsConnectionState.ERROR
                        }
                    }
                }

                type == "pong" || type == "heartbeat" || type == "subscribed" || status == "subscribed" -> Unit

                else -> {
                    // Check for wrapped batches (`events`, `ticks`, `data` array)
                    val batch = obj.optJSONArray("events")
                        ?: obj.optJSONArray("ticks")
                        ?: obj.optJSONArray("messages")
                        ?: obj.optJSONArray("data")
                    if (batch != null) {
                        val parentSym = extractSymbol(obj)
                        for (i in 0 until batch.length()) {
                            batch.optJSONObject(i)?.let { emitTickFromObject(endpoint, it, parentSym) }
                        }
                        return
                    }

                    // Check for nested tick object (`data`, `tick`, `trade`, `bbo`, `quote`)
                    val nested = obj.optJSONObject("data")
                        ?: obj.optJSONObject("tick")
                        ?: obj.optJSONObject("trade")
                        ?: obj.optJSONObject("bbo")
                        ?: obj.optJSONObject("quote")
                    if (nested != null) {
                        val parentSym = extractSymbol(obj)
                        emitTickFromObject(endpoint, nested, parentSym)
                    } else {
                        emitTickFromObject(endpoint, obj)
                    }
                }
            }
        } catch (_: Throwable) {
            // Ignore malformed non-JSON frames
        }
    }

    private fun emitTickFromObject(
        endpoint: LseWsEndpoint,
        obj: JSONObject,
        fallbackSymbol: String = "",
    ) {
        val sym = extractSymbol(obj).ifBlank { fallbackSymbol }
        if (sym.isEmpty()) return

        var bid = extractPositiveDouble(obj, "bid", "b", "bid_px", "bid_price", "best_bid", "bp")
        var ask = extractPositiveDouble(obj, "ask", "a", "ask_px", "ask_price", "best_ask", "ap")

        // Support CME L2/L3 orderbook snapshots/updates (`bids: [[px, qty]]` or `bids: [{"price":...}]`)
        if (bid == null) bid = extractTopOfBookPrice(obj.optJSONArray("bids"))
        if (ask == null) ask = extractTopOfBookPrice(obj.optJSONArray("asks"))

        val price = extractPositiveDouble(
            obj,
            "price",
            "p",
            "px",
            "last",
            "last_price",
            "trade_price",
            "close",
            "c",
            "mid",
        ) ?: when {
            bid != null && ask != null -> (bid + ask) * 0.5
            bid != null -> bid
            ask != null -> ask
            else -> null
        } ?: return

        val volume = extractPositiveDouble(obj, "volume", "v", "size", "qty", "quantity", "last_size") ?: 0.0
        val tsSec = parseRealtimeTimestamp(
            obj.opt("timestamp")
                ?: obj.opt("ts_ns")
                ?: obj.opt("ts")
                ?: obj.opt("time")
                ?: obj.opt("t")
                ?: obj.opt("transact_time")
                ?: obj.opt("event_time")
        ) ?: (System.currentTimeMillis() / 1000L)

        _ticks.tryEmit(
            RealtimeTick(
                symbol = sym,
                price = price,
                bid = bid,
                ask = ask,
                volume = volume,
                timestampSec = tsSec,
                sourceEndpoint = endpoint,
            )
        )
    }

    private fun extractSymbol(obj: JSONObject): String {
        val keys = arrayOf("symbol", "s", "sym", "instrument", "contract", "ticker", "security")
        for (k in keys) {
            val v = obj.optString(k).trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return ""
    }

    private fun extractTopOfBookPrice(levels: JSONArray?): Double? {
        if (levels == null || levels.length() == 0) return null
        val first = levels.opt(0) ?: return null
        return when (first) {
            is JSONArray -> {
                val p = first.optDouble(0, Double.NaN)
                if (p.isFinite() && p > 0.0) p else null
            }
            is JSONObject -> extractPositiveDouble(first, "price", "px", "p")
            else -> null
        }
    }

    private fun parseRealtimeTimestamp(raw: Any?): Long? {
        if (raw == null) return null
        if (raw is Number) {
            val v = raw.toLong()
            return when {
                v > 10_000_000_000_000_000L -> v / 1_000_000_000L // nanoseconds (CME Globex)
                v > 10_000_000_000_000L -> v / 1_000_000L // microseconds
                v > 10_000_000_000L -> v / 1_000L // milliseconds
                v > 1_000_000_000L -> v // seconds
                else -> null
            }
        }
        if (raw is String) {
            val trimmed = raw.trim()
            trimmed.toLongOrNull()?.let { return parseRealtimeTimestamp(it) }
            return LseMarketRepository.parseAnyTimestamp(trimmed)
        }
        return null
    }

    private fun sendStandardAuth(webSocket: WebSocket, apiKey: String) {
        val payload = JSONObject().apply {
            put("action", "auth")
            put("api_key", apiKey)
        }
        webSocket.send(payload.toString())
    }

    private fun sendMissingSubscriptions(
        endpoint: LseWsEndpoint,
        webSocket: WebSocket,
        symbols: Set<String>,
    ) {
        val already = subscribedByEndpoint.getOrPut(endpoint) { ConcurrentHashMap.newKeySet() }
        val toAdd = symbols.filter { already.add(it) }
        if (toAdd.isEmpty()) return

        if (endpoint == LseWsEndpoint.CME) {
            // Dedicated CME Globex stream uses `{"op": "subscribe", ...}`
            val symArr = JSONArray(toAdd)
            val channelsArr = JSONArray(listOf("trades", "bbo"))
            val opPayload = JSONObject().apply {
                put("op", "subscribe")
                put("symbols", symArr)
                put("channels", channelsArr)
            }
            webSocket.send(opPayload.toString())
        } else {
            // Standard LSE sockets (`chicago-ws`, `data-ws`, `london-ws`, `tsx-ws`)
            toAdd.forEach { sym ->
                val sub = JSONObject().apply {
                    put("action", "subscribe")
                    put("symbol", sym)
                }
                webSocket.send(sub.toString())
            }
        }
    }

    private fun startHeartbeat(endpoint: LseWsEndpoint, webSocket: WebSocket) {
        heartbeatJobs.remove(endpoint)?.cancel()
        heartbeatJobs[endpoint] = scope.launch {
            while (isActive && sockets[endpoint] === webSocket) {
                delay(25_000L)
                if (endpoint == LseWsEndpoint.CME) {
                    webSocket.send("""{"op":"ping"}""")
                } else {
                    webSocket.send("""{"action":"ping"}""")
                }
            }
        }
    }

    private fun handleDisconnect(endpoint: LseWsEndpoint, webSocket: WebSocket) {
        if (sockets[endpoint] !== webSocket) return
        sockets.remove(endpoint)
        authenticatedEndpoints.remove(endpoint)
        subscribedByEndpoint.remove(endpoint)
        heartbeatJobs.remove(endpoint)?.cancel()

        if (authenticatedEndpoints.isEmpty()) {
            _connectionState.value = if (activeApiKey.isNotEmpty()) {
                WsConnectionState.CONNECTING
            } else {
                WsConnectionState.DISCONNECTED
            }
        }

        // Auto-reconnect with backoff unless endpoint is unauthorized for this key
        val key = activeApiKey
        if (key.isNotEmpty() &&
            !unauthorizedEndpoints.contains(endpoint) &&
            !desiredSymbols[endpoint].isNullOrEmpty()
        ) {
            reconnectJobs.remove(endpoint)?.cancel()
            reconnectJobs[endpoint] = scope.launch {
                delay(4_000L)
                if (activeApiKey == key && sockets[endpoint] == null && !unauthorizedEndpoints.contains(endpoint)) {
                    openSocket(endpoint, key)
                }
            }
        }
    }

    fun disconnectAll(keepKey: Boolean = false) {
        if (!keepKey) {
            activeApiKey = ""
            unauthorizedEndpoints.clear()
        }
        heartbeatJobs.values.forEach { it.cancel() }
        heartbeatJobs.clear()
        reconnectJobs.values.forEach { it.cancel() }
        reconnectJobs.clear()
        sockets.values.forEach { it.close(1000, "Client closed") }
        sockets.clear()
        authenticatedEndpoints.clear()
        subscribedByEndpoint.clear()
        _connectionState.value = WsConnectionState.DISCONNECTED
    }

    fun destroy() {
        disconnectAll()
        scope.cancel()
    }

    private fun extractPositiveDouble(obj: JSONObject, vararg keys: String): Double? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val d = obj.optDouble(k, Double.NaN)
                if (d.isFinite() && d > 0.0) return d
                val s = obj.optString(k).toDoubleOrNull()
                if (s != null && s.isFinite() && s > 0.0) return s
            }
        }
        return null
    }
}
