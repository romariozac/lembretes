package app.lembretes.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.lembretes.LembretesApp

/**
 * Reagenda os lembretes quando o Android apaga ou invalida os alarmes:
 * reinício, atualização do app, mudança de hora ou fuso e liberação de alarmes exatos.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as LembretesApp).container
        launchAsync(container.appScope) { container.repository.rescheduleAll() }
    }
}
