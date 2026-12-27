package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.markdown.MarkdownImage.Length
import kotlin.test.Test
import kotlin.test.assertEquals

class ImageReaderTest {
    @Test
    fun readsSizeAndLink() {
        // GitHub は、リンクの無い画像を、画像そのものへのリンクで囲む
        assertEquals(
            listOf(MarkdownImage(URL, "画面", width = Length.Dp(320), height = 640)),
            images("""<a href="$URL"><img width="320" height="640" alt="画面" src="$URL"></a>"""),
        )
        assertEquals(
            listOf(MarkdownImage(URL, "Image", width = Length.Fraction(0.5f), link = "https://example.com/")),
            images("""<a href="https://example.com/"><img width="50%" src="$URL"></a>"""),
        )
        assertEquals(listOf(MarkdownImage(URL, "Image")), images("""<img width="x" height="auto" src="$URL">"""))
        assertEquals(emptyList(), images("""<img src="data:image/png;base64,AAAA">"""))
    }

    @Test
    fun readsImageForDarkTheme() {
        val image =
            images(
                """<picture><source media="(prefers-color-scheme: light)" srcset="https://example.com/light.png">
                <source media="(prefers-color-scheme: dark)" srcset="https://example.com/dark.png 2x">
                <img src="$URL"></picture>""",
            ).single()

        assertEquals("https://example.com/dark.png", image.urlFor(isDark = true))
        assertEquals(URL, image.urlFor(isDark = false))
    }

    /** 絵文字は文の中に残し、ほかの画像は文から分ける */
    @Test
    fun splitsImagesFromText() {
        val emoji = """<img class="emoji" alt=":octocat:" src="$URL" height="20" width="20">"""
        val images = """<img src="$URL"><br>${"\n"}<img src="$URL">"""
        val blocks = readMarkdown("""<p align="center">前 $emoji の文 $images 後</p>""")

        assertEquals(
            listOf("前 :octocat: の文", "2", "後"),
            blocks.map { block ->
                when (block) {
                    is MarkdownBlock.Paragraph -> block.text.joinToString("") { it.text }
                    is MarkdownBlock.Images -> "${block.images.size}"
                    else -> error(block)
                }
            },
        )
        assertEquals(MarkdownAlignment.Center, (blocks[1] as MarkdownBlock.Images).alignment)
    }

    /** 読み直すたびに変わる期限と署名を、同じ画像かどうかの判定に使わない */
    @Test
    fun ignoresSignatureOfAttachment() {
        val attachment = "https://private-user-images.githubusercontent.com/1/2.png"

        assertEquals(attachment, imageKey("$attachment?jwt=a"))
        assertEquals("https://example.com/a.png?size=40", imageKey("https://example.com/a.png?size=40"))
    }

    private fun images(html: String) = readMarkdown(html).filterIsInstance<MarkdownBlock.Images>().flatMap { it.images }

    private companion object {
        const val URL = "https://example.com/a.png"
    }
}
