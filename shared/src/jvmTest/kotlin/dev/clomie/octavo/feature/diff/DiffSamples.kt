package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.findMovedLines
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkUiState

object DiffSamples {
    val ref = PullRequestRef("toga4", "octavo", 42)

    private val diffLine =
        file(
            "app/src/ui/diff/DiffLine.kt",
            11,
            3,
            """
            @@ -18,12 +18,18 @@
             @Composable
             internal fun DiffLine(
                 line: DiffLine,
            -    softWrap: Boolean = true,
            +    display: LineDisplay,
            +    selected: Boolean,
                 onTap: (LineRef) -> Unit,
             ) {
            -    Row(Modifier.clickable { onTap(line.ref) }) {
            +    // 続きの行は元の字下げより 2 文字深くし、行の区切りが分かるようにする
            +    val hanging = line.indent + 2
            +    Row(Modifier.background(rowColor(line.kind, selected)).clickable { onTap(line.ref) }) {
                     LineNumber(line)
            -        Text(line.text, softWrap = softWrap)
            +        Text(
            +            text = line.highlighted,
            +            softWrap = display == LineDisplay.Wrap,
            +            style = CodeStyle.copy(textIndent = TextIndent(restLine = hanging.ch)),
            +        )
                 }
             }

            @@ -55,5 +61,6 @@
             private fun rowColor(kind: LineKind, selected: Boolean): Color = when {
            +    selected -> Palette.mark
                 kind == LineKind.Added -> Palette.added
                 kind == LineKind.Removed -> Palette.removed
                 else -> Color.Transparent
             }
            """,
        )

    private val settings =
        file(
            "app/src/settings/SettingsStore.kt",
            1,
            1,
            """
            @@ -31,7 +31,7 @@
                 override suspend fun load(): DisplaySettings {
                     val p = dataStore.data.first()
                     return DisplaySettings(
            -            softWrap = p[SOFT_WRAP] ?: true,
            +            lineDisplay = LineDisplay.entries.getOrElse(p[LINE_DISPLAY] ?: 0) { LineDisplay.Wrap },
                     )
                 }
            -}
            \ No newline at end of file
            +}
            """,
        )

    private val go =
        file(
            "server/store/list.go",
            3,
            2,
            "@@ -1,8 +1,9 @@\n package store\n \n func (s *Store) List(ctx context.Context) ([]Item, error) {\n" +
                "-\tif err := s.db.Find(ctx, &items); err != nil {\n-\t\treturn nil, err\n" +
                "+\t/* 件数の上限を付けて読む */\n+\tif err := s.db.Find(ctx, &items, limit); err != nil {\n" +
                "+\t\treturn nil, fmt.Errorf(\"list items: %w\", err)\n \t}\n \treturn items, nil\n }",
        )

    val files: List<DiffFile> =
        listOf(
            diffLine,
            settings,
            go,
            file("assets/words.bin", 0, 0, null),
            file("app/src/ui/diff/DiffLineTest.kt", 52, 8, "@@ -1 +1 @@\n-a\n+b", FileKind.Test),
            file("gradle/verification.lock", 393, 31, "@@ -1 +1 @@\n-a\n+b", FileKind.Generated),
        )

    /** 関数を別のファイルに移し、途中の 1 行だけを変えた差分 */
    val movedFiles: List<DiffFile> =
        listOf(
            file(
                "app/src/ui/diff/DiffLine.kt",
                0,
                9,
                $$"""
                @@ -40,16 +40,7 @@
                     }
                 }

                -/** 行番号。桁の数に合わせて、幅をそろえる */
                -@Composable
                -private fun LineNumber(line: DiffLine, digits: Int) {
                -    val width = digits * CodeStyle.charWidth
                -    Text("${line.number}", Modifier.width(width), CodeStyle, Palette.subtle)
                -    Text(line.kind.sign, color = Palette.of(line.kind))
                -    Spacer(Modifier.width(4.dp))
                -}
                -
                 private fun rowColor(kind: LineKind, selected: Boolean): Color = when {
                     selected -> Palette.mark
                     kind == LineKind.Added -> Palette.added
                """,
            ),
            file(
                "app/src/ui/diff/Gutter.kt",
                11,
                0,
                $$"""
                @@ -0,0 +1,11 @@
                +internal object Gutter {
                +    /** 行番号。桁の数に合わせて、幅をそろえる */
                +    @Composable
                +    fun LineNumber(line: DiffLine, digits: Int) {
                +        val width = (digits + 1) * CodeStyle.charWidth
                +        Text("${line.number}", Modifier.width(width), CodeStyle, Palette.subtle)
                +        Text(line.kind.sign, color = Palette.of(line.kind))
                +        Spacer(Modifier.width(4.dp))
                +    }
                +}
                """,
            ),
        )

    /** 途中の行を if で囲んだファイルと、字下げだけを直したファイル */
    val indentedFiles: List<DiffFile> =
        listOf(
            file(
                "app/src/ui/diff/DiffList.kt",
                6,
                4,
                """
                @@ -40,9 +40,11 @@
                 internal fun DiffList(files: List<DiffFile>, onOpen: (DiffFile) -> Unit) {
                -    LazyColumn {
                -        items(files) { file ->
                -            FileHeader(file, onOpen)
                -        }
                +    if (files.isNotEmpty()) {
                +        LazyColumn {
                +            items(files) { file ->
                +                FileHeader(file, onOpen)
                +            }
                +        }
                     }
                 }
                """.trimIndent(),
            ),
            file(
                "app/src/ui/diff/DiffGutter.kt",
                2,
                2,
                "@@ -3,2 +3,2 @@\n-  val width = 4\n-  val color = Red\n+    val width = 4\n+    val color = Red",
            ),
        )

