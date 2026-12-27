package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import dev.clomie.octavo.core.github.Actor

/** 押すと、[actor] のページを開く。bot のようにページが無ければ、押せるようにしない */
@Composable
fun Modifier.opensPage(actor: Actor): Modifier = if (actor.hasPage) opensPage(actor.name) else this

/** 押すと、利用者か organization の [login] のページを開く */
@Composable
fun Modifier.opensPage(login: String): Modifier {
    val uriHandler = LocalUriHandler.current
    return clickable(onClickLabel = "Open $login's profile", role = Role.Button) {
        uriHandler.openUri("https://github.com/$login")
    }
}
