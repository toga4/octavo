package dev.clomie.octavo.feature.licenses

import dev.clomie.octavo.ViewModelTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LicensesViewModelTest : ViewModelTest() {
    private val ktor = Software("io.ktor", "3.6.3", "Apache-2.0", listOf("apache.txt"))
    private val mermaid = Software("mermaid", "13.0.0", "MIT", listOf("mermaid.txt", "notices.txt"))
    private val files =
        mapOf(
            "files/licenses/software.json" to
                """[{"name": "io.ktor", "version": "3.6.3", "license": "Apache-2.0", "texts": ["apache.txt"]},
                    {"name": "mermaid", "version": "13.0.0", "license": "MIT", "texts": ["mermaid.txt", "notices.txt"]}]""",
            "apache.txt" to "Apache License",
            "mermaid.txt" to "The MIT License",
            "notices.txt" to "Third-party notices",
        )

    @Test
    fun opensOneTextAtATime() =
        runTest {
            val viewModel = LicensesViewModel { files.getValue(it).encodeToByteArray() }
            assertEquals(listOf(ktor, mermaid), viewModel.state.first { it.software.isNotEmpty() }.software)

            viewModel.toggle(ktor)
            assertEquals(
                listOf("Apache License"),
                viewModel.state
                    .first { it.opened != null }
                    .opened
                    ?.paragraphs,
            )
            viewModel.toggle(mermaid)

            assertEquals(
                listOf("The MIT License", "Third-party notices"),
                viewModel.state
                    .first { it.opened?.software == mermaid }
                    .opened
                    ?.paragraphs,
            )
            viewModel.toggle(mermaid)
            assertNull(viewModel.state.value.opened)
        }

    /** 元の文が決まった文字数で入れた改行を外し、画面の幅で折り返す */
    @Test
    fun joinsLinesOfParagraph() =
        assertEquals(
            listOf("Copyright (c) Hana", "SIL OPEN FONT LICENSE", "Permission is hereby granted, free of charge."),
            paragraphsOf(
                "Copyright (c) Hana\r\n\r\n-----------\nSIL OPEN FONT LICENSE\n-----------\n\n\n" +
                    "   Permission is hereby  granted,\n   free of charge.\n",
            ),
        )
}
