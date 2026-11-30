package app.lembretes.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")
private val FULL_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * Texto curto do horário do lembrete: "Hoje 14:30", "Amanhã 09:00", "Ontem 18:00",
 * "12/12 10:00" (mesmo ano) ou "12/12/2027 10:00" (outro ano).
 * Os rótulos ficam aqui, e não em strings.xml, para a função ser testável na JVM.
 */
fun formatDue(dueAt: Long, now: Long, zone: ZoneId): String {
    val due = Instant.ofEpochMilli(dueAt).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val time = due.format(TIME)
    return when (due.toLocalDate()) {
        today -> "Hoje $time"
        today.plusDays(1) -> "Amanhã $time"
        today.minusDays(1) -> "Ontem $time"
        else -> if (due.year == today.year) "${due.format(DAY_MONTH)} $time" else "${due.format(FULL_DATE)} $time"
    }
}

/** Horário sugerido para um lembrete novo: a próxima hora cheia. */
fun suggestedDueAt(now: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(now).atZone(zone)
        .truncatedTo(ChronoUnit.HOURS)
        .plusHours(1)
        .toInstant()
        .toEpochMilli()

/** O DatePicker do Material 3 trabalha com a meia-noite UTC do dia escolhido. */
fun toPickerDateMillis(epochMillis: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(epochMillis).atZone(zone)
        .toLocalDate()
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

/** Junta o dia vindo do DatePicker (meia-noite UTC) com hora e minuto no fuso [zone]. */
fun combineDateAndTime(pickerDateMillis: Long, hour: Int, minute: Int, zone: ZoneId): Long {
    val date = Instant.ofEpochMilli(pickerDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
}

/** Hora e minuto de um instante no fuso [zone], para iniciar o TimePicker. */
fun hourAndMinute(epochMillis: Long, zone: ZoneId): Pair<Int, Int> {
    val time = Instant.ofEpochMilli(epochMillis).atZone(zone)
    return time.hour to time.minute
}
