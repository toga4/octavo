package dev.clomie.octavo.feature.licenses

import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class LicensesScreens {
    private val software =
        listOf(
            Software("androidx.activity", "1.12.0", "Apache-2.0", emptyList()),
            Software("androidx.annotation:annotation", "1.11.0", "Apache-2.0", emptyList()),
            Software("com.google.guava:guava", "32.0.1-android", "Apache-2.0", emptyList()),
            Software("Hack", license = "MIT, Bitstream Vera", texts = emptyList()),
            Software("HackGen", license = "OFL-1.1", texts = emptyList()),
            Software("io.coil-kt.coil3", "3.7.0", "Apache-2.0", emptyList()),
            Software("Mermaid", "13.0.0", "MIT", emptyList()),
            Software("org.jetbrains.androidx.navigationevent", "1.1.0", "Apache-2.0", emptyList()),
            Software("org.slf4j", "2.0.20", "MIT", emptyList()),
        )
    private val opened =
        OpenedLicense(
            software[6],
            listOf(
                "The MIT License (MIT)",
                "Copyright (c) 2014 - 2022 Knut Sveidqvist",
                "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
                    "associated documentation files (the \"Software\"), to deal in the Software without restriction, " +
                    "including without limitation the rights to use, copy, modify, merge, publish, distribute, " +
                    "sublicense, and/or sell copies of the Software.",
            ),
        )

    @Test
    fun licenses() = render("licenses", LicensesUiState(software))

    @Test
    fun opened() = render("licenses-opened", LicensesUiState(software, opened))

    @Test
    fun light() = render("licenses-light", LicensesUiState(software, opened), darkTheme = false)

    private fun render(
        name: String,
        state: LicensesUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) { LicensesScreen(state, onToggle = {}, onBack = {}) }
}
