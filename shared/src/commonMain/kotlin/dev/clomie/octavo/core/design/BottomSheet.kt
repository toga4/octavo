package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp

/** 今の画面に重ねて、下から開く画面 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = rememberWindowScale()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        shape = remember(scale) { scale.shape(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)) },
        containerColor = OctavoTheme.colors.raised,
        contentColor = OctavoTheme.colors.text,
        dragHandle = null,
    ) { scale.Content { content() } }
}