    val binaryFiles: List<DiffFile> =
        listOf(
            file("assets/logo.png", 0, 0, null),
            file("assets/screens/home.png", 0, 0, null).copy(change = DiffFile.Change.Added),
            file("assets/old-logo.png", 0, 0, null).copy(change = DiffFile.Change.Removed),
            file("assets/words.bin", 0, 0, null),
        )

    val notes: List<Note> =
        listOf(
            note(
                1,
                32,
                32,
                listOf("            style = CodeStyle.copy(textIndent = TextIndent(restLine = hanging.ch)),"),
            ).copy(text = "hanging.ch は文字の幅から毎行計算しているはず。スクロール中に重くならないか測って。"),
            note(2, 61, 62, diffLine.after(61..62)).copy(text = "色はここでまとめて決めて。", isHanded = true),
            note(3, 40, 41, listOf("    val old = line.copy()", "    draw(old)")).copy(text = "この変数は要らないはず。"),
        )

    private fun DiffFile.after(numbers: IntRange) =
        hunks
            .orEmpty()
            .flatMap { it.lines }
            .filter { it.newNumber in numbers }
            .map { it.text }

    private fun note(
        id: Int,
        start: Int,
        end: Int,
        code: List<String>,
    ) = Note(id, ref, diffLine.path, DiffSide.After, start, end, code, text = "")

    /** 深いディレクトリに散らばった、いろいろな種類の変更 */
    val tree: List<DiffFile> =
        listOf(
            changed("androidApp/src/main/kotlin/dev/clomie/octavo/MainActivity.kt", 3, 3),
            changed("androidApp/src/main/res/values/strings.xml", 6, 0),
            changed("gradle/libs.versions.toml", 1, 1),
            changed("gradle/verification.lock", 393, 31, kind = FileKind.Generated),
            changed("$COMMON_MAIN/core/design/CodeStyle.kt", 6, 2),
            changed("$COMMON_MAIN/core/design/Palette.kt", 4, 1),
            changed("$COMMON_MAIN/core/settings/DisplaySettings.kt", 3, 1),
            changed(diffLine.path, 11, 3),
            changed("$COMMON_MAIN/feature/diff/DiffToolbar.kt", 44, 0, DiffFile.Change.Added),
            changed(
                "$COMMON_MAIN/feature/diff/LineNumber.kt",
                9,
                4,
                DiffFile.Change.Moved,
                previousPath = "$COMMON_MAIN/feature/diff/Gutter.kt",
            ),
            changed(
                "$COMMON_MAIN/feature/diff/LineWrap.kt",
                0,
                0,
                DiffFile.Change.Moved,
                previousPath = "$COMMON_MAIN/core/text/LineWrap.kt",
            ),
            changed("$COMMON_MAIN/feature/diff/SoftWrap.kt", 0, 38, DiffFile.Change.Removed),
            changed("$COMMON_MAIN/feature/settings/AVeryLongNameThatDoesNotFitInOneLineOfThePhoneScreen.kt", 1200, 345),
            changed(
                "shared/src/commonTest/kotlin/dev/clomie/octavo/feature/diff/DiffLineTest.kt",
                52,
                8,
                kind = FileKind.Test,
            ),
            changed(
                "shared/src/veryLongSourceSetName/kotlin/dev/clomie/octavo/anotherLongDirectory/feature/Sample.kt",
                1,
                1,
            ),
        )

    private const val COMMON_MAIN = "shared/src/commonMain/kotlin/dev/clomie/octavo"

    private fun changed(
        path: String,
        additions: Int,
        deletions: Int,
        change: DiffFile.Change = DiffFile.Change.Modified,
        kind: FileKind = FileKind.Source,
        previousPath: String? = null,
    ) = DiffFile(path, previousPath, kind, additions, deletions, change, hunks = emptyList())

    /** 233 ファイル・約 3,800 行の、大きい差分 */
    val large: List<DiffFile> =
        (1..233).map { number ->
            val lines =
                (1..16).joinToString("\n") { line ->
                    val sign = " +- "[line % 4]
                    "$sign        val item$line = repository.load(id = $number, name = \"項目 $line\") // $line 行目"
                }
            file("module$number/src/main/kotlin/Feature$number.kt", 4, 4, "@@ -10,12 +10,12 @@\n$lines")
        }

    /** 1 つのファイルに、画面に収まらない 150 行が続く差分 */
    val tall: List<DiffFile> =
        listOf(
            file(
                "tall/Tall.kt",
                0,
                0,
                "@@ -1,150 +1,150 @@\n" + (1..150).joinToString("\n") { "         val row$it = $it" },
            ),
        )

    /** 差分と同じコミットまでの会話 */
    fun talks(talks: List<Talk> = emptyList()) = TalkUiState(ref, talks, headCommit = CommitSamples.SHA)

    fun state(files: List<DiffFile>) =
        DiffUiState(
            subject = DiffSubject.Pull(ref),
            title = "長い行の見せ方を選べるようにする",
            isMine = true,
            headCommit = CommitSamples.SHA,
            files =
                files.zip(findMovedLines(files.map { it.hunks.orEmpty() })).map { (file, moved) ->
                    DiffFileState(file, DiffRows(file, moved).build())
                },
            openKinds = setOf(FileKind.Source),
        )

    private fun file(
        path: String,
        additions: Int,
        deletions: Int,
        patch: String?,
        kind: FileKind = FileKind.Source,
    ) = DiffFile(
        path = path,
        previousPath = null,
        kind = kind,
        additions = additions,
        deletions = deletions,
        change = DiffFile.Change.Modified,
        hunks = patch?.let { parsePatch(it.trimIndent()) },
    )
}
