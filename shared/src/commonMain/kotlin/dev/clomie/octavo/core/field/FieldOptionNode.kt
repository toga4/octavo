package dev.clomie.octavo.core.field

import dev.clomie.octavo.core.label.LabelColor
import kotlinx.serialization.Serializable

@Serializable
class FieldOptionNode(
    private val id: String,
    private val name: String,
    private val color: String,
    private val description: String? = null,
) {
    fun toOption() = FieldOption(id, name, LabelColor.named(color), description?.ifBlank { null })

    companion object {
        const val FIELDS = "id name color description"
    }
}
