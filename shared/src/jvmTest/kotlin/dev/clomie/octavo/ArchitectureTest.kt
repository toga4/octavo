package dev.clomie.octavo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** パッケージの依存の向きと、画面に付けるテストを確かめる。決まりは CLAUDE.md の「構成」と「画面の書き方」にある */
class ArchitectureTest {
    @Test
    fun followsDependencyRules() {
        val sources =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" }
                .toList()

        assertTrue(sources.isNotEmpty())
        assertEquals(emptyList(), sources.flatMap { violations(it.path, it.readText()) })
    }

    @Test
    fun findsViolations() {
        val source =
            """
            import dev.clomie.octavo.core.github.Session
            import dev.clomie.octavo.feature.login.LoginViewModel
            """.trimIndent()

        assertEquals(emptyList(), violations("$SOURCES/feature/login/LoginScreen.kt", source))
        assertEquals(1, violations("$SOURCES/feature/pull/PullScreen.kt", source).size)
        assertEquals(1, violations("$SOURCES/core/design/Avatar.kt", source).size)
        assertEquals(emptyList(), violations("$SOURCES/App.kt", source))
    }

    @Test
    fun filtersUnhandedNotesInOnePlace() {
        val sources =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" }
                .toList()

        assertEquals(emptyList(), sources.flatMap { unhandedViolations(it.path, it.readText()) })
        assertEquals(1, unhandedViolations("$SOURCES/feature/x/X.kt", "notes.count { !it.isHanded }").size)
        assertEquals(1, unhandedViolations("$SOURCES/feature/x/X.kt", "notes.filterNot { it.isHanded }").size)
        assertEquals(1, unhandedViolations("$SOURCES/feature/x/X.kt", "notes.filter { it.isHanded == false }").size)
        assertEquals(emptyList(), unhandedViolations("$SOURCES/core/notes/Notes.kt", "filterNot { it.isHanded }"))
        assertEquals(emptyList(), unhandedViolations("$SOURCES/feature/x/X.kt", "if (note.isHanded) Check"))
    }

