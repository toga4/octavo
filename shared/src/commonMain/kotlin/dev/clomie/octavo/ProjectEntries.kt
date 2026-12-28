package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.feature.project.NewDraftViewModel
import dev.clomie.octavo.feature.project.ProjectRoute
import dev.clomie.octavo.feature.project.ProjectViewModel
import dev.clomie.octavo.feature.projects.ProjectPlace
import dev.clomie.octavo.feature.projects.ProjectsRoute
import dev.clomie.octavo.feature.projects.ProjectsViewModel

/** 利用者・organization・リポジトリの画面の、Projects のタブ */
@Composable
internal fun ProjectsEntry(
    place: ProjectPlace,
    container: AppContainer,
    navigator: Navigator,
) = ProjectsRoute(
    viewModel { ProjectsViewModel(place, container.projectsApi) },
    onOpen = { navigator.open(Route.Project(it)) },
)

@Composable
internal fun ProjectEntry(
    route: Route.Project,
    container: AppContainer,
    navigator: Navigator,
) = ProjectRoute(
    viewModel {
        ProjectViewModel(
            route.ref,
            container.projectApi,
            container.projectItemApi,
            container.sourceApi,
            route.view,
        )
    },
    viewModel { NewDraftViewModel(route.ref, container.projectApi, container.projectDrafts) },
    onBack = navigator::back,
    onOpen = navigator::open,
    onShare = container.platform::share,
)
