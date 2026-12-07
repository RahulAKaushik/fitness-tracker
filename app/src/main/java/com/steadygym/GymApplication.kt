package com.steadygym

import android.app.Application
import com.steadygym.data.GymRepository

class GymApplication : Application() {
    val repository by lazy { GymRepository(this) }
}
