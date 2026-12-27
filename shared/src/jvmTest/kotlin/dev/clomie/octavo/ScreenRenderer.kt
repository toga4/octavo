package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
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

/**
 * スマートフォンの大きさ (412 x 915 dp) で画面を描き、`build/screens/<name>.png` に書く。
 *
 * デザインと見比べるための画像で、見た目の合否は判定しない。ただし、幅が無くて見えない文字と、
 * 左端がほかの行とそろわない文字があれば失敗させる。
 */
fun renderScreen(
    name: String,
    darkTheme: Boolean = true,
    interact: Stage.() -> Unit = {},
    content: @Composable () -> Unit,
) = stage(darkTheme, content) {
    // 効果とアニメーションが落ち着くまで、時刻を進めて描き直す
    advance(SETTLE_MILLIS)
    interact()
    save(name)
    assertEquals(emptyList(), hiddenTexts(), "幅が無く、見えない文字")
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
) {
    private val millis get() = scheduler.currentTime

    /** 時刻を [duration] ミリ秒進める。途中のコマも描き、アニメーションと長押しなどの待ち時間を進める */
    fun advance(duration: Long) {
        val end = millis + duration
        while (millis < end) {
            scheduler.advanceTimeBy(minOf(FRAME_MILLIS, end - millis))
            scheduler.runCurrent()
            scene.render(millis * NANOS_PER_MILLI).close()
        }
    }

    /** 今の画面を描いて [block] に渡す。画像は、[block] を終えるときに解放する */
    fun <R> frame(block: (Image) -> R): R = scene.render(millis * NANOS_PER_MILLI).use(block)

    /**
     * 幅が 0 になり、見えない文字。
     *
     * 横に送れる並びの中で `weight` を使うなど、置く場所と大きさの決め方が合わないと起きる。
     */
    fun hiddenTexts(): List<String> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.hiddenTexts() }

    private fun SemanticsNode.hiddenTexts(): List<String> {
        val texts =
            config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text }
                .filter { it.isNotBlank() }
        return (if (size.width == 0) texts else emptyList()) + children.flatMap { it.hiddenTexts() }
    }

    /**
     * 画面の左端の近くで始まるのに、[ScreenEdge] とずれている文字とアイコン。
     *
     * 行の中で字下げしたものと、押せる広さを取ったボタンのアイコンは、ずれていても構わない。
     * [ScreenEdge] から大きく離れたものは字下げとみなし、ボタンの中は調べない。
     */
    fun misplacedTexts(): List<String> = scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.misplacedTexts() }

    private fun SemanticsNode.misplacedTexts(): List<String> {
        val isSmallButton = config.getOrNull(SemanticsProperties.Role) == Role.Button && size.width <= BUTTON * SCALE
        if (isSmallButton) return emptyList()
        val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        val isImage = config.getOrNull(SemanticsProperties.Role) == Role.Image
        val images = if (isImage) config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() else emptyList()
        val left = positionInRoot.x / SCALE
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

    /** [label] と読み上げるか、その文を見せるボタンを押し、動きが終わるまで待つ */
    fun tap(label: String) {
        val button =
            nodes().last { button ->
                SemanticsActions.OnClick in button.config &&
                    button.withChildren().any { label in it.labels() }
            }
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
    ) = scene.sendPointerEvent(type, Offset(x * SCALE, y * SCALE), timeMillis = millis, type = PointerType.Touch)

    fun save(name: String) {
        val png = frame { image -> checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { it.bytes } }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
fun stage(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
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
            Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) { content() }
        }
    }.use { Stage(it, scheduler).block() }
}

private fun onMainThread(block: () -> Unit) {
    try {
        SwingUtilities.invokeAndWait(block)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }
}

private const val WIDTH = 412

/** 押せる広さを取った、アイコンだけのボタンの幅 (dp) */
private const val BUTTON = 40

/** [ScreenEdge] との差がこれより小さければ、字下げではなく、ずれとみなす (dp) */
private const val NEAR = 3.5f
private const val HEIGHT = 915
private const val SCALE = 2
private const val DRAG_STEPS = 10
private const val SWIPE_X = 200f
private const val SETTLE_MILLIS = 960L
private const val PRESS_MILLIS = 32L
private const val MOTION_MILLIS = 480L
private const val FRAME_MILLIS = 16L
private const val NANOS_PER_MILLI = 1_000_000L
