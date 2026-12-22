package com.lightningkite.lskiteuistarter.app.sdk

import com.lightningkite.kiteui.reactive.PersistentProperty
import com.lightningkite.lightningserver.networking.BulkFetcher
import com.lightningkite.lightningserver.networking.ConnectivityFetcher
import com.lightningkite.reactive.core.Signal
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable


@Serializable
enum class ApiOption(val apiName: String, val http: String, val ws: String) {
    //    Production(" ", "https://", "wss://"),
//    Staging("Staging", "https://", "wss://"),
//    Dev("Dev", "https://", "wss://"),
    SameServer("Same Server", "/api", "/api"),
    // Through the Vite proxy, because the server scopes the session cookie to publicUrl's path.
    Local("Local", "http://localhost:8941/api", "ws://localhost:8941/api"),
    ;

    val baseFetcher
        get() = /*if (!debug) BulkFetcher(
            httpBulk = "$http/meta/bulk",
            wsMultiplex = "$ws?path=/multiplex",
            pingTime = 30.seconds,
        ) else */ConnectivityFetcher(
            http = http,
            ws = ws,
            pingTime = 30.seconds,
            webIncludeCredentials = true,
        )
    val api get() = LiveApi(baseFetcher)
    fun next(): ApiOption = ApiOption.entries[(ordinal + 1) % ApiOption.entries.size]
}

val selectedApi = PersistentProperty<ApiOption>("apiOption", getDefaultServerBackend())

/**
 * Test-only override for the active [Api]. When non-null, session resolution
 * ([currentSession]) uses this instead of the [selectedApi] backend.
 *
 * It's a reactive [Signal] so that changing it forces `currentSession` to recompute —
 * integration tests set a fresh in-process-server-backed `LiveApi` per test, and `currentSession`
 * must repoint at it. Integration tests set this to a `LiveApi` backed by an in-process Lightning
 * Server (via `TestRunnerFetcher`), so the real frontend talks to a real server without HTTP.
 * Always null in production.
 */
val apiOverride = Signal<Api?>(null)

expect fun getDefaultServerBackend(): ApiOption