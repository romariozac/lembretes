package app.lembretes.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DueFormatTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val now = at(2026, 11, 30, 10, 0)

    @Test
    fun `mesmo dia mostra Hoje`() =
        assertEquals("Hoje 14:30", formatDue(at(2026, 11, 30, 14, 30), now, zone))

    @Test
    fun `dia seguinte mostra Amanhã`() =
        assertEquals("Amanhã 09:00", formatDue(at(2026, 12, 1, 9, 0), now, zone))

    @Test
    fun `dia anterior mostra Ontem`() =
        assertEquals("Ontem 18:00", formatDue(at(2026, 11, 29, 18, 0), now, zone))

    @Test
    fun `outro dia do mesmo ano mostra dia e mês`() =
        assertEquals("12/12 10:00", formatDue(at(2026, 12, 12, 10, 0), now, zone))

    @Test
    fun `outro ano mostra a data completa`() =
        assertEquals("12/12/2027 10:00", formatDue(at(2027, 12, 12, 10, 0), now, zone))

    @Test
    fun `usa o fuso informado`() {
        val due = at(2026, 11, 30, 23, 30) // 02:30 do dia 1º em UTC
        assertEquals("Hoje 23:30", formatDue(due, now, zone))
        assertEquals("Amanhã 02:30", formatDue(due, now, ZoneOffset.UTC))
    }

    @Test
    fun `sugestão é a próxima hora cheia`() =
        assertEquals(at(2026, 11, 30, 11, 0), suggestedDueAt(at(2026, 11, 30, 10, 17), zone))

    @Test
    fun `sugestão perto da meia-noite vai para o dia seguinte`() =
        assertEquals(at(2026, 12, 1, 0, 0), suggestedDueAt(at(2026, 11, 30, 23, 40), zone))

    @Test
    fun `data do seletor é a meia-noite UTC do dia local`() =
        assertEquals(
            Instant.parse("2026-11-30T00:00:00Z").toEpochMilli(),
            toPickerDateMillis(at(2026, 11, 30, 22, 0), zone),
        )

    @Test
    fun `junta o dia do seletor com a hora local`() =
        assertEquals(
            at(2026, 12, 12, 14, 30),
            combineDateAndTime(Instant.parse("2026-12-12T00:00:00Z").toEpochMilli(), 14, 30, zone),
        )

    @Test
    fun `separa hora e minuto no fuso local`() =
        assertEquals(14 to 30, hourAndMinute(at(2026, 11, 30, 14, 30), zone))
}
