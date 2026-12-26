package dev.clomie.octavo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.SectionBar
import dev.clomie.octavo.core.design.SectionItem
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.issues.HomeDraft
import dev.clomie.octavo.feature.issues.IssuesRoute
import dev.clomie.octavo.feature.issues.IssuesViewModel
import dev.clomie.octavo.feature.issues.NewIssueViewModel
import dev.clomie.octavo.feature.pulls.PullsRoute
import dev.clomie.octavo.feature.pulls.PullsViewModel
import dev.clomie.octavo.feature.repositories.RepositoriesRoute
import dev.clomie.octavo.feature.repositories.RepositoriesViewModel

private enum class HomeSection { Pulls, Issues, Repositories, Profile }

private val Sections =
    listOf(
        SectionItem(HomeSection.Pulls, "PR", Glyph.Open),
        SectionItem(HomeSection.Issues, "Issue", Glyph.Issue),
        SectionItem(HomeSection.Repositories, "リポジトリ", Glyph.Repository),
        SectionItem(HomeSection.Profile, "自分", Glyph.Person),
    )

/** 最初の画面。PR・Issue・リポジトリの一覧と、[ownProfile] で描く自分のページを、下のタブで切り替える */
@Composable
internal fun Home(
    container: AppContainer,
    onOpen: (ItemRef) -> Unit,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenSettings: () -> Unit,
    ownProfile: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableStateOf(HomeSection.Pulls) }
    var isWritingIssue by rememberSaveable { mutableStateOf(false) }
    // 切り替えて戻ったときに、上のタブと、見ていた位置を保つ
    val holder = rememberSaveableStateHolder()
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            holder.SaveableStateProvider(section.name) {
                when (section) {
                    HomeSection.Pulls -> {
                        PullsRoute(
                            viewModel {
                                PullsViewModel(container.pullsApi, container.notes, container.pullFilter)
                            },
                            onOpen,
                            onOpenSettings,
                        )
                    }

                    HomeSection.Issues -> {
                        IssuesRoute(
                            viewModel { IssuesViewModel(container.issuesApi, container.issueFilter) },
                            viewModel {
                                NewIssueViewModel(
                                    container.newIssueApi,
                                    container.peopleApi,
                                    HomeDraft(container.issueDraft),
                                )
                            },
                            isWritingIssue,
                            onWrite = { isWritingIssue = it },
                            onOpen,
                            onOpenSettings,
                        )
                    }

                    HomeSection.Repositories -> {
                        RepositoriesRoute(
                            viewModel {
                                RepositoriesViewModel(container.repositoriesApi, container.pinnedRepositories)
                            },
                            onOpenRepository,
                            onOpenSettings,
                        )
                    }

                    HomeSection.Profile -> {
                        ownProfile(
                            Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                            ),
                        )
                    }
                }
            }
        }
        // 書いている間は、入力欄を画面の下の端に置く
        if (!isWritingIssue) SectionBar(Sections, section, onSelect = { section = it })
    }
}
