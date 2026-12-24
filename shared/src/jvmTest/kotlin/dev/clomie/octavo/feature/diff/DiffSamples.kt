package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note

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
            file("assets/logo.png", 0, 0, null),
            file("app/src/ui/diff/DiffLineTest.kt", 52, 8, "@@ -1 +1 @@\n-a\n+b", FileKind.Test),
            file("gradle/verification.lock", 393, 31, "@@ -1 +1 @@\n-a\n+b", FileKind.Generated),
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

    fun state(files: List<DiffFile>) =
        DiffUiState(
            ref = ref,
            title = "長い行の見せ方を選べるようにする",
            files = files.map { DiffFileState(it, DiffRows(it).build()) },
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
        isWhole = false,
        hunks = patch?.let { parsePatch(it.trimIndent()) },
    )
}
