package app.lembretes.util

import app.lembretes.data.Task

/** Aviso de permissão mostrado no topo da lista. */
enum class Banner { NOTIFICATIONS, EXACT_ALARM }

/**
 * Só avisa quando existe lembrete no futuro; sem isso a permissão não faz diferença.
 * Notificações bloqueadas têm prioridade sobre alarme exato negado.
 */
fun bannerFor(
    pending: List<Task>,
    now: Long,
    notificationsEnabled: Boolean,
    exactAlarmsAllowed: Boolean,
): Banner? = when {
    pending.none { shouldSchedule(it, now) } -> null
    !notificationsEnabled -> Banner.NOTIFICATIONS
    !exactAlarmsAllowed -> Banner.EXACT_ALARM
    else -> null
}
