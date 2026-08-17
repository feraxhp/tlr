package com.feraxhp.tlr.navigation.serializers

import androidx.compose.ui.geometry.Offset
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.*

object OffsetSerializer : KSerializer<Offset> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Offset") {
        element<Float>("x")
        element<Float>("y")
    }

    override fun serialize(encoder: Encoder, value: Offset) {
        val composite = encoder.beginStructure(descriptor)
        composite.encodeFloatElement(descriptor, 0, value.x)
        composite.encodeFloatElement(descriptor, 1, value.y)
        composite.endStructure(descriptor)
    }

    override fun deserialize(decoder: Decoder): Offset {
        val composite = decoder.beginStructure(descriptor)
        var x = 0f
        var y = 0f
        while (true) {
            when (val index = composite.decodeElementIndex(descriptor)) {
                0 -> x = composite.decodeFloatElement(descriptor, 0)
                1 -> y = composite.decodeFloatElement(descriptor, 1)
                CompositeDecoder.DECODE_DONE -> break
                else -> error("Unknown index $index")
            }
        }
        composite.endStructure(descriptor)
        return Offset(x, y)
    }
}