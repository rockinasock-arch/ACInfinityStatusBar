package com.example.acinfinitystatusbar

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.exp

data class ControllerTelemetry(
    val id: String,
    val name: String,
    val type: Int,
    val tempC: Double,
    val rh: Double,
    val vpd: Double
)
object AcInfinityApi {

    private fun apiPost(path: String, body: String, tk: String? = null): String {
        val url = URL("http", listOf("www", "acinfinityserver", "com").joinToString("."), path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("User-Agent", "ACInfinity/1.9.7 (Android)")
            if (tk != null) {
                setRequestProperty("token", tk)
                setRequestProperty("phoneType", "1")
                setRequestProperty("appVersion", "1.9.7")
            }
        }
        conn.outputStream.use { it.write(body.toByteArray()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return stream.bufferedReader().readText().trim()
    }
