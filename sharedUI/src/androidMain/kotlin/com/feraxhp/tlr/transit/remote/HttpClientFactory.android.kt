package com.feraxhp.tlr.transit.remote

import java.util.concurrent.TimeUnit

import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.HttpClient


internal actual fun createTransitHttpClient(): HttpClient {
    return HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(15, TimeUnit.SECONDS)
                readTimeout(30, TimeUnit.SECONDS)
                writeTimeout(15, TimeUnit.SECONDS)
            }
        }
    }
}
