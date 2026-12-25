package dev.clomie.octavo.core.post

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue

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

/** [sentTo] への文を送り終えたら、その書きかけの文を消して [onFinish] を呼ぶ */
@Composable
fun rememberWriting(
    sentTo: Recipient?,
    onFinish: () -> Unit,
): Writing {
    val to = rememberSaveable(stateSaver = RecipientSaver) { mutableStateOf<Recipient?>(null) }
    val drafts = rememberSaveableStateHolder()
    val writing = remember(to, drafts) { Writing(to, drafts) }
    val currentOnFinish by rememberUpdatedState(onFinish)
    LaunchedEffect(writing, sentTo) {
        if (sentTo == null) return@LaunchedEffect
        writing.finish(sentTo)
        currentOnFinish()
    }
    return writing
}

private const val WHOLE_KEY = "whole"

/** 端末に残せる形にした送り先。GitHub の ID と重ならない */
private val Recipient.key: String
    get() =
        when (this) {
            Recipient.Whole -> WHOLE_KEY
            is Recipient.Thread -> "thread:$id"
        }

private val RecipientSaver =
    Saver<Recipient?, String>(
        save = { it?.key },
        restore = { if (it == WHOLE_KEY) Recipient.Whole else Recipient.Thread(it.removePrefix("thread:")) },
    )
