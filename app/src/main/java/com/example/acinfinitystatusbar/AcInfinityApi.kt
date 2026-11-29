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
    fun login(email: String, pass: String): Result<String> {
        return try {
            val trimmedPass = if (pass.length > 25) pass.substring(0, 25) else pass
            val encodedEmail = URLEncoder.encode(email, "UTF-8")
            val encodedPass = URLEncoder.encode(trimmedPass, "UTF-8")
            val body = "appEmail=$encodedEmail&appPasswordl=$encodedPass"
            val res = JSONObject(apiPost("/api/user/appUserLogin", body))

            if (res.optInt("code") == 200) {
                val token = res.getJSONObject("data").getString("appId")
                Result.success(token)
            } else {
                Result.failure(Exception("API ${res.optInt("code")}: ${res.optString("msg")}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    fun fetchControllers(token: String): Result<List<ControllerTelemetry>> {
        return try {
            val body = "userId=${URLEncoder.encode(token, "UTF-8")}"
            val res = JSONObject(apiPost("/api/user/devInfoListAll", body, token))
            if (res.optInt("code") != 200) return Result.failure(Exception("Auth expired"))

            val arr = res.getJSONArray("data")
            val list = mutableListOf<ControllerTelemetry>()
            for (i in 0 until arr.length()) {
                val d = arr.getJSONObject(i)
                val info = d.optJSONObject("deviceInfo") ?: d
                val devType = d.optInt("devType", 11)
                var temp = info.optDouble("temperature", 2200.0) / 100.0
                var rh = info.optDouble("humidity", 5500.0) / 100.0
                var vpd = info.optDouble("vpdnums", 100.0) / 100.0
                info.optJSONArray("sensors")?.let { sArr ->
                    var hasVpd = false
                    for (s in 0 until sArr.length()) {
                        val so = sArr.getJSONObject(s)
                        val sv = so.optDouble("sensorData", 0.0) / 100.0
                        when (so.optInt("sensorType")) {
                            1 -> if (sv > 0) temp = sv
                            2 -> if (sv > 0) rh = sv
                            3 -> if (sv > 0) { vpd = sv; hasVpd = true }
                        }
                    }
                    if (devType == 20 && !hasVpd) {
                        vpd = (0.61078 * exp((17.27 * temp) / (temp + 237.3))) * (1.0 - rh / 100.0)
                    }
                }
                list.add(ControllerTelemetry(d.optString("devId", "$i"), d.optString("devName", "Controller"), devType, temp, rh, vpd))
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
