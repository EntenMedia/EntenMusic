/*
 * EntenMusic
 * Copyright (C) 2026 EntenMusic contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package de.entenmusic

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.provider.HttpClientFactory
import me.knighthat.kreate3.provider.networkProxy
import me.knighthat.kreate3.provider.proxy
import okhttp3.OkHttpClient
import org.koin.dsl.module
import java.util.concurrent.TimeUnit

/** Seconds between the pings of an HTTP/2 connection. */
private const val PING_INTERVAL_SECONDS = 45L

/**
 * Networking shared by the whole app, the same layout the taken over provider module expects:
 *
 * - [OkHttpClient]: the one client, so connections and threads are pooled
 * - [Json]: the one configuration for reading and writing JSON
 * - [HttpClientFactory]: Ktor on top of an [OkHttpClient]
 * - [HttpClient]: the factory's client, going through the proxy of the app's settings
 *
 * Timeouts and retries come from [Preferences] when the clients are built, a change applies from
 * the next launch, see [AppRestart].
 */
val networkModule = module {
    single {
        OkHttpClient.Builder()
            // The home page asks several things of the same host at once, five at a time held some back
            .dispatcher(okhttp3.Dispatcher().apply { maxRequestsPerHost = 10 })
            .connectTimeout(
                AppRestart.readOnce(Preferences.NETWORK_CONNECT_TIMEOUT).toLong(),
                TimeUnit.SECONDS
            )
            .readTimeout(
                AppRestart.readOnce(Preferences.NETWORK_READ_TIMEOUT).toLong(),
                TimeUnit.SECONDS
            )
            .pingInterval(PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    single {
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }

    single {
        val json = get<Json>()
        HttpClientFactory { okHttp ->
            HttpClient(OkHttp) {
                engine { preconfigured = okHttp }

                install(ContentNegotiation) { json(json) }

                install(HttpRequestRetry) {
                    retryOnServerErrors(AppRestart.readOnce(Preferences.NETWORK_MAX_RETRIES))
                    exponentialDelay()
                }

                // In offline mode no request leaves the app, whoever asks
                install(io.ktor.client.plugins.api.createClientPlugin("OfflineMode") {
                    onRequest { _, _ ->
                        if (Preferences.OFFLINE_MODE.value) throw java.io.IOException("Offline-Modus ist an")
                    }
                })

                install(Logging) { appLogging(debug = BuildConfig.DEBUG) }
            }
        }
    }

    single {
        val okHttp = get<OkHttpClient>().newBuilder().proxy("network", ::networkProxy).build()
        get<HttpClientFactory>().create(okHttp)
    }
}
