package app.lembretes.util

import app.lembretes.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionBannerTest {
    private val now = 1_000L
    private val withFutureReminder = listOf(Task(id = 1, title = "a", dueAt = now + 1))
    private val withoutFutureReminder = listOf(Task(id = 1, title = "a", dueAt = now - 1), Task(id = 2, title = "b"))

    @Test
    fun `sem lembrete no futuro não mostra aviso`() =
        assertNull(bannerFor(withoutFutureReminder, now, notificationsEnabled = false, exactAlarmsAllowed = false))

    @Test
    fun `notificações bloqueadas mostram o aviso de notificações`() =
        assertEquals(
            Banner.NOTIFICATIONS,
            bannerFor(withFutureReminder, now, notificationsEnabled = false, exactAlarmsAllowed = true),
        )

    @Test
    fun `faltando as duas permissões o aviso de notificações vem primeiro`() =
        assertEquals(
            Banner.NOTIFICATIONS,
            bannerFor(withFutureReminder, now, notificationsEnabled = false, exactAlarmsAllowed = false),
        )

    @Test
    fun `alarme exato negado mostra o aviso de atraso`() =
        assertEquals(
            Banner.EXACT_ALARM,
            bannerFor(withFutureReminder, now, notificationsEnabled = true, exactAlarmsAllowed = false),
        )

    @Test
    fun `com tudo liberado não mostra aviso`() =
        assertNull(bannerFor(withFutureReminder, now, notificationsEnabled = true, exactAlarmsAllowed = true))
}
