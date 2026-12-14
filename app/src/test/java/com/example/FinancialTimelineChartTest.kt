package com.example

import com.example.data.TransactionEntity
import com.example.data.TransactionType
import com.example.ui.components.buildDailyTimelinePoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FinancialTimelineChartTest {
    private val dayKey = SimpleDateFormat("yyyyMMdd", Locale.FRANCE)

    private fun dayAt(day: Int, hour: Int = 12): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, day, hour, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun le_graphique_ignore_les_ecritures_annulees_et_leurs_contre_ecritures() {
        val transactions = listOf(
            TransactionEntity(
                title = "Offrande",
                type = TransactionType.INCOME,
                amountCents = 50_000,
                category = "Offrandes",
                timestamp = dayAt(2)
            ),
            TransactionEntity(
                title = "Dépense annulée",
                type = TransactionType.EXPENSE,
                amountCents = 12_000,
                category = "Carburant",
                timestamp = dayAt(3),
                isCancelled = true
            ),
            TransactionEntity(
                title = "Contre-écriture",
                type = TransactionType.INCOME,
                amountCents = 12_000,
                category = "Carburant",
                timestamp = dayAt(3),
                reversalOfUid = "uid-original"
            ),
            TransactionEntity(
                title = "Achat",
                type = TransactionType.EXPENSE,
                amountCents = 8_000,
                category = "Carburant",
                timestamp = dayAt(4)
            )
        )

        val points = buildDailyTimelinePoints(transactions, dayKey)

        assertEquals(2, points.size)
        assertEquals("20261102", dayKey.format(Date(points[0].timestamp)))
        assertEquals(50_000L, points[0].incomeCents)
        assertEquals(0L, points[0].expenseCents)
        assertEquals(50_000L, points[0].cumulativeBalanceCents)
        assertEquals(8_000L, points[1].expenseCents)
        assertEquals(42_000L, points[1].cumulativeBalanceCents)
    }

    @Test
    fun un_journal_uniquement_neutralise_ne_produit_aucun_point() {
        val transactions = listOf(
            TransactionEntity(
                title = "Annulée",
                type = TransactionType.EXPENSE,
                amountCents = 1_000,
                category = "Divers",
                timestamp = dayAt(1),
                isCancelled = true
            )
        )

        assertTrue(buildDailyTimelinePoints(transactions, dayKey).isEmpty())
    }
}
