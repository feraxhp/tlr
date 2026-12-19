package com.feraxhp.tlr.transit.remote

import io.ktor.client.HttpClient


internal expect fun createTransitHttpClient(): HttpClient
