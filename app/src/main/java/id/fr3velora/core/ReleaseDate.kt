package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue


internal object ReleaseDate {
    private val MONTHS = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )
    private val PATTERN = Regex("""(\d{4})\.(\d{2})\.(\d{2})(?:\.\d{1,2})?""")

    fun format(versionName: String): String {
        val m = PATTERN.matchEntire(versionName) ?: return versionName
        val (year, month, day) = m.destructured
        val monthName = MONTHS.getOrNull(month.toInt() - 1) ?: return versionName
        return "${day.toInt()} $monthName $year"
    }
}
