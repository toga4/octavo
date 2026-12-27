package dev.clomie.octavo.feature.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Spinner
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.SignOutCause

@Composable
fun LoginRoute(
    viewModel: LoginViewModel,
    /** ログアウトした理由。利用者がログアウトしたか、初めてのログインなら null */
    cause: SignOutCause?,
    onCopy: (String) -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 押した操作に足りない権限を、足すために開いた */
    isAddingScopes: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LoginScreen(
        state = state,
        cause = cause,
        onOpen = {
            onCopy(it.userCode)
            onOpen(it.verificationUri)
        },
        onRetry = viewModel::start,
        onRestore = viewModel::restore,
        modifier = modifier,
        isAddingScopes = isAddingScopes,
    )
}

@Composable
fun LoginScreen(
    state: LoginUiState,
    cause: SignOutCause?,
    onOpen: (LoginUiState.Waiting) -> Unit,
    onRetry: () -> Unit,
    /** 端末に保存したログインを、もう一度読む */
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
    isAddingScopes: Boolean = false,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(
        verticalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterVertically),
        modifier = modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(40.dp)
            Text("Octavo", style = type.title.copy(fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em))
        }
        Reason(cause, onRestore, isAddingScopes)
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(colors.surface, CardShape)
                    .heightIn(min = 80.dp),
        ) {
            when (state) {
                LoginUiState.Requesting -> {
                    Spinner(description = "Getting a code", size = 22.dp)
                }

                is LoginUiState.Waiting -> {
                    Text(state.userCode, style = type.code(30.sp, FontWeight.SemiBold).copy(letterSpacing = 0.06.em))
                }

                is LoginUiState.Failed -> {
                    Text(state.reason, style = type.item, color = colors.removed)
                }
            }
        }
        when (state) {
            LoginUiState.Requesting -> {
                PillButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                    Text("Copy and open GitHub")
                }
            }

            is LoginUiState.Waiting -> {
                PillButton(onClick = { onOpen(state) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Copy and open GitHub")
                }
            }

            is LoginUiState.Failed -> {
                PillButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                    GlyphIcon(Glyph.Reload, contentDescription = null)
                    Text("Retry")
                }
            }
        }
    }
}

/** ログインを頼む理由。初めてのログインなら、何も見せない */
@Composable
private fun Reason(
    cause: SignOutCause?,
    onRestore: () -> Unit,
    isAddingScopes: Boolean,
) {
    when {
        isAddingScopes -> {
            Text("This action needs more access on GitHub", style = OctavoTheme.type.item)
        }

        cause == SignOutCause.Rejected -> {
            ErrorRow("GitHub revoked this sign-in", onRetry = null, Modifier.clip(CardShape))
        }

        cause == SignOutCause.Unreadable -> {
            ErrorRow("Can't read the saved sign-in", onRestore, Modifier.clip(CardShape))
        }
    }
}

private val CardShape = RoundedCornerShape(12.dp)
