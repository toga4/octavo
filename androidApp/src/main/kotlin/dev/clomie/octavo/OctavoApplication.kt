package dev.clomie.octavo

import android.app.Application
import dev.clomie.octavo.core.platform.AndroidPlatform

class OctavoApplication : Application() {
    val container by lazy { AppContainer(AndroidPlatform(this)) }
}
