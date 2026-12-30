package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Scaled
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.settings.DisplaySize
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.lang.reflect.InvocationTargetException
import javax.swing.SwingUtilities
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * スマートフォンの大きさ (412 x 915 dp) で画面を描き、`build/screens/<name>.png` に書く。
 *
 * デザインと見比べるための画像で、見た目の合否は判定しない。ただし、読めない文字と、左端がほかの行とそろわない文字があれば失敗させる。
 *
 * 設定で一番大きくした画面も `build/screens/large` に描き、同じことを確かめる。
 * [interact] が位置を指定して画面に触るときは、位置が大きさによって変わるため、一番大きい画面では操作する前を描く。
 */
fun renderScreen(
    name: String,
    darkTheme: Boolean = true,
    interact: Stage.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    stage(darkTheme, content) {
        // 効果とアニメーションが落ち着くまで、時刻を進めて描き直す
        advance(SETTLE_MILLIS)
        interact()
        save(name)
        assertReadable()
    }
    if (!renderLarge(name, darkTheme, interact, content)) {
        val _ = renderLarge(name, darkTheme, interact = {}, content)
    }
}

/** 一番大きい画面を描く。[interact] が位置を指定して触ろうとしたら、描かずに false を返す */
private fun renderLarge(
    name: String,
    darkTheme: Boolean,
    interact: Stage.() -> Unit,
    content: @Composable () -> Unit,
): Boolean {
    var isDone = false
    stage(darkTheme, content, DisplaySize.Large) {
        advance(SETTLE_MILLIS)
        isDone =
            try {
                interact()
                true
            } catch (_: PositionedTouch) {
                false
            }
        if (isDone) {
            save("large/$name")
            assertReadable()
        }
    }
    return isDone
}

/** 一番大きい画面で、位置を指定して触ろうとした */
private class PositionedTouch : Exception()

private fun Stage.assertReadable() {
    assertEquals(emptyList(), unreadableTexts(), "狭くて読めない文字")
    assertEquals(emptyList(), misplacedTexts(), "左端が ScreenEdge とずれている文字とアイコン")
}

