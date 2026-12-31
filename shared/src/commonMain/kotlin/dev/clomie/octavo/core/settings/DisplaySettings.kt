package dev.clomie.octavo.core.settings

import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.TimePattern
import kotlinx.serialization.Serializable

/** 画面の見せ方の設定 */
@Serializable
data class DisplaySettings(
    /** 差分を開いたときの、長い行の見せ方 */
    val lineDisplay: LineDisplay = LineDisplay.Wrap,
    /** コードの文字の大きさ (sp) */
    val codeSize: Int = 11,
    /** 差分の中に、PR の会話を見せる */
    val showsTalks: Boolean = true,
    /** 差分の、空白だけの変更を隠す。最後に選んだ見せ方を、次に開いた差分でも使う */
    val hidesWhitespace: Boolean = false,
    /** 差分のファイルを、ディレクトリのツリーで見せる。最後に選んだ見せ方を、次に開いた差分でも使う */
    val showsFileTree: Boolean = true,
    /** Actions のログの、長い行の見せ方。最後に選んだものを、次に開いたログでも使う */
    val logDisplay: LineDisplay = LineDisplay.Wrap,
    /** リポジトリのファイルの、長い行の見せ方。最後に選んだものを、次に開いたファイルでも使う */
    val fileDisplay: LineDisplay = LineDisplay.Wrap,
    /** Actions の実行のジョブを、流れ図で見せる。最後に選んだ見せ方を、次に開いた実行でも使う */
    val showsJobGraph: Boolean = false,
    /** PR と Issue のコメントと出来事の並び順。最後に選んだ順を、次に開いた PR と Issue でも使う */
    val activityOrder: ActivityOrder = ActivityOrder.NewestFirst,
    /** コードの配色 */
    val codeThemes: CodeThemes = CodeThemes(),
    /** アプリの配色 */
    val theme: AppTheme = AppTheme.System,
    /** 画面全体の大きさ */
    val size: DisplaySize = DisplaySize.Small,
    /** 日付の書式 */
    val datePattern: DatePattern = DatePattern.Default,
    /** 時刻の書式 */
    val timePattern: TimePattern = TimePattern.Default,
) {
    fun withCodeSize(size: Int) = copy(codeSize = size.coerceIn(CodeSizes))

    companion object {
        val CodeSizes = 9..14
    }
}

/** アプリの配色 */
enum class AppTheme {
    /** 端末の設定に従う */
    System,
    Light,
    Dark,
}

/** 画面全体の大きさ。文字・余白・アイコンを、同じ割合で変える */
enum class DisplaySize(
    val scale: Float,
) {
    Small(1f),
    Medium(1.125f),
    Large(1.25f),
}

/** PR と Issue のコメントと出来事の並び順 */
enum class ActivityOrder {
    NewestFirst,
    OldestFirst,
    ;

    fun reversed() = if (this == NewestFirst) OldestFirst else NewestFirst
}

enum class LineDisplay {
    /** 画面の幅で折り返す */
    Wrap,

    /** 折り返さずに、横に送って読む */
    Scroll,
}
