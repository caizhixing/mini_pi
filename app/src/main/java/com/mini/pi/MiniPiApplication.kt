package com.mini.pi

import android.app.Application

/**
 * 容器挂在 Application 上：旋转只重建 Activity，引擎与进行中的本轮对话必须跨重建存活。
 */
class MiniPiApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
