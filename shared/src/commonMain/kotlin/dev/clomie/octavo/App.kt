package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.OctavoTheme

@Composable
fun App(modifier: Modifier = Modifier) {
    OctavoTheme {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.fillMaxSize().background(OctavoTheme.colors.background),
        ) {
            Logo(40.dp)
            Text(text = "Octavo", style = OctavoTheme.type.title.copy(fontSize = 28.sp, lineHeight = 34.sp))
        }
    }
}
