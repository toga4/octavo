package dev.clomie.octavo.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 24 x 24 の枠に線で描くアイコン。SVG のパスは、行を分けて書いても、間に空白が要らない */
@Suppress("TextConcatSpace")
enum class Glyph(
    data: String,
) {
    Add("M12 5v14M5 12h14"),
    ArrowDown("M12 4v15M6 13l6 6 6-6"),
    ArrowUp("M12 20V5M6 11l6-6 6 6"),
    Back("M15 5l-7 7 7 7"),
    Blame("M5 4.500v6M5 13.500v6M9.500 6h10M9.500 9h6M9.500 15h10M9.500 18h6"),
    Bell("M6.5 16.2V10.2a5.5 5.5 0 0 1 11 0v6M4.5 16.2h15M10 19.2h4"),
    BellOff("M6.5 16.5V10.5a5.5 5.5 0 0 1 8.5-4.6M17.5 10.5v6M4.5 16.5h15M10 19.5h4M4.5 4.5l15 15"),
    Bold("M7 5h6.5a3.5 3.5 0 0 1 0 7H7zM7 12h7.5a3.5 3.5 0 0 1 0 7H7z"),
    Branch(
        "M7 8.5v7M7 8.5A2.25 2.25 0 1 0 7 4a2.25 2.25 0 0 0 0 4.5zM7 20a2.25 2.25 0 1 0 0-4.5A2.25 2.25 0 0 0 7 20z" +
            "M17 8.5A2.25 2.25 0 1 0 17 4a2.25 2.25 0 0 0 0 4.5zM17 8.5c0 3.5-3 4-5 4.3-2 .3-5 .7-5 2.7",
    ),
    Building("M5 20.500v-17h9v17M14 9h5v11.500M3 20.500h18M8 7.500h3M8 11.500h3M8 15.500h3"),
    Bullets("M10 6h10M10 12h10M10 18h10M5 6h.01M5 12h.01M5 18h.01"),
    Calendar("M4.500 6h15v13.500h-15zM4.500 10.500h15M8.500 3.500V8M15.500 3.500V8"),
    Caution("M8.5 3.5h7l5 5v7l-5 5h-7l-5-5v-7zM12 8v5M12 16v.01"),
    Changes("M12 4.500v9M7.500 9h9M7.500 18.500h9"),
    Check("M5 12l4.5 4.5L19 7"),
    Clock("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 7.5V12l3 2"),
    Close("M6 6l12 12M18 6L6 18"),
    Code("M9 7l-5 5 5 5M15 7l5 5-5 5"),
    CodeBlock("M4 5h16v14H4zM10 9.500L7.500 12l2.500 2.500M14 9.500l2.500 2.500-2.500 2.500"),
    Commit("M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zM3 12h5.5M15.5 12H21"),
    Contrast("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 3.5v17M15 5v14M18 7.5v9"),
    Copy("M9 9h11v11H9zM5 15H4V4h11v1"),
    Details("M5 8.500l4 3.500-4 3.500zM12.500 7.500h7M12.500 12h7M12.500 16.500h7"),
    DiffAdded("M5.5 3.5h13a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2zM12 8v8M8 12h8"),
    DiffModified(
        "M5.5 3.5h13a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2zM12 6.7v6.6M8.7 10h6.6M8.7 16.8h6.6",
    ),
    DiffMoved(
        "M5.5 3.5h13a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2zM7.8 12h8.4M13 8.8l3.2 3.2-3.2 3.2",
    ),
    DiffRemoved("M5.5 3.5h13a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2zM8 12h8"),
    DottedCircle(
        "M12.59 3.52A8.5 8.5 0 0 1 15.73 4.36M18.42 6.42A8.5 8.5 0 0 1 20.04 9.23" +
            "M20.48 12.59A8.5 8.5 0 0 1 19.64 15.73M17.58 18.42A8.5 8.5 0 0 1 14.77 20.04" +
            "M11.41 20.48A8.5 8.5 0 0 1 8.27 19.64M5.58 17.58A8.5 8.5 0 0 1 3.96 14.77" +
            "M3.52 11.41A8.5 8.5 0 0 1 4.36 8.27M6.42 5.58A8.5 8.5 0 0 1 9.23 3.96",
    ),
    Down("M6 9l6 6 6-6"),
    Draft(
        "M6 8.25v7.5M6 8.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M6 20.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M18 20.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M18 11.5v.01M18 6v.01",
    ),
    Edit("M4 19.4h4L19 8.4l-4-4L4 15.4zM13 6.4l4 4"),
    Exclamation("M12 6v8M12 19h.01"),
    Expand("M14 10l6-6M15 4h5v5M10 14l-6 6M4 15v5h5"),
    External("M13 5h6v6M19 5l-9 9M17 14v5H5V7h5"),
    Eye(
        "M2.500 12c2.300-4 5.500-6 9.500-6s7.200 2 9.500 6c-2.300 4-5.500 6-9.500 6s-7.200-2-9.500-6z" +
            "M12 9.200a2.800 2.800 0 1 0 0 5.600 2.800 2.800 0 0 0 0-5.600z",
    ),
    File("M6 3h8l5 5v13H6zM14 3v5h5"),
    Files("M5 3.2v13a2 2 0 0 0 2 2h4M5 8.2h6M14 5.2h6v6h-6zM14 15.2h6v5h-6z"),
    Filter("M4 6h16l-6 7.5v6.5l-4-2v-4.5z"),
    Flow("M3.5 5.5h6v5h-6zM14.5 5.5h6v5h-6zM14.5 14.5h6v5h-6zM9.5 8h5M12 8v9h2.5"),
    Forbidden("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM6 6l12 12"),
    Following(
        "M10 11.500a3.800 3.800 0 1 0 0-7.600 3.800 3.800 0 0 0 0 7.600zM3 19.500a7 7 0 0 1 11.500-5.400M14.500 17.500l2.500 2.500 4.500-5",
    ),
    Fork(
        "M7 4.200a2.200 2.200 0 1 0 0 4.400 2.200 2.200 0 0 0 0-4.400zM17 4.200a2.200 2.200 0 1 0 0 4.400 " +
            "2.200 2.200 0 0 0 0-4.400zM12 16.800a2.200 2.200 0 1 0 0 4.400 2.200 2.200 0 0 0 0-4.400z" +
            "M7 8.600v2.100a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2V8.600M12 12.700v4.100",
    ),
    Forward("M4 12h15M13 6l6 6-6 6"),
    Backward("M20 12H5M11 6l-6 6 6 6"),
    History("M4 4.500v5h5M4.600 9.500a8 8 0 1 1-.6 3M12 8v4.500l3 2"),
    Heading("M6 5v14M18 5v14M6 12h12"),
    Important("M4 5.5h16V17h-9l-4 3.5V17H4zM12 8v3.5M12 14.3v.01"),
    Inbox("M7 4.500h10l3.500 8.500v5.500h-17V13zM3.500 13h5l1.500 2.500h4l1.500-2.500h5"),
    Indent("M4 5h16M12 9.700h8M12 14.300h8M4 19h16M4.500 9.500L7.500 12l-3 2.500"),
    Info("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 11v5M12 8v.01"),
    Into("M20 12H5M11 6l-6 6 6 6"),
    Issue("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 12v.01"),
    IssueDuplicate("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM10.5 10.5h5v5h-5zM8.5 13.5v-5h5"),
    IssueFinishing("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 7.7A4.3 4.3 0 1 1 7.96 10.53"),
    IssuePlanned("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 7.7A4.3 4.3 0 0 1 16.3 12"),
    IssueStarted("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 7.7A4.3 4.3 0 0 1 12 16.3"),
    Italic("M10 5h8M6 19h8M14 5l-4 14"),
    Letters("M3 17.3l5-12 5 12M5 13.3h6M15 17.3l3-8 3 8M16 14.8h4"),
    Link("M10 14a4 4 0 0 0 6 .5l3-3a4 4 0 0 0-5.700-5.700L12 7M14 10a4 4 0 0 0-6-.5l-3 3a4 4 0 0 0 5.700 5.700L12 17"),
    Lock("M6 10.5h12v9H6zM8.5 10.5V7a3.5 3.5 0 0 1 7 0V10.5"),
    Log("M4 6h16M4 12h16M4 18h10"),
    Mail("M3.500 5.500h17v13h-17zM3.500 7l8.500 6 8.500-6"),
    MailOpen("M4 9.6l8-6 8 6v9.5H4zM4 9.6l8 5.5 8-5.5"),
    Mention("M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zM15.5 8.5v5a2.5 2.5 0 0 0 5 0V12a8.5 8.5 0 1 0-3.5 6.9"),
    Merge(
        "M7 8.5v7M7 8.5a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M7 20a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M17 14.5a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5zM7 8.5c0 2.5 3 3.75 7.75 3.75",
    ),
    Milestone("M12 3.5v3M12 13.5v8M5 6.5h11l3.5 3.5-3.5 3.5H5z"),
    Minus("M5 12h14"),
    More("M12 5.5v.01M12 12v.01M12 18.5v.01"),
    NewestFirst("M7 5v14M3.5 15.5L7 19l3.5-3.5M13 6h7.5M13 12h5M13 18h2.5"),
    Next("M9 5l7 7-7 7"),
    NoNewline("M12 5a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM8.5 12h7"),
    Numbers("M10 6h10M10 12h10M10 18h10M4 4.5l1.5-.5v4M4 14.5c0-1.5 2.5-1.5 2.5 0 0 1-2.5 2-2.5 3.5h2.5"),
    Outdent("M4 5h16M12 9.700h8M12 14.300h8M4 19h16M7.500 9.500L4.500 12l3 2.500"),
    OldestFirst("M7 4.5v14M3.5 15L7 18.5l3.5-3.5M13 5.500h2.5M13 11.500h5M13 17.500h7.5"),
    Open(
        "M6 8.25v7.5M6 8.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M6 20.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M18 20.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M18 15.75V9a3 3 0 0 0-3-3h-3.5M13.5 3.5L11 6l2.5 2.5",
    ),
    Passed("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM8.5 12.3l2.5 2.5 4.5-5"),
    People(
        "M9 11.500a3.700 3.700 0 1 0 0-7.400 3.700 3.700 0 0 0 0 7.400zM2.500 19.800a6.500 6.500 0 0 1 13 0" +
            "M15.500 4.500a3.500 3.500 0 0 1 0 6.700M18 14.200a6.300 6.300 0 0 1 3.500 5.600",
    ),
    Person("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4.5 20.5a7.5 7.5 0 0 1 15 0"),
    Picture("M4 5h16v14H4zM4 16l4.5-4.5 4 4L15 13l5 4.5M15 9h.01"),
    PullClosed(
        "M6 8.25v7.5M6 8.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M6 20.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M18 20.25a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M18 15.75v-3.5M15 3.25l6 6M21 3.25l-6 6",
    ),
    Quote("M5 5v14M10 7h10M10 12h10M10 17h6"),
    Reload("M19 12.5a7 7 0 1 1-2-4.9M19 4.5v4.5h-4.5"),
    Reply("M10 5.3l-6 6 6 6M4 11.3h10a6 6 0 0 1 6 6v1"),
    Repository("M7.5 4H18v16H7.5A2.5 2.5 0 0 1 5 17.5v-11A2.5 2.5 0 0 1 7.5 4zM5 17.5A2.5 2.5 0 0 1 7.5 15H18"),
    Reviewer("M10 4a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zM4 20a6 6 0 0 1 9-5.2M14.5 18l2.2 2.2L21 16"),
    Running("M12 5a7 7 0 1 0 7 7"),
    Scales("M12 4v16M7.500 20h9M5 6.500h14M5 6.500l-3 7.500a3 3 0 0 0 6 0zM19 6.500l-3 7.500a3 3 0 0 0 6 0z"),
    Scroll("M4 12h16M8 8l-4 4 4 4M16 8l4 4-4 4"),
    Search("M11 4.5a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13zM15.8 15.8L20 20"),
    Send("M4 12l16-8-6 16-3-7zM11 13l9-9"),
    Space("M13 4.8v16M17 4.8v16M19 4.8H9.5a4.5 4.5 0 0 0 0 9H13"),
    SpaceOff("M13 4.8v4.7M13 14v6.8M17 4.8v8.7M17 18v2.8M19 4.8h-8M7 6.6a4.5 4.5 0 0 0 2.5 7.2H13M3 3.4l18 18"),

    Package("M4 8l8-4 8 4v8l-8 4-8-4zM4 8l8 4 8-4M12 12v8"),
    Download("M12 3v11M7 9.5l5 5 5-5M5 19h14"),

    /** 手動で実行する */
    Place(
        "M12 21c4-4.300 6.500-7.600 6.500-11a6.500 6.500 0 0 0-13 0c0 3.400 2.500 6.700 6.500 11z" +
            "M12 7.700a2.300 2.300 0 1 0 0 4.600 2.300 2.300 0 0 0 0-4.600z",
    ),
    Pin("M8.500 4h7l-1 5.500 3.500 4v1.500H6v-1.500l3.500-4zM12 15v5.500"),
    Play("M8 5l11 7-11 7z"),
    Settings("M4 7h9M19 7h1M4 17h1M11 17h9M16 4.5v5M8 14.5v5"),
    Shapes("M12 2.75l4 6.5H8zM4 12.75h6.5v6.5H4zM17 12.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z"),
    Share(
        "M17.5 3.2a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM6.5 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z" +
            "M17.5 15.8a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM8.7 10.8L15.3 7M8.7 13.2L15.3 17",
    ),
    Shrink("M20 4l-6 6M14 5v5h5M4 20l6-6M5 14h5v5"),
    SlashedCircle("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM8.5 15.5l7-7"),
    Smile("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM8.5 14a4 4 0 0 0 7 0M9 9.5v.01M15 9.5v.01"),
    Star("M12 4l2.4 5.1 5.6.7-4.1 3.8 1.1 5.5-5-2.7-5 2.7 1.1-5.5L4 9.8l5.6-.7z"),
    Stop("M7 7h10v10H7z"),
    SubIssues("M4 6h16M9 12h11M9 18h11M4.5 12h.01M4.5 18h.01"),
    Columns("M4 5h16v14H4zM9.3 5v14M14.7 5v14"),
    Table("M4 5h16v14H4zM4 9.700h16M4 14.300h16M12 5v14"),
    Tag("M4.4 4.9h8l8.5 8.5-7.5 7.5L4.9 12.4zM8.4 8.9h.01"),
    Talk("M4 5.5h16V17h-9l-4 3.5V17H4z"),
    TalkOff("M9 5.5h11V17h-1M15.5 17H11l-4 3.5V17H4V5.5M3 3l18 18"),
    Tasks("M11 6h9M11 12h9M11 18h9M3.5 6L5 7.5 8 4.5M3.5 16.5L5 18l3-3"),
    Tip("M9.5 20.5h5M9 17.5h6c0-2 .3-2.7 1-3.4a6 6 0 1 0-8 0c.7.7 1 1.4 1 3.4z"),
    Tree("M4 5h9M6.5 8.5v10.5h4M6.5 12h4M14 12h6M14 19h6"),
    Trash("M5 6.7h14M9.5 6.7V4.2h5v2.5M6.5 6.7l1 13.1h9l1-13.1M10.5 10.7v5.3M13.5 10.7v5.3"),
    Undo("M8 4L4 8l4 4M4 8h10a6 6 0 0 1 0 12h-3"),
    Unfold("M8 8l4-4 4 4M8 16l4 4 4-4M12 5v14"),
    Unlock("M6 10.5h12v9H6zM8.5 10.5V6.5a3.5 3.5 0 0 1 6.8-1.2"),
    Up("M6 15l6-6 6 6"),
    Versions("M10 5h10.500v14H10zM6.800 7v10M3.500 9v6"),
    Warning("M12 3.3L3 18.8h18zM12 9.3v4.5M12 16.3v.01"),
    Wrap("M4 5h16M4 11h13a3 3 0 0 1 0 6h-4M15 14l-2.5 3 2.5 3M4 17h4"),
    ;

    internal val path: Path by lazy { PathParser().parsePathString(data).toPath() }
}

/**
 * [glyph] を描く。
 *
 * [contentDescription] が null のアイコンは、読み上げの対象にしない。
 */
@Composable
fun GlyphIcon(
    glyph: Glyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
    strokeWidth: Float = 2f,
    isFilled: Boolean = false,
) {
    val described =
        if (contentDescription == null) {
            modifier
        } else {
            modifier.semantics {
                this.contentDescription = contentDescription
                role = Role.Image
            }
        }
    Canvas(described.size(size)) {
        scale(this.size.width / VIEWPORT, pivot = Offset.Zero) {
            if (isFilled) drawPath(glyph.path, tint)
            drawPath(
                path = glyph.path,
                color = tint,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private const val VIEWPORT = 24f
