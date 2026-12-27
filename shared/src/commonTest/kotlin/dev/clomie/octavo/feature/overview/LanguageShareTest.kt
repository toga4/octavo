package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.repository.Language
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageShareTest {
    @Test
    fun showsShareOfEachLanguage() =
        assertEquals(listOf("Kotlin 84.1%", "HTML 15.9%"), shares("Kotlin" to 841L, "HTML" to 159L))

    /** 切り捨てると 0.0% になる言語は、名前を見せずにまとめる */
    @Test
    fun gathersSmallLanguages() =
        assertEquals(
            listOf("Go 99.7%", "Shell 0.2%", "Other 0.1%"),
            shares("Go" to 99_700L, "Shell" to 210L, "sed" to 45L, "HTML" to 45L),
        )

    @Test
    fun gathersManyLanguages() =
        assertEquals(
            listOf("A 20.0%", "B 18.0%", "C 16.0%", "D 14.0%", "E 12.0%", "F 10.0%", "Other 10.0%"),
            shares("A" to 20L, "B" to 18L, "C" to 16L, "D" to 14L, "E" to 12L, "F" to 10L, "G" to 6L, "H" to 4L),
        )

    /** 四捨五入で足りなくなった分を、ほかの言語があるように見せない */
    @Test
    fun ignoresRoundingError() =
        assertEquals(listOf("A 33.3%", "B 33.3%", "C 33.3%"), shares("A" to 1L, "B" to 1L, "C" to 1L))

    @Test
    fun allowsRepositoryWithoutCode() = assertEquals(emptyList(), shares())

    private fun shares(vararg sizes: Pair<String, Long>): List<String> =
        LanguageShare
            .of(sizes.map { (name, size) -> Language(name, color = null) to size }, sizes.sumOf { it.second })
            .map { "${it.language.name} ${it.text}" }
}
