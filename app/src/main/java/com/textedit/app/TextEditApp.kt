package com.textedit.app

import android.app.Application
import com.textedit.app.data.SettingsRepository

class TextEditApp : Application() {
    val settings by lazy { SettingsRepository(this) }
}
