package dev.clomie.octavo.core.code

import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item

internal actual fun TextContextMenuBuilderScope.addItem(
    key: Any,
    label: String,
    onClick: () -> Unit,
) = item(key, label) {
    onClick()
    close()
}
