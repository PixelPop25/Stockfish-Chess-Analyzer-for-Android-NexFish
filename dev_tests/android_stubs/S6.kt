package org.json
class JSONObject(s: String = "") {
    fun optBoolean(k: String, d: Boolean): Boolean = d
    fun optString(k: String, d: String): String = d
    fun optDouble(k: String, d: Double): Double = d
    fun optInt(k: String, d: Int): Int = d
    fun isNull(k: String): Boolean = true
    fun optJSONArray(k: String): JSONArray? = null
    fun put(k: String, v: Any?): JSONObject = this
}
class JSONArray { fun length(): Int = 0; fun optString(i: Int): String = "" }
