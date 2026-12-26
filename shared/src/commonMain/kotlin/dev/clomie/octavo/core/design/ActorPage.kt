package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import dev.clomie.octavo.core.github.Actor

/** 押すと、[actor] のページを開く。bot のようにページが無ければ、押せるようにしない */
@Composable
fun Modifier.opensPage(actor: Actor): Modifier {
    val url = actor.url ?: return this
    val uriHandler = LocalUriHandler.current
    return clickable(onClickLabel = "${actor.name} のページを開く", role = Role.Button) { uriHandler.openUri(url) }
}
