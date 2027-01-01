package com.mradio.app

import androidx.compose.runtime.Composable
import dev.n2k02.theme.N2K02Theme
import dev.n2k02.theme.N2K02DashboardTheme

/** The live app theme now uses the shared Material 3 Expressive design system. */
@Composable
fun MRadioTheme(content: @Composable () -> Unit) {
    N2K02Theme { N2K02DashboardTheme(content = content) }
}
