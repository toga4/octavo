package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.repository.RepositoryTab
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigatorTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val issue = Route.Issue(IssueRef("toga4", "octavo", 1))
    private val backStack = mutableListOf<NavKey>()
    private val navigator = Navigator(backStack, onOpenInBrowser = {})

    @Test
    fun opensRepositoryOverItem() {
        navigator.open(issue)

        navigator.openRepository(octavo)

        assertEquals(listOf<NavKey>(issue, Route.Repository(octavo)), backStack)
    }

    @Test
    fun opensLinkedList() {
        navigator.open(GitHubLink.Listing(octavo, GitHubLink.Listing.Kind.Issues))
        navigator.open(GitHubLink.Listing(octavo, GitHubLink.Listing.Kind.Pulls))

        val tabs = listOf(RepositoryTab.Issues, RepositoryTab.Pulls)
        assertEquals(tabs.map<RepositoryTab, NavKey> { Route.Repository(octavo, it) }, backStack)
    }

    /** リポジトリの画面から開いた画面では、同じ画面を重ねずに、見ていたタブへ戻る */
    @Test
    fun returnsToRepository() {
        val releases = Route.Repository(octavo, RepositoryTab.Releases)
        navigator.open(releases)
        navigator.open(issue)

        navigator.openRepository(octavo)

        assertEquals(listOf<NavKey>(releases), backStack)
    }
}
