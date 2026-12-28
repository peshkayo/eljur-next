package dev.eljurx.ui.marks

import dev.eljurx.data.EljurRepository
import dev.eljurx.data.MarkItem
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

private val gradeValue = Regex("[1-5][+−-]?")

internal class GradeStatistics(marks: List<MarkItem>) {
    private val grades = marks.mapNotNull { mark ->
        if (mark.absent || mark.isDebt) return@mapNotNull null
        val value = mark.value.trim().takeIf(gradeValue::matches) ?: return@mapNotNull null
        val weight = mark.weight ?: 1.0
        Grade(
            value = value.first().digitToInt(),
            weight = weight.takeIf { it.isFinite() && it >= 0 }?.let(BigDecimal::valueOf)
                ?: BigDecimal.ZERO,
            date = mark.gradeDate(),
        )
    }

    val count = grades.size
    val distribution = grades.groupingBy { it.value }.eachCount()
    private val totals = grades.fold(Totals(), Totals::add)
    val average = totals.average
    val history: List<GradePoint> = buildList {
        var running = Totals()
        val byDate = grades.filter { it.date != null && it.weight.signum() > 0 }
            .groupBy { requireNotNull(it.date) }.toSortedMap()
        for ((date, dayGrades) in byDate) {
            running = dayGrades.fold(running, Totals::add)
            add(GradePoint(date, requireNotNull(running.average)))
        }
    }

    fun projectedAverage(grade: Int, weight: BigDecimal, count: Int): BigDecimal {
        return requireNotNull(totals.add(Grade(grade, weight * count.toBigDecimal())).average)
    }

    fun gradesNeeded(grade: Int, weight: BigDecimal, target: BigDecimal): BigInteger? {
        val deficit = target * totals.weight - totals.points
        if (average != null && deficit.signum() <= 0) return BigInteger.ZERO
        val margin = grade.toBigDecimal() - target
        if (average == null && margin.signum() >= 0) return BigInteger.ONE
        if (margin.signum() <= 0) return null
        return deficit.divide(weight * margin, 0, RoundingMode.CEILING).toBigIntegerExact()
    }
}

internal data class GradePoint(val date: LocalDate, val average: BigDecimal)

private data class Grade(val value: Int, val weight: BigDecimal, val date: LocalDate? = null)

private data class Totals(val points: BigDecimal = BigDecimal.ZERO, val weight: BigDecimal = BigDecimal.ZERO) {
    val average: BigDecimal?
        get() = if (weight.signum() == 0) null else points.divide(weight, MathContext.DECIMAL128)

    fun add(grade: Grade) = Totals(points + grade.value.toBigDecimal() * grade.weight, weight + grade.weight)
}

private fun MarkItem.gradeDate(): LocalDate? {
    val key = EljurRepository.dateSortKey(date) ?: return null
    return try {
        LocalDate.parse(key, DateTimeFormatter.BASIC_ISO_DATE)
    } catch (_: DateTimeParseException) {
        null
    }
}
