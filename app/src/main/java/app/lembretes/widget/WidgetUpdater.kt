package app.lembretes.widget

/** Pede ao widget da tela inicial que se redesenhe. */
interface WidgetUpdater {
    suspend fun update()
}
