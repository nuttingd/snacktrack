package dev.nutting.snacktrack.data.remote.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Deserializes a JSON value to Int?, tolerating string-wrapped numbers and unit suffixes. */
object LenientIntSerializer : KSerializer<Int?> {
    override val descriptor = PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int? {
        val json = decoder as? JsonDecoder ?: return decoder.decodeInt()
        val element = json.decodeJsonElement() as? JsonPrimitive ?: return null
        if (element.isString) {
            return element.content.replace(Regex("[^\\d.-]"), "").toIntOrNull()
        }
        return element.intOrNull ?: element.doubleOrNull?.toInt()
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Int?) {
        if (value != null) encoder.encodeInt(value) else encoder.encodeNull()
    }
}

/** Deserializes a JSON value to Double?, tolerating string-wrapped numbers and unit suffixes. */
object LenientDoubleSerializer : KSerializer<Double?> {
    override val descriptor = PrimitiveSerialDescriptor("LenientDouble", PrimitiveKind.DOUBLE)

    override fun deserialize(decoder: Decoder): Double? {
        val json = decoder as? JsonDecoder ?: return decoder.decodeDouble()
        val element = json.decodeJsonElement() as? JsonPrimitive ?: return null
        if (element.isString) {
            return element.content.replace(Regex("[^\\d.-]"), "").toDoubleOrNull()
        }
        return element.doubleOrNull
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Double?) {
        if (value != null) encoder.encodeDouble(value) else encoder.encodeNull()
    }
}

@Serializable
data class NutritionExtraction(
    val productName: String? = null,
    val servingSize: String? = null,
    @Serializable(with = LenientIntSerializer::class)
    val calories: Int? = null,
    @Serializable(with = LenientDoubleSerializer::class)
    val proteinGrams: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class)
    val carbsGrams: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class)
    val fatGrams: Double? = null,
)
