package dev.clomie.octavo.core.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.github.EditableBody

/** 書いている文の送り先と、送り先ごとの書きかけの文 */
@Stable
class Writing internal constructor(
    to: MutableState<Recipient?>,
    private val drafts: SaveableStateHolder,
) {
    /** 入力欄を開いている送り先。閉じていれば null */
    var to by to
        private set

    fun start(to: Recipient) {
        this.to = to
    }

    /** 入力欄を閉じる。書きかけの文は、同じ送り先で開くまで残す */
    fun stop() {
        to = null
    }

    /** [to] への書きかけの文を消して、入力欄を閉じる */
    fun finish(to: Recipient) {
        drafts.removeState(to.key)
        if (this.to == to) stop()
    }

    /** [content] の中で `rememberSaveable` に残した内容を、[to] への書きかけとして残す */
    @Composable
    fun Draft(
        to: Recipient,
        content: @Composable () -> Unit,
    ) = drafts.SaveableStateProvider(to.key, content)
}

/** 開いている入力欄の大きさ。閉じていれば null。長い文を書き換えるときは、初めから広げる */
@Composable
fun Writing.rememberSize(): EditorSize? {
    val to = to ?: return null
    return key(to) { rememberEditorSize(isExpanded = to is Recipient.Source && to.body.kind.hasTitle) }
}

/**
 * [opened] を読み終えたら、その文を書き換える入力欄を開く。
 * [sentTo] への文を送り終えたら、その書きかけの文を消して [onFinish] を呼ぶ。
 */
@Composable
fun rememberWriting(
    opened: OpenedSource?,
    sentTo: Recipient?,
    onFinish: () -> Unit,
): Writing {
    val to = rememberSaveable(stateSaver = RecipientSaver) { mutableStateOf<Recipient?>(null) }
    val drafts = rememberSaveableStateHolder()
    val writing = remember(to, drafts) { Writing(to, drafts) }
    val currentOnFinish by rememberUpdatedState(onFinish)
    LaunchedEffect(writing, opened) {
        if (opened != null) writing.start(Recipient.Source(opened.body))
    }
    LaunchedEffect(writing, sentTo) {
        if (sentTo == null) return@LaunchedEffect
        writing.finish(sentTo)
        currentOnFinish()
    }
    return writing
}

private const val WHOLE_KEY = "whole"
private const val THREAD_KEY = "thread:"
private const val SOURCE_KEY = "source:"

/** 端末に残せる形にした送り先。GitHub の ID と重ならない */
private val Recipient.key: String
    get() =
        when (this) {
            Recipient.Whole -> WHOLE_KEY
            is Recipient.Thread -> "$THREAD_KEY$id"
            is Recipient.Source -> "$SOURCE_KEY${body.kind}:${body.id}"
        }

private val RecipientSaver =
    Saver<Recipient?, String>(
        save = { it?.key },
        restore = ::recipientOf,
    )

private fun recipientOf(key: String): Recipient {
    if (key == WHOLE_KEY) return Recipient.Whole
    if (!key.startsWith(SOURCE_KEY)) return Recipient.Thread(key.removePrefix(THREAD_KEY))
    val (kind, id) = key.removePrefix(SOURCE_KEY).split(':', limit = 2)
    return Recipient.Source(EditableBody(EditableBody.Kind.valueOf(kind), id))
}
