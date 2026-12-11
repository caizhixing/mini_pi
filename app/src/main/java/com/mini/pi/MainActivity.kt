package com.mini.pi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mini.pi.ui.MiniPiApp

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
            MiniPiAppChrome(engine = container.engine) {
                MiniPiApp(container.engine)
            }
        }
    }

    private val container: AppContainer
        get() = (application as MiniPiApplication).container
}
