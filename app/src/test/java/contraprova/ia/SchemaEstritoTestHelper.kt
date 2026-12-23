package contraprova.ia

import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals

fun validarSchemaEstritoCompartilhado(element: JsonElement) {
    when (element) {
        is JsonObject -> {
            if (element["type"]?.jsonPrimitive?.contentOrNull == "object") {
                val props = element["properties"]!!.jsonObject
                assertEquals(false, element["additionalProperties"]!!.jsonPrimitive.boolean)
                assertEquals(
                    props.keys,
                    element["required"]!!
                        .jsonArray
                        .map {
                            it.jsonPrimitive.content
                        }.toSet(),
                )
            }
            element.values.forEach(::validarSchemaEstritoCompartilhado)
        }
        is JsonArray -> element.forEach(::validarSchemaEstritoCompartilhado)
        else -> Unit
    }
}
