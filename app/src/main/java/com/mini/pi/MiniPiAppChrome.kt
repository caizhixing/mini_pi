package com.mini.pi

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.shared.domain.ThemeMode
import com.mini.pi.ui.theme.MiniPiColorTokens
import kotlinx.coroutines.flow.map

/**
 * FR-20：系统栏图标必须跟随 :ui 实际渲染的 ThemeMode，而不是系统夜间模式——v2 默认 DARK，
 * 若沿用系统值会在浅色系统上出现深色页面配深色图标。SYSTEM 的解析与 :ui 的 MiniPiTheme 保持一致。
 * :ui 不消费 WindowInsets（本 issue 的写权限只在 :app 模块），因此 :app 在薄壳层统一补 safeDrawing（状态栏/导航栏/IME/刘海），
 * 并绘制主题底色，避免系统栏区域露出 XML 深色基线。
 */
@Composable
internal fun MiniPiAppChrome(engine: ChatEngine, content: @Composable () -> Unit) {
    val themeMode by remember(engine) {
        engine.settings.map { it.themeMode }
    }.collectAsState(initial = ThemeMode.DARK)
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val activity = LocalContext.current as? ComponentActivity
    LaunchedEffect(activity, dark) {
        activity?.applySystemBarStyle(dark)
    }
    val background = (if (dark) MiniPiColorTokens.Dark else MiniPiColorTokens.Light).background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        content()
    }
}

/**
 * 用 [SystemBarStyle.auto] 让 enableEdgeToEdge 按解析后的主题取透明系统栏与图标明暗；
 * scrim 与框架默认值一致：API 26-28 的三键导航栏无法「透明底 + 深色图标」，需要半透明遮罩兜底。
 */
internal fun ComponentActivity.applySystemBarStyle(dark: Boolean) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(
            lightScrim = LIGHT_SCRIM,
            darkScrim = DARK_SCRIM,
            detectDarkMode = { dark },
        ),
        navigationBarStyle = SystemBarStyle.auto(
            lightScrim = LIGHT_SCRIM,
            darkScrim = DARK_SCRIM,
            detectDarkMode = { dark },
        ),
    )
}

private val LIGHT_SCRIM = Color.argb(0xe6, 0xff, 0xff, 0xff)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
