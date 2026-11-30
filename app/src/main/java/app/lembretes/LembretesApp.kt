package app.lembretes

import android.app.Application
import app.lembretes.reminder.Notifications

class LembretesApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannel(this)
    }
}