    /** 応答を待たずに見せる変更は、`InstantChanges` で送る。画面ごとに元へ戻す処理を書くと、続けて押したときに戻し間違える */
    @Test
    fun showsInstantChangesInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && "/core/task/" !in it.path }
                .filter { ".changeInOrder" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** Material の枠は、中身が無いと縮み、読み込みの印が左端に寄る。`RefreshBox` を使う */
    @Test
    fun refreshesInFullWidth() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "RefreshBox.kt" }
                .filter { "PullToRefreshBox" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** 画面ごとに組み立てると、場所の文字の大きさと間がずれる。`TopBar`・`NamedBar`・`TitleBar` を使う */
    @Test
    fun placesBackButtonInOneBar() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "TopBar.kt" }
                .filter { OwnTopBar.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnTopBar.containsMatchIn("""GlyphButton(Glyph.Back, "Back", onBack)"""))
    }

    /** 画面ごとに組み立てると、続けて開くメニューと、確かめる表示の出し方が分かれる。`MoreMenu` を使う */
    @Test
    fun opensMoreMenuInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "MoreMenu.kt" }
                .filter { "Glyph.More," in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** 画面ごとに組み立てると、「+」が中身の後ろと右端に分かれる。`EditableFact` を使う */
    @Test
    fun choosesPeopleAndLabelsInOneLine() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "EditableFact.kt" }
                .filter { OwnPickLine.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnPickLine.containsMatchIn("GlyphIcon(Glyph.Add, null)"))
        assertFalse(OwnPickLine.containsMatchIn("""GlyphButton(Glyph.Add, "New issue", onWrite)"""))
    }

    /** 画面ごとに書くと、文字・止まった印・回る丸に分かれる。`Spinner`・`LoadingRow`・`LoadingBox` を使う */
    @Test
    fun showsLoadingInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "Loading.kt" }
                .filter { OwnLoading.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnLoading.containsMatchIn("""Notice("Loading")"""))
        assertTrue(OwnLoading.containsMatchIn("import androidx.compose.material3.CircularProgressIndicator"))
    }

    /** 画面ごとに書くと、左上の文と、中央のアイコンに分かれる。`EmptyNotice` を使う */
    @Test
    fun showsEmptyScreensInOneForm() {
        // メニューとシートは狭いため、左上に文だけを出す
        val narrow = setOf("PickMenu.kt", "DispatchSheet.kt")
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name !in narrow }
                .filter { OwnEmpty.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnEmpty.containsMatchIn("""Notice(if (isPlain) "No runs" else "No matching runs")"""))
        assertTrue(OwnEmpty.containsMatchIn("Text(\n    \"No releases\","))
        assertTrue(!OwnEmpty.containsMatchIn("""EmptyNotice(Glyph.Tag, "No releases")"""))
    }

    /** Coil の部品は、読み終える前に画面の外へ出た画像を、戻っても読み直さないことがある。`LoadedImage` を使う */
    @Test
    fun loadsImagesInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "LoadedImage.kt" }
                .filter { CoilImage.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(CoilImage.containsMatchIn("import coil3.compose.AsyncImage"))
        assertTrue(CoilImage.containsMatchIn("import coil3.compose.rememberAsyncImagePainter"))
    }

    /** Ktor の関数は、途中で切れた URL で例外を投げ、リンクを開いたときにアプリが落ちる。`decodeUrl` を使う */
    @Test
    fun decodesUrlsInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "UrlText.kt" }
                .filter { "decodeURL" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** 描くたびに作った検索の操作を見出しに渡すと、描き直しが終わらなくなる。`rememberFindControl` を使う */
    @Test
    fun remembersFindControl() {
        val outside =
            File("src")
                .walk()
                .filter { it.extension == "kt" && it.name != "FindControl.kt" && it.name != "ArchitectureTest.kt" }
                .filter { OwnFindControl.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnFindControl.containsMatchIn("val find = FindControl(state.found"))
        assertTrue(!OwnFindControl.containsMatchIn("val find = rememberFindControl(state.found"))
    }

    /** 「戻る」を受け取る部品には、使わない引数が多い。`BackHandler` にまとめ、画面ごとに書き写さない */
    @Test
    fun handlesBackInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "BackHandler.kt" }
                .filter { "NavigationBackHandler(" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** GraphQL の変数を 1 つずつ逃がして書くと、問い合わせが読みにくい。文字列の頭に `$$` を付けると、`$` をそのまま書ける */
    @Test
    fun writesDollarsPlainly() {
        val outside =
            File("src")
                .walk()
                .filter { it.extension == "kt" && it.name != "ArchitectureTest.kt" }
                .filter { ESCAPED_DOLLAR in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** 画面ごとに印を選ぶと、同じ「∨」が、開いている行と閉じている行の両方に付く。`FoldMark`・`NextMark`・`MenuMark` を使う */
    @Test
    fun choosesMarksInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && "/core/design/" !in it.path }
                .filter { OwnMark.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnMark.containsMatchIn("GlyphIcon(if (isOpen) Glyph.Down else Glyph.Next, null)"))
        assertTrue(!OwnMark.containsMatchIn("GlyphButton(\n    Glyph.Up,"))
    }

    /** 別の窓の中では、画面全体の大きさの設定が端末の値に戻る。`MenuPanel`・`BottomSheet`・`FullScreenDialog` が、元の大きさを引き継ぐ */
    @Test
    fun opensWindowsInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" }
                .filter { file ->
                    OwnWindow.containsMatchIn(file.readText()) && "rememberWindowScale()" !in file.readText()
                }.toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnWindow.containsMatchIn("Dialog(onDismissRequest = onClose) {"))
        assertTrue(!OwnWindow.containsMatchIn("FullScreenDialog(onClose = {})"))
    }

    /**
     * 画面ごとに選ぶと、並べ替えが絞り込みのボタンに混ざり、じょうごが言葉のほかの意味も持つ。
     *
     * 並べ替えは `SortMenu`、言葉は `WordsButton`、リポジトリは `FilterButton` を使う。
     */
    @Test
    fun filtersAndSortsInOneForm() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "FilterBar.kt" }
                // PR の Activity は、並び順のほかに絞るものが無く、今の順を文字でも見せる
                .filter { it.name != "ActivityBar.kt" && OwnFilter.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnFilter.containsMatchIn("""MenuFilter(order, orders, name = "Sort", onChange)"""))
        assertTrue(OwnFilter.containsMatchIn("""MenuFilter(ref, refs, name = "Repository", onChange)"""))
        assertTrue(OwnFilter.containsMatchIn("GlyphButton(\n    Glyph.Filter,\n    \"Filter by organization\","))
        assertFalse(OwnFilter.containsMatchIn("""GlyphButton(Glyph.Filter, "Go to file", onSearch)"""))
    }

    /** 印が無いと、中身を隠していることが分からない。ログの行は、文と一緒に選べるように、印を文字で書く */
    @Test
    fun marksEveryFoldingRow() {
        val unmarked =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" }
                .flatMap { file -> file.readText().split("\n}\n").map { file.name to it } }
                .filter { (_, function) -> isUnmarkedFold(function) }
                .map { (name, function) -> "$name: ${function.lines().first { FoldLabel.containsMatchIn(it) }.trim()}" }
                .toList()

        assertEquals(emptyList(), unmarked)
        assertTrue(isUnmarkedFold("""clickable(onClickLabel = if (isOpen) "Collapse" else "Expand")"""))
        assertTrue(
            !isUnmarkedFold("""clickable(onClickLabel = if (isOpen) "Collapse" else "Expand") { FoldMark(isOpen) }"""),
        )
    }

    private fun isUnmarkedFold(function: String): Boolean =
        FoldLabel.containsMatchIn(function) && "FoldMark(" !in function && "toText(" !in function

    /** Material の行は、アイコンと文の間が広い。メニューごとに行を作ると、間と印の濃さがずれる。`MenuPanel` と `MenuRow` を使う */
    @Test
    fun opensMenusInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "MenuPanel.kt" }
                .filter { "DropdownMenu" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** 画面ごとに作ると、選んでいる印が、白・緑・枠の色と分かれる。`SegmentedChoice` か `ChoicePill` か `ChoiceLine` を使う */
    @Test
    fun picksOneInOnePlace() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && "/core/design/" !in it.path }
                // 配色は、差分の見本を描いたカードから選ぶ
                .filter { it.name != "CodeThemeSheet.kt" && "Role.RadioButton" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** 画面ごとに書くと、`DiffLine.kt 26` や `L26` のように分かれる。`placeText` と `lineText` を使う */
    @Test
    fun writesPlacesInOneForm() {
        val outside =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" && it.name != "PlaceText.kt" }
                .filter { OwnPlace.containsMatchIn(it.readText()) }
                .toList()

        assertEquals(emptyList(), outside)
        assertTrue(OwnPlace.containsMatchIn($$"""Text("${path.substringAfterLast('/')} ${note.range}")"""))
        assertTrue(OwnPlace.containsMatchIn($$"""if (start == end) "$start" else "$start–$end""""))
    }

    /** GitHub の Web に日本語は無い。訳すと、GitHub のどの言葉に当たるのかが分からなくなるため、画面の文言は英語で書く */
    @Test
    fun speaksEnglish() {
        val japanese =
            listOf(File("src"), File("../androidApp/src"))
                .flatMap { it.walk() }
                .filter { "Main" in it.path || "androidApp" in it.path }
                .filter { it.extension == "kt" }
                .flatMap { file ->
                    val code = file.readText().replace(Comment, "")
                    code.lines().filter { Japanese.containsMatchIn(it) }.map { "${file.name}: ${it.trim()}" }
                }

        assertEquals(emptyList(), japanese)
    }

    @Test
    fun testsEveryScreen() {
        val names =
            File("src")
                .walk()
                .filter { it.extension == "kt" }
                .map { it.nameWithoutExtension }
                .toSet()

        assertEquals(emptyList(), missingTests(names))
        assertEquals(listOf("ListViewModelTest", "ListScreens"), missingTests(setOf("ListViewModel", "ListScreen")))
    }

    /** 画面が `WindowInsets` でキーボードの分を空けるため、OS に画面をずらさせない */
    @Test
    fun resizesEveryActivityForKeyboard() {
        val activities =
            Activity
                .findAll(File("../androidApp/src/main/AndroidManifest.xml").readText())
                .map { it.value }
                // 画面を見せない activity は、キーボードの分を空けない
                .filterNot { "Theme.NoDisplay" in it }
                .toList()

        assertTrue(activities.isNotEmpty())
        assertEquals(emptyList(), activities.filter { """android:windowSoftInputMode="adjustResize"""" !in it })
    }

    @Test
    fun runsEveryViewModelTestOnSingleThread() {
        val outside =
            File("src")
                .walk()
                .filter { it.name.endsWith("ViewModelTest.kt") && it.name != "ViewModelTest.kt" }
                .filter { ": ViewModelTest()" !in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /**
     * 既定の時間で待つと、CI が混んでいるときにテストが落ちる。`waitForOne` と `waitForCondition` を使う。
     *
     * この 2 つは、Robolectric の止まっている時計も進める。エミュレータの時計は止まらないため、時間を指定すれば直接待ってよい。
     */
    @Test
    fun waitsLongEnough() {
        val waits =
            File("src")
                .walk()
                .filter { "Test/" in it.path && it.extension == "kt" }
                .flatMap { file ->
                    val isAllowed = file.name == "Waiting.kt" || "/androidDeviceTest/" in file.path
                    val wait = if (isAllowed) ShortWait else DirectWait
                    wait.findAll(file.readText()).map { "${file.path}: ${it.value}" }
                }.toList()

        assertEquals(emptyList(), waits)
        assertTrue(DirectWait.containsMatchIn("wait" + "Until(timeoutMillis = 30_000) { isOpen }"))
        assertTrue(ShortWait.containsMatchIn("wait" + "UntilExactlyOneExists(hasText(\"a\"))"))
        assertTrue(ShortWait.containsMatchIn("wait" + "Until { isOpen }"))
    }

    /**
     * `commonTest` の UI のテストは、JVM と Android のそれぞれのクラスから動かす。
     *
     * Android では Robolectric の指定が要り、付け忘れると CI だけで落ちる。`abstract` にして片方のクラスを作り忘れると、動かないまま気付かない。
     */
    @Test
    fun runsSharedUiTestsOnBothPlatforms() {
        val sources = listOf("jvmTest", "androidHostTest").map { source -> sourcesOf(source).joinToString("\n") }
        val wrong =
            sourcesOf("commonTest")
                .filter { "runComposeUiTest {" in it }
                .flatMap { text -> TestClass.findAll(text).map { it.groupValues[1] to it.groupValues[2] } }
                .filter { (modifier, name) -> modifier != "abstract " || sources.any { ": $name()" !in it } }
                .map { (_, name) -> name }

        assertEquals(emptyList(), wrong)
        assertEquals("ATest", TestClass.find("\nclass ATest {")?.groupValues?.get(2))
    }

    private fun sourcesOf(source: String): List<String> =
        File("src/$source")
            .walk()
            .filter { it.extension == "kt" }
            .map { it.readText() }
            .toList()

    /** アプリ全体を動かすテストでは、応答ごとに画面が変わる。待たずに確かめると、別の応答が先に届いたときに落ちる */
    @Test
    fun waitsForEveryAnswerInAppTests() {
        val outside =
            File("src/commonTest")
                .walk()
                .filter { it.name.endsWith("AppTest.kt") && ".assertExists()" in it.readText() }
                .toList()

        assertEquals(emptyList(), outside)
    }

    /** アプリ全体を動かすテストでは、GitHub が別のスレッドで応答する。普通のリストに残した記録を読むと、ときどき落ちる */
    @Test
    fun recordsSafelyInAppTests() {
        val unsafe =
            File("src/commonTest")
                .walk()
                .filter { it.name.endsWith("AppTest.kt") && UnsafeRecord.containsMatchIn(it.readText()) }
                .map { it.path }
                .toList()

        assertEquals(emptyList(), unsafe)
        assertTrue(UnsafeRecord.containsMatchIn("val sent = mutable" + "ListOf<String>()"))
    }

    /** `MockEngine` をそのまま作ると、別のスレッドで応答し、テストが残す記録が消えることがある。`testEngine` を使う */
    @Test
    fun answersOnTestClock() {
        val engines =
            File("src/commonTest")
                .walk()
                .filter { it.extension == "kt" && it.name !in OwnEngines }
                .filter { OwnEngine.containsMatchIn(it.readText()) }
                .map { it.path }
                .toList()

        assertEquals(emptyList(), engines)
        assertTrue(OwnEngine.containsMatchIn("val engine = MockEngine { respond(\"\") }"))
    }

    /** ViewModel のテストと、画面の描画のうち、無いもの */
    private fun missingTests(names: Set<String>): List<String> =
        names
            .mapNotNull {
                when {
                    it.endsWith("ViewModel") -> "${it}Test"
                    it.endsWith("Screen") -> "${it}s"
                    else -> null
                }
            }.filter { it !in names }

    /** 機能のパッケージは自分の機能だけを参照し、共通の部品は機能を参照しない */
    private fun violations(
        path: String,
        source: String,
    ): List<String> {
        val area = path.substringAfter("dev/clomie/octavo/").split('/')
        if (area.first() !in setOf("feature", "core")) return emptyList()
        val own = area[1].takeIf { area.first() == "feature" }
        return FeaturePackage
            .findAll(source)
            .map { it.groupValues[1] }
            .filter { it != own }
            .distinct()
            .map { "$path -> $it" }
            .toList()
    }

    /** まだコピーしていないコメントの選び方は、`core/notes` の `unhanded` だけに書く。数えるときとコピーするときで、判定がずれないようにするため */
    private fun unhandedViolations(
        path: String,
        source: String,
    ): List<String> =
        if ("/core/notes/" in path) {
            emptyList()
        } else {
            Unhanded.findAll(source).map { "$path: ${it.value}" }.toList()
        }

    private companion object {
        const val ESCAPED_DOLLAR = $$"${'$'}"
        val Activity = Regex("""<activity\s[^>]*>""")
        val CoilImage = Regex("""\bcoil3\.compose\.(?:\w*AsyncImage|rememberAsyncImagePainter)\b""")

        /** 前か次へ動かすボタンのように、`GlyphButton` に渡す矢印は除く */
        val OwnFindControl = Regex("""\bFindControl\(""")
        val OwnMark = Regex("""(?<!Button\(\s{0,40})\bGlyph\.(?:Up|Down|Next)\b""")

        /** URL の `//` は、コメントの始まりではない */
        val Comment = Regex("""(?s)/\*.*?\*/|(?<!:)//[^\n]*""")

        /** 句読点と括弧は除く。行を折り返す位置を決めるために、コードでも使う */
        val Japanese = Regex("""[\u3041-\u3096\u30A1-\u30FA\u4E00-\u9FFF]""")

        val OwnWindow = Regex("""\b(?:Dialog|AlertDialog|DatePickerDialog|Popup|DropdownMenu|ModalBottomSheet)\(""")

        /** 開閉できる行の説明。コードのツリーは、説明を選ぶ関数と、印を描く関数が分かれているため除く */
        val FoldLabel = Regex(""""Collapsed?"(?! else "Expand"\) to)""")

        /** ファイルを名前で絞るボタンは、欄を開くと木の代わりに一覧を見せるため、名前が違う */
        val OwnFilter =
            Regex("""Glyph\.NewestFirst|Glyph\.Filter,\s*"(?!Go to file")|name = "(?:Sort|Repository)"""")

        val OwnTopBar = Regex("""Glyph\.Back,\s*"Back"""")

        // 新しい Issue を書くボタンと、文字を大きくするボタンは、選ぶ行ではない
        val OwnPickLine =
            Regex("""Glyph\.Add,(?!\s*"(?:New issue|New discussion|New draft|New pull request|New branch|Larger)")""")
        val OwnLoading = Regex(""""Loading"|CircularProgressIndicator""")

        /** 「No …」で始まる文を、アイコンを付けずに出す部品 */
        val OwnEmpty = Regex("""\b(Notice|Text)\(\s*(if \([^\n]*\) )?"No """)

        /** ファイルの名前に続けて書く文と、行の番号を「–」でつなぐ文 */
        val OwnPlace = Regex("""substringAfterLast\('/'\)}[ :]|[\w}]–\$""")
        val TestClass = Regex("""\n(abstract )?class (\w+Test)\b""")
        val UnsafeRecord = Regex("""mutable(?:List|Map|Set)Of""")
        val OwnEngine = Regex("""\bMockEngine(?: \{|\()""")

        /** `testEngine` の定義と、`runTest` の外で作り、画面のテストが実際の時間で待つ `FakePlatform` */
        val OwnEngines = setOf("TestEngine.kt", "FakePlatform.kt")
        val DirectWait = Regex("""\bwaitUntil\w*(?:\(| \{)""")
        val ShortWait = Regex("""\bwaitUntil\w*(?:\((?!\s*timeoutMillis =)| \{)""")
        val Unhanded = Regex("""!\s*\w+\.isHanded|\bfilterNot\s*\{\s*\w+\.isHanded|\.isHanded\s*==\s*false""")
        const val SOURCES = "src/commonMain/kotlin/dev/clomie/octavo"
        val FeaturePackage = Regex("""dev\.clomie\.octavo\.feature\.(\w+)""")
    }
}
