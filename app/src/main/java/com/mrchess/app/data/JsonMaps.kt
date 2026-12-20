package com.mrchess.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Plain Map/List trees (the shape Firestore uses) to and from JSON for the local cache. */
object JsonMaps {
    fun encode(m: Map<String, Any?>): String = toJson(m).toString()

    fun decode(s: String?): Map<String, Any?>? = s?.let { runCatching { fromObject(JSONObject(it)) }.getOrNull() }

    private fun toJson(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), toJson(x)) } }
        is Iterable<*> -> JSONArray().also { a -> v.forEach { a.put(toJson(it)) } }
        is Array<*> -> JSONArray().also { a -> v.forEach { a.put(toJson(it)) } }
        is Pair<*, *> -> JSONArray().also { a -> a.put(toJson(v.first)); a.put(toJson(v.second)) }
        is Boolean, is String -> v
        is Int, is Long -> (v as Number).toLong()
        is Number -> v.toDouble()
        else -> v.toString()
    }

    private fun fromObject(o: JSONObject): Map<String, Any?> = o.keys().asSequence().associateWith { k -> fromAny(o.get(k)) }

    private fun fromAny(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> fromObject(v)
        is JSONArray -> (0 until v.length()).map { fromAny(v.get(it)) }
        is Int -> v.toLong()
        else -> v
    }
}
