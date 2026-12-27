package com.mrs.messmeal

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Supabase REST client — same backend and accounts as the web version.
 * The anon key is the public client key; PIN hashes are never readable
 * from the app (members table has no anon access, RPC functions verify).
 */
object Supabase {
    const val URL_BASE = "https://ujkrxcqvnxkxfnpwaydy.supabase.co"
    const val ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InVqa3J4Y3F2bnhreGZucHdheWR5Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Nzc5MjY5NTMsImV4cCI6MjA5MzUwMjk1M30.TFBezCSekTtgQ6AoKZ1VWJwf8RwHU2upAlu02N0Zs7o"

    class ApiException(message: String) : Exception(message)

    /** Must match the web app exactly: SHA-256 hex of "lowercase-trimmed-name:pin". */
    fun pinHash(name: String, pin: String): String {
        val text = name.trim().lowercase() + ":" + pin
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun request(method: String, path: String, body: JSONObject?): String {
        val conn = URL(URL_BASE + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("apikey", ANON_KEY)
            conn.setRequestProperty("Authorization", "Bearer $ANON_KEY")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""
            if (code !in 200..299) {
                throw ApiException(parseError(text, code))
            }
            return text
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("No connection. Check internet and try again.")
        } finally {
            conn.disconnect()
        }
    }

    private fun parseError(text: String, code: Int): String {
        return try {
            val obj = JSONObject(text)
            obj.optString("message").ifBlank { obj.optString("hint") }
                .ifBlank { "Server error ($code)" }
        } catch (e: Exception) {
            "Server error ($code)"
        }
    }

    /** Call a Postgres RPC function; returns raw JSON text ("null" when no row). */
    fun rpc(name: String, params: JSONObject = JSONObject()): String =
        request("POST", "/rest/v1/rpc/$name", params)

    fun rpcObject(name: String, params: JSONObject = JSONObject()): JSONObject? {
        val text = rpc(name, params).trim()
        if (text.isEmpty() || text == "null") return null
        return JSONObject(text)
    }

    fun rpcArray(name: String, params: JSONObject = JSONObject()): JSONArray {
        val text = rpc(name, params).trim()
        if (text.isEmpty() || text == "null") return JSONArray()
        return JSONArray(text)
    }

    /** GET a table with PostgREST filters, e.g. "meals?select=*&meal_date=eq.2026-12-27". */
    fun getArray(path: String): JSONArray {
        val text = request("GET", "/rest/v1/$path", null).trim()
        if (text.isEmpty() || text == "null") return JSONArray()
        return JSONArray(text)
    }
}
