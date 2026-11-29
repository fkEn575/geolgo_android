package com.gelgo.app.infra

import com.gelgo.app.domain.FamilyState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** 가족 상태 ↔ JSON(기기 안 저장) / Firestore 맵 변환 */
object JsonCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun toJson(s: FamilyState): String = json.encodeToString(FamilyState.serializer(), s)
    fun fromJson(text: String): FamilyState = json.decodeFromString(FamilyState.serializer(), text)

    @Suppress("UNCHECKED_CAST")
    fun toFirestore(s: FamilyState): Map<String, Any?> =
        toPlain(json.encodeToJsonElement(FamilyState.serializer(), s)) as Map<String, Any?>

    fun fromFirestore(map: Map<String, Any?>): FamilyState =
        json.decodeFromJsonElement(FamilyState.serializer(), fromPlain(map))

    private fun toPlain(e: JsonElement): Any? = when (e) {
        is JsonNull -> null
        is JsonObject -> e.mapValues { (_, v) -> toPlain(v) }
        is JsonArray -> e.map { toPlain(it) }
        is JsonPrimitive -> when {
            e.isString -> e.content
            e.booleanOrNull != null -> e.booleanOrNull
            e.content.any { it == '.' || it == 'e' || it == 'E' } -> e.content.toDouble()
            else -> e.content.toLong()
        }
    }

    private fun fromPlain(v: Any?): JsonElement = when (v) {
        null -> JsonNull
        is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to fromPlain(x) })
        is List<*> -> JsonArray(v.map { fromPlain(it) })
        is String -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        else -> JsonPrimitive(v.toString())
    }
}
