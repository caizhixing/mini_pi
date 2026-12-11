package com.mini.pi

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.mini.pi.device.CapabilityCenterViewModel
import com.mini.pi.device.CapabilityIntent
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.domain.ThemeMode
import com.mini.pi.ui.LocalCapabilityCenterOpener
import com.mini.pi.ui.MiniPiApp
import com.mini.pi.ui.device.CapabilityCenterScreen
import com.mini.pi.ui.theme.MiniPiTheme
import kotlinx.coroutines.flow.map

/**
 * Android 薄壳：只做进程级 engine 装配与窗口外观，界面、状态与返回键语义都由 :ui 的 [MiniPiApp] 持有。
 * D-v2-17：与 v1 一致，Activity 销毁时不调用 engine.close()，进行中的对话跨旋转存活。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 首帧与 XML 深色基线一致；MiniPiAppChrome 在主题解析完成后再用 SystemBarStyle 校正（FR-20）。
        applySystemBarStyle(dark = true)
        setContent {
            var capabilityCenterOpen by rememberSaveable { mutableStateOf(false) }
            val themeMode by remember(container.engine) {
                container.engine.settings.map { it.themeMode }
            }.collectAsState(initial = ThemeMode.DARK)
            CompositionLocalProvider(
                LocalCapabilityCenterOpener provides { capabilityCenterOpen = true },
            ) {
                MiniPiAppChrome(engine = container.engine) {
                    if (capabilityCenterOpen) {
                        MiniPiTheme(themeMode = themeMode) {
                            CapabilityCenterRoute(
                                viewModel = container.capabilityCenterViewModel,
                                onBack = { capabilityCenterOpen = false },
                            )
                        }
                    } else {
                        MiniPiApp(container.engine)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        container.capabilityCenterViewModel.onResume()
    }

    private val container: AppContainer
        get() = (application as MiniPiApplication).container
}

@Composable
private fun CapabilityCenterRoute(viewModel: CapabilityCenterViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            keepTreePermission(context, uri, viewModel)
        }
    }
    BackHandler(onBack = onBack)
    CapabilityCenterScreen(
        rows = state.rows,
        onOpenSettings = { capability ->
            when {
                capability == Capability.SAF_TREE -> treeLauncher.launch(null)
                state.rows.none { it.capability == capability && it.opensSettings } -> Unit
                else -> openSettings(context, capability)
            }
        },
        onBack = onBack,
    )
}

private fun keepTreePermission(context: Context, uri: Uri, viewModel: CapabilityCenterViewModel) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try {
        context.contentResolver.takePersistableUriPermission(uri, flags)
    } catch (_: SecurityException) {
        // 个别 DocumentProvider 只授予读权限；保持未授权，回到本页重新选择。
    }
    viewModel.onResume()
}

private fun openSettings(context: Context, capability: Capability) {
    val target = CapabilityIntent.intentFor(capability, context.packageName) ?: return
    val started = try {
        context.startActivity(target)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
    if (!started) {
        context.startActivity(CapabilityIntent.fallbackIntent(context.packageName))
    }
}
