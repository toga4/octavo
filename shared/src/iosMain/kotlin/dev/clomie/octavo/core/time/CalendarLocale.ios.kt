@file:OptIn(ExperimentalMaterial3Api::class)

package dev.clomie.octavo.core.time

import androidx.compose.material3.CalendarLocale
import androidx.compose.material3.ExperimentalMaterial3Api
import platform.Foundation.NSLocale

internal actual val englishCalendar: CalendarLocale = NSLocale("en_US")
