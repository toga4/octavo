package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class DispatchScreens {
    @Test
    fun loaded() = render("dispatch", state)

    @Test
    fun light() = render("dispatch-light", state, darkTheme = false)

    @Test
    fun manyChoices() = render("dispatch-long", state.copy(workflows = listOf(LONG)))

    @Test
    fun loading() = render("dispatch-loading", DispatchUiState(REPOSITORY))

    @Test
    fun nothingToStart() = render("dispatch-empty", state.copy(workflows = emptyList()))

    @Test
    fun refused() =
        render("dispatch-refused", state.copy(progress = Progress(error = "No ref found for: search-groups")))

    private fun render(
        name: String,
        state: DispatchUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        DispatchSheet(state, file = null, onPerform = {}, onClose = {})
    }

    private val state =
        DispatchUiState(
            REPOSITORY,
            branch = "main",
            workflows =
                listOf(
                    ManualWorkflow(
                        "release.yaml",
                        "Release",
                        listOf(
                            input("bump", "上げる版", kind = options("patch", "minor", "major"), isRequired = true),
                            input("note", "変更の説明"),
                            input("dry-run", "公開せずに確かめる", kind = WorkflowInput.Kind.Toggle, default = "true"),
                        ),
                    ),
                ),
            branches = Choices(listOf("main", "search-groups").map(::NameChoice), isSearching = false),
        )

    private companion object {
        val REPOSITORY = RepositoryRef("toga4", "octavo")

        fun options(vararg values: String) = WorkflowInput.Kind.Options(values.asList())

        fun input(
            name: String,
            description: String?,
            kind: WorkflowInput.Kind = WorkflowInput.Kind.Text,
            isRequired: Boolean = false,
            default: String = "",
        ) = WorkflowInput(name, description, isRequired, default, kind)

        val LONG =
            ManualWorkflow(
                "screens.yaml",
                "Take screenshots of every screen on every supported device",
                listOf(
                    input("device", "画面を撮る端末", options("a", "b", "c", "d", "e", "f"), default = "c"),
                    input("scale", null, WorkflowInput.Kind.Number, isRequired = true),
                    input("place", "置く場所", WorkflowInput.Kind.Environment),
                    input(
                        "locale",
                        "Language",
                        options("日本語", "English", "Deutsch", "Français", "Español"),
                        isRequired = true,
                    ),
                ) +
                    List(8) {
                        input("extra-$it", "とても長い説明を付けた入力欄で、画面の幅に収まらないときは、次の行に折り返して見せる")
                    },
            )
    }
}