/**
 * 時刻を自分で進めながら画面を描く場。画面の遷移の途中や、指で操作した後の画面を描くときに使う。
 *
 * 画像はヒープの外のメモリを使い、GC が動くまで残るため、使い終えたらすぐに解放する。
 * 画面の遷移は、Android のメインスレッドと同じく、Swing のイベントスレッドでだけ状態を変えられるため、[block] はそのスレッドで動く。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Stage internal constructor(
    private val scene: ImageComposeScene,
    private val scheduler: TestCoroutineScheduler,
    size: DisplaySize,
) {
    private val pixels = SCALE * size.scale
    private val isLarge = size != DisplaySize.Small
    private val millis get() = scheduler.currentTime

    /**
     * 時刻を [duration] ミリ秒進める。途中のコマも描き、アニメーションと長押しなどの待ち時間を進める。
     *
     * ほとんどのコマでは何も変わらない。描くのに時間がかかるため、変わったコマだけを描く。
     */
    fun advance(duration: Long) {
        val end = millis + duration
        while (millis < end) {
            scheduler.advanceTimeBy(minOf(FRAME_MILLIS, end - millis))
            scheduler.runCurrent()
            // 操作で変えた状態を、描き直すかどうかの判定に含める
            Snapshot.sendApplyNotifications()
            if (scene.hasInvalidations()) scene.render(millis * NANOS_PER_MILLI).close()
        }
    }

    /** 今の画面を描いて [block] に渡す。画像は、[block] を終えるときに解放する */
    fun <R> frame(block: (Image) -> R): R = scene.render(millis * NANOS_PER_MILLI).use(block)

    /**
     * 狭くて読めない文字。
     *
     * 横に送れる並びの中で `weight` を使うなど、置く場所と大きさの決め方が合わないと起きる。
     * 並びに収まらず、部品がわざと置かなかったものは調べない。
     */
    fun unreadableTexts(): List<String> =
        nodes().filter { it.layoutInfo.isPlaced }.flatMap { node ->
            val texts =
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text }
            val reason = if (node.size.width == 0) "見えない" else node.textLayout()?.unreadableReason()
            if (reason == null) emptyList() else texts.filter { it.isNotBlank() }.map { "$it ($reason)" }
        }

    private fun SemanticsNode.textLayout(): TextLayoutResult? {
        val layouts = mutableListOf<TextLayoutResult>()
        val _ = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.singleOrNull()
    }

    private fun TextLayoutResult.unreadableReason(): String? {
        val text = layoutInput.text.text
        val isCut = isLineEllipsized(lineCount - 1)
        return when {
            isCut && getLineEnd(0, visibleEnd = true) == 0 -> "見えない"

            // 「1234」を「1…」と省くと、違う数に見える
            isCut && text.matches(NUMBER) -> "数の途中で省いた"

            // 折り返さない指定のあるコードの見本は、わざと切っている
            !isCut && layoutInput.softWrap && getLineRight(0) - getLineLeft(0) > size.width + 1 -> "端が切れた"

            // 数式は、元の式と違う幅で描くため、折れる場所を調べない
            layoutInput.placeholders.isEmpty() &&
                (0 until lineCount - 1).any { text.isInsideShortWord(getLineEnd(it)) } -> "単語の途中で折れた"

            else -> null
        }
    }

    /** [offset] が、1 行に収まるはずの短い単語の途中にある */
    private fun String.isInsideShortWord(offset: Int): Boolean =
        WORD.findAll(this).any { offset in it.range.first + 1..it.range.last && it.value.length <= SHORT_WORD }

    /**
     * 画面の左端の近くで始まるのに、[ScreenEdge] とずれている文字とアイコン。
     *
     * 行の中で字下げしたものと、押せる広さを取ったボタンのアイコンは、ずれていても構わない。
     * [ScreenEdge] から大きく離れたものは字下げとみなし、ボタンの中は調べない。
     */
    fun misplacedTexts(): List<String> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.misplacedTexts() }

    private fun SemanticsNode.misplacedTexts(): List<String> {
        val isSmallButton = config.getOrNull(SemanticsProperties.Role) == Role.Button && size.width <= BUTTON * pixels
        if (isSmallButton) return emptyList()
        val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        val isImage = config.getOrNull(SemanticsProperties.Role) == Role.Image
        val images = if (isImage) config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() else emptyList()
        val left = positionInRoot.x / pixels
        val isMisplaced = left in ScreenEdge.value - NEAR..ScreenEdge.value + NEAR && left != ScreenEdge.value
        // 1 文字は、画像の無いアバターの頭文字である
        val own = if (isMisplaced) (texts + images).filter { it.length > 1 }.map { "$it ($left)" } else emptyList()
        return own + children.flatMap { it.misplacedTexts() }
    }

    /** 画面の [x] と [y] (幅と高さに対する割合) にある点の色 (ARGB) */
    fun colorAt(
        x: Float,
        y: Float,
    ): Int =
        frame { image ->
            Bitmap.makeFromImage(image).use { it.getColor((x * image.width).toInt(), (y * image.height).toInt()) }
        }

    /** 画面の高さの [y] (割合) にある横一列の色 (ARGB)。左から右へ並ぶ */
    fun row(y: Float): List<Int> =
        frame { image ->
            Bitmap.makeFromImage(image).use { bitmap ->
                List(image.width) { bitmap.getColor(it, (y * image.height).toInt()) }
            }
        }

    /** 指を [x] と [y] (dp) に置く */
    fun down(
        x: Float,
        y: Float,
    ) = touch(PointerEventType.Press, x, y)

    /** 置いた指を [x] と [y] (dp) へ動かす */
    fun move(
        x: Float,
        y: Float,
    ) = touch(PointerEventType.Move, x, y)

    /** 指を [x] と [y] (dp) で離す */
    fun up(
        x: Float,
        y: Float,
    ) = touch(PointerEventType.Release, x, y)

    /** [x] と [y] (dp) を押して離し、動きが終わるまで待つ */
    fun press(
        x: Float,
        y: Float,
    ) {
        down(x, y)
        advance(PRESS_MILLIS)
        up(x, y)
        advance(MOTION_MILLIS)
    }

    /**
     * [label] と読み上げるか、その文を見せるボタンを押し、動きが終わるまで待つ。
     *
     * 同じ名前のボタンがあれば最後のものを、[isFirst] なら最初のものを押す。
     */
    fun tap(
        label: String,
        isFirst: Boolean = false,
    ) {
        val matches = nodes().filter { SemanticsActions.OnClick in it.config && it.hasLabel(label) }
        // ボタンのある行も押せるときは、行ではなく、中のボタンを押す
        val buttons =
            matches.filter { outer ->
                outer.withChildren().none { inner -> inner.id != outer.id && matches.any { it.id == inner.id } }
            }
        val button = if (isFirst) buttons.first() else buttons.last()
        val isDone = button.config[SemanticsActions.OnClick].action?.invoke()
        assertEquals(true, isDone, label)
        advance(MOTION_MILLIS)
    }

    /** 画面にある入力欄に [text] と書き、動きが終わるまで待つ */
    fun type(text: String) {
        val field = nodes().single { SemanticsActions.SetText in it.config }
        val isDone = field.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
        assertEquals(true, isDone, text)
        advance(MOTION_MILLIS)
    }

    private fun nodes(): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.withChildren() }

    private fun SemanticsNode.labels(): List<String> =
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun SemanticsNode.hasLabel(label: String) = withChildren().any { label in it.labels() }

    private fun SemanticsNode.withChildren(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.withChildren() }

    /** 高さ [y] (dp) で、[fromX] から [toX] (dp) まで、指を離さずに引く */
    fun drag(
        fromX: Float,
        toX: Float,
        y: Float,
    ) {
        down(fromX, y)
        for (step in 1..DRAG_STEPS) {
            advance(FRAME_MILLIS)
            move(fromX + (toX - fromX) * step / DRAG_STEPS, y)
        }
        advance(FRAME_MILLIS)
    }

    /** [fromY] から [toY] (dp) まで縦に送る。離す前に止めて、勢いで送り続けないようにする */
    fun swipe(
        fromY: Float,
        toY: Float,
    ) {
        down(SWIPE_X, fromY)
        for (step in 1..DRAG_STEPS) {
            advance(FRAME_MILLIS)
            move(SWIPE_X, fromY + (toY - fromY) * step / DRAG_STEPS)
        }
        advance(MOTION_MILLIS)
        move(SWIPE_X, toY)
        up(SWIPE_X, toY)
        advance(MOTION_MILLIS)
    }

    private fun touch(
        type: PointerEventType,
        x: Float,
        y: Float,
    ) {
        if (isLarge) throw PositionedTouch()
        scene.sendPointerEvent(type, Offset(x * pixels, y * pixels), timeMillis = millis, type = PointerType.Touch)
    }

    fun save(name: String) {
        // 圧縮を弱くすると、画像が少し大きくなる代わりに、速く書ける
        val png =
            frame { image ->
                checkNotNull(image.encodeToData(EncodedImageFormat.PNG, pngCompressionLevel = 3)).use { it.bytes }
            }
        val file = File("build/screens/$name.png")
        val _ = file.parentFile.mkdirs()
        file.writeBytes(png)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
fun stage(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
    size: DisplaySize = DisplaySize.Small,
    block: Stage.() -> Unit,
) = onMainThread {
    // 長押しなどの待ち時間も、描く時刻と同じ仮想の時計で数える
    val scheduler = TestCoroutineScheduler()
    ImageComposeScene(
        width = WIDTH * SCALE,
        height = HEIGHT * SCALE,
        density = Density(SCALE.toFloat()),
        coroutineContext = UnconfinedTestDispatcher(scheduler),
    ) {
        OctavoTheme(darkTheme = darkTheme) {
            Scaled(size.scale) {
                Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) { content() }
            }
        }
    }.use { Stage(it, scheduler, size).block() }
    freeMemory()
}

