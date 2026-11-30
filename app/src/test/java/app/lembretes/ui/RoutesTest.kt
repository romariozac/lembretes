package app.lembretes.ui

import app.lembretes.AppIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutesTest {
    @Test
    fun `botão mais do widget abre nova tarefa`() =
        assertEquals("edit/0", Routes.fromIntent(AppIntents.ACTION_NEW_TASK, -1L))

    @Test
    fun `tocar numa tarefa abre a edição dela`() =
        assertEquals("edit/42", Routes.fromIntent(AppIntents.ACTION_OPEN_TASK, 42L))

    @Test
    fun `abrir tarefa sem id só abre o app`() =
        assertNull(Routes.fromIntent(AppIntents.ACTION_OPEN_TASK, -1L))

    @Test
    fun `abrir pelo ícone do app não muda de tela`() {
        assertNull(Routes.fromIntent("android.intent.action.MAIN", 42L))
        assertNull(Routes.fromIntent(null, -1L))
    }
}
