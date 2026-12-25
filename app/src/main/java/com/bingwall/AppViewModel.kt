package com.bingwall

import android.app.Application
import androidx.lifecycle.AndroidViewModel

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val controller = AppController(application)

    override fun onCleared() {
        controller.close()
        super.onCleared()
    }
}
