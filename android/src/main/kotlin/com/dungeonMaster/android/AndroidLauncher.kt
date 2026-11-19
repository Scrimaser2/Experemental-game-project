package com.dungeonMaster.android

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.dungeonMaster.Main

/** Starts the shared Kotlin game on Android. */
class AndroidLauncher : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val configuration = AndroidApplicationConfiguration().apply { useImmersiveMode = true }
        initialize(Main(), configuration)
    }
}