/** このプロセスで描いた画面の数。[stage] は、いつも同じスレッドで数える */
private var stageCount = 0

/**
 * 描画に使った、ヒープの外のメモリを解放する。
 *
 * このメモリは、GC が動くまで残る。ヒープは空いていて GC が動かないため、促さないと、CI のマシンのメモリを使い切る。
 * 使い切ると、マシンが止まってログも残らない。その前に失敗させる。
 * GC に任せると足りなくなるため、明示して呼ぶ。
 */
@Suppress("ExplicitGarbageCollectionCall")
private fun freeMemory() {
    stageCount++
    if (stageCount % STAGES_PER_GC != 0) return
    System.gc()
    // Linux だけにある
    val status = File("/proc/self/status").takeIf { it.exists() } ?: return
    val used =
        status
            .readLines()
            .first { it.startsWith("VmRSS:") }
            .filter { it.isDigit() }
            .toLong() / KILO
    // CI は、テストの出力を成果物の profile に置く
    println("画面を $stageCount 枚描いた後のメモリ: $used MB")
    assertTrue(used < MAX_MEGABYTES, "画面を描くテストが、メモリを $used MB 使っている")
}

private fun onMainThread(block: () -> Unit) {
    try {
        SwingUtilities.invokeAndWait(block)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }
}

private const val WIDTH = 412
private const val STAGES_PER_GC = 8
private const val KILO = 1024

/** 1 つのプロセスが使ってよいメモリ。テストは、いくつかのプロセスで同時に動く */
private const val MAX_MEGABYTES = 3 * KILO

/** 押せる広さを取った、アイコンだけのボタンの幅 (dp) */
private const val BUTTON = 40

/** [ScreenEdge] との差がこれより小さければ、字下げではなく、ずれとみなす (dp) */
private const val NEAR = 3.5f
private const val HEIGHT = 915
private const val SCALE = 2

/** 省くと違う値に見える、数・時間・割合 */
private val NUMBER = Regex("""[+\-#]?[0-9][0-9.,:/+%k]*""")
private val WORD = Regex("[A-Za-z0-9]+")
private const val SHORT_WORD = 12
private const val DRAG_STEPS = 10
private const val SWIPE_X = 200f
private const val SETTLE_MILLIS = 960L
private const val PRESS_MILLIS = 32L
private const val MOTION_MILLIS = 480L
private const val FRAME_MILLIS = 16L
private const val NANOS_PER_MILLI = 1_000_000L
