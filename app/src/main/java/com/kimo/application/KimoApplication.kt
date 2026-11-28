package com.kimo.application

import android.app.Application

class KimoApplication : Application() {
    val container: KimoContainer by lazy { KimoContainer(this) }
}
