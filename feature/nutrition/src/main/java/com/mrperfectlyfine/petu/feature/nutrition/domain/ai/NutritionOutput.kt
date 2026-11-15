package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*

/** AI wire keys are ASCII identifiers; stored and displayed nutrient names stay canonical. */
internal object NutritionOutput {
    val namesByKey = Nutrients.allNutrients.associateBy { name -> name.filter(Char::isLetterOrDigit) }

    fun amountsSchema(): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            namesByKey.keys.forEach { key ->
                putJsonObject(key) { put("type", "number"); put("minimum", 0) }
            }
        }
        putJsonArray("required") { namesByKey.keys.forEach { add(it) } }
        put("additionalProperties", false)
    }

    fun <T : Any> serializer(delegate: KSerializer<T>, field: String): KSerializer<T> =
        object : JsonTransformingSerializer<T>(delegate) {
            override fun transformDeserialize(element: JsonElement): JsonElement {
                val root = element as? JsonObject ?: throw SerializationException("Expected nutrition object")
                val amounts = root[field] as? JsonObject ?: throw SerializationException("Expected nutrient amounts")
                if (amounts.keys != namesByKey.keys) throw SerializationException("Incomplete nutrient amounts")
                val rows = namesByKey.map { (key, name) ->
                    val amount = amounts[key] as? JsonPrimitive
                        ?: throw SerializationException("Expected numeric amount")
                    val number = amount.takeUnless { it.isString }?.doubleOrNull
                        ?: throw SerializationException("Expected numeric amount")
                    if (!number.isFinite() || number < 0) throw SerializationException("Invalid nutrient amount")
                    buildJsonObject {
                        put("name", name); put("amount", amount)
                        put("unit", Nutrients.defaultUnits.getValue(name))
                    }
                }
                return JsonObject(root + (field to JsonArray(rows)))
            }

            override fun transformSerialize(element: JsonElement): JsonElement {
                val root = element.jsonObject
                val rows = root.getValue(field).jsonArray.associate { row ->
                    val item = row.jsonObject
                    item.getValue("name").jsonPrimitive.content to item.getValue("amount")
                }
                return JsonObject(root + (field to JsonObject(namesByKey.mapValues { (_, name) ->
                    rows[name] ?: throw SerializationException("Missing nutrient amount")
                })))
            }
        }
}
