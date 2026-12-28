package dev.eljurx.ui.marks

import dev.eljurx.data.MarkItem
import java.math.BigInteger
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GradeStatisticsTest {
    @Test
    fun usesFractionalWeightsAndIgnoresServiceMarks() {
        val stats = GradeStatistics(
            listOf(
                mark("5-", weight = 1.5),
                mark("3"),
                mark("2", weight = 0.0),
                mark("5").copy(absent = true),
                mark("4").copy(isDebt = true),
                mark("10"),
                mark("зачёт"),
            ),
        )

        assertEquals(4.2, stats.average!!.toDouble(), 0.0)
        assertEquals(3, stats.count)
        assertEquals(mapOf(5 to 1, 3 to 1, 2 to 1), stats.distribution)
    }

    @Test
    fun combinesMarksOnTheSameDayAndKeepsUndatedGradesInTheOverallAverage() {
        val stats = GradeStatistics(
            listOf(
                mark("5", "2026-10-12"),
                mark("4", "30.09.2026", weight = 2.0),
                mark("2", "20260930"),
                mark("2", "2026-02-31"),
            ),
        )

        assertEquals(listOf(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 12)),
            stats.history.map { it.date })
        assertEquals(listOf(10.0 / 3, 3.75), stats.history.map { it.average.toDouble() })
        assertEquals(3.4, stats.average!!.toDouble(), 0.0)
    }

    @Test
    fun calculatesExactMinimumWithDecimalWeights() {
        val stats = GradeStatistics(listOf(mark("4", weight = 0.3)))
        val weight = "0.1".toBigDecimal()

        assertEquals(4.5, stats.projectedAverage(5, weight, 3).toDouble(), 0.0)
        assertEquals(BigInteger.valueOf(3), stats.gradesNeeded(5, weight, "4.5".toBigDecimal()))
        assertEquals(BigInteger.valueOf(4), stats.gradesNeeded(5, weight, "4.5001".toBigDecimal()))
        assertNull(stats.gradesNeeded(5, weight, "5".toBigDecimal()))
        assertEquals(BigInteger.ZERO, stats.gradesNeeded(2, weight, "4".toBigDecimal()))
    }

    @Test
    fun canStartFromAnEmptyWeightedAverage() {
        val stats = GradeStatistics(listOf(mark("3", weight = 0.0), mark("1", weight = Double.NaN)))

        assertNull(stats.average)
        assertEquals(emptyList<GradePoint>(), stats.history)
        assertEquals(5.0, stats.projectedAverage(5, "2".toBigDecimal(), 2).toDouble(), 0.0)
        assertEquals(BigInteger.ONE, stats.gradesNeeded(5, "2".toBigDecimal(), "5".toBigDecimal()))
        assertNull(stats.gradesNeeded(4, "2".toBigDecimal(), "4.5".toBigDecimal()))
    }

    private fun mark(value: String, date: String = "2026-09-01", weight: Double? = null) =
        MarkItem(value, date, comment = "", absent = false, weight = weight)
}
