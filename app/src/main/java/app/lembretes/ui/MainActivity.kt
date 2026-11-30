package app.lembretes.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.lembretes.AppIntents
import app.lembretes.LembretesApp
import app.lembretes.ui.theme.LembretesTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val requestedRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LembretesApp).container
        if (savedInstanceState == null) handleIntent(intent)
        // Rede de segurança: garante os alarmes agendados sempre que o app abre.
        lifecycleScope.launch { container.repository.rescheduleAll() }
        setContent {
            LembretesTheme {
                LembretesNavHost(container = container, requestedRoute = requestedRoute)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        requestedRoute.value = Routes.fromIntent(
            intent.action,
            intent.getLongExtra(AppIntents.EXTRA_TASK_ID, -1L),
        )
    }
}
