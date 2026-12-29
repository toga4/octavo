package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageChangeTest {
    private val pull = PullRequestRef("toga4", "octavo", 42)
    private val state = DiffUiState(DiffSubject.Pull(pull), headCommit = "head", baseCommit = "base")

    @Test
    fun comparesRenamedImage() =
        assertEquals(
            ImageChange(place("base", "old.png"), place("head", "a.png")),
            state.imageChangeOf(image(DiffFile.Change.Modified, previousPath = "old.png")),
        )

    /** 足した画像には前が、消した画像には後が無い */
    @Test
    fun showsOneSide() {
        assertEquals(ImageChange(null, place("head", "a.png")), state.imageChangeOf(image(DiffFile.Change.Added)))
        assertEquals(ImageChange(place("base", "a.png"), null), state.imageChangeOf(image(DiffFile.Change.Removed)))
    }

    /** SVG は、文の差分で見せる */
    @Test
    fun ignoresFilesWithoutImage() {
        val image = image(DiffFile.Change.Modified)

        assertNull(state.imageChangeOf(image.copy(path = "a.zip")))
        assertNull(state.imageChangeOf(image.copy(path = "a.svg", hunks = parsePatch("@@ -1 +1 @@\n-a\n+b"))))
    }

    private fun place(
        commit: String,
        path: String,
    ) = CodePlace(pull.repository, commit, path)

    private fun image(
        change: DiffFile.Change,
        previousPath: String? = null,
    ) = DiffFile("a.png", previousPath, FileKind.Source, 0, 0, change, hunks = null)
}
