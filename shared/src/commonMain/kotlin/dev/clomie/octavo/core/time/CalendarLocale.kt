@file:OptIn(ExperimentalMaterial3Api::class)

package dev.clomie.octavo.core.time

import androidx.compose.material3.CalendarLocale
import androidx.compose.material3.ExperimentalMaterial3Api

/** Material のカレンダーで、月と曜日を英語で書く。指定しないと、画面のほかの文が英語でも、端末の言語で書く */
internal expect val englishCalendar: CalendarLocale
