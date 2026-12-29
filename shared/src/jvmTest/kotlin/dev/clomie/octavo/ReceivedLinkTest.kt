package dev.clomie.octavo

import dev.clomie.octavo.core.github.GitHubLink
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals

/** マニフェストの `LinkActivity` が受け取る、github.com の URL */
class ReceivedLinkTest {
    /** github.com の URL を受け取る activity */
    private val receivers =
        DocumentBuilderFactory
            .newInstance()
            .newDocumentBuilder()
            .parse(File("../androidApp/src/main/AndroidManifest.xml"))
            .getElementsByTagName("activity")
            .elements()
            .filter { activity ->
                activity.getElementsByTagName("data").elements().any { it.getAttribute("android:host") == "github.com" }
            }
    private val groups =
        receivers.flatMap { it.getElementsByTagName("uri-relative-filter-group").elements() }.map(::Group)

    /** ブラウザで見ているページを受け取らないと、そこから PR などへ移るたびに、ブラウザからアプリに切り替わる */
    @Test
    fun receivesEveryPage() {
        val pages =
            listOf("/", "/notifications", "/pulls", "/issues", "/search", "/settings/profile", "/pricing") +
                listOf("/toga4", "/orgs/toga4/repositories", "/orgs/toga4/discussions/7", "/orgs/toga4/projects/1") +
                listOf("", "/pull/42", "/pull/42/files", "/issues/7", "/wiki", "/settings", "/blob/main/raw/a.kt")
                    .map { "/toga4/octavo$it" } +
                listOf("/actions/runs/5000", "/releases", "/releases/tag/v1", "/compare/v0.1.335...v0.1.337")
                    .map { "/toga4/octavo$it" } +
                // 受け取らない URL と、初めの部分だけが同じ名前
                listOf("/login-app/octavo", "/sessions-app/octavo", "/appstore/octavo", "/orgs/sso/people")

        assertEquals(emptyList(), pages.filterNot(::receives))
    }

    /** Chrome は、今のページと移動先を受け取る activity の名前を比べるため、2 つに分けると、ブラウザに留まらない */
    @Test
    fun receivesWithSingleActivity() = assertEquals(1, receivers.size)

    @Test
    fun leavesSignInAndFilesToBrowser() = assertEquals(emptyList(), BrowserPaths.filter(::receives))

    /** Android 14 までは、除いた URL も受け取る。対応する画面があると、ブラウザに渡さずに開いてしまう */
    @Test
    fun opensLeftPathsInBrowserOnOldVersions() {
        val opened = BrowserPaths.filterNot { GitHubLink.of("https://github.com$it") is GitHubLink.Unsupported }

        assertEquals(emptyList(), opened)
    }

    /** Android は、書いた順に比べ、初めに合ったものに従う */
    private fun receives(path: String) = groups.firstOrNull { it.matches(path) }?.isAllowed == true

    private companion object {
        /** ほかのサイトが開いたログインの途中でアプリに切り替わると、元のサイトに戻れなくなる */
        val SignInPaths =
            listOf("/login", "/login/device", "/login/oauth/authorize", "/sessions/two-factor/app") +
                listOf("/apps/octavo/installations/new", "/enterprises/toga4/sso") +
                listOf("/orgs/toga4/sso", "/orgs/toga4/saml/initiate")

        /** ページの無いファイル */
        val FilePaths =
            listOf("releases/download/v1/octavo.apk", "releases/latest/download/octavo.apk")
                .plus(listOf("archive/refs/heads/main.zip", "raw/main/a.png", "actions/runs/5000/artifacts/1"))
                .map { "/toga4/octavo/$it" } + "/user-attachments/files/1/a.zip"

        val BrowserPaths = SignInPaths + FilePaths
    }

    private class Group(
        element: Element,
    ) {
        val isAllowed = element.getAttribute("android:allow") != "false"
        private val data = element.getElementsByTagName("data").elements().single()

        fun matches(path: String): Boolean {
            val attribute = data.attributes.item(0)
            return when (attribute.nodeName) {
                "android:path" -> path == attribute.nodeValue

                "android:pathPrefix" -> path.startsWith(attribute.nodeValue)

                // Android は、`+` で読んだ文字を後から戻さない。戻さない書き方に変えて、同じ結果にする
                "android:pathAdvancedPattern" -> Regex(attribute.nodeValue.replace("+", "++")).matches(path)

                else -> error("このテストが知らない書き方: ${attribute.nodeName}")
            }
        }
    }
}

private fun NodeList.elements(): List<Element> = List(length) { item(it) as Element }
