package com.example

import com.example.ui.closingDateLabel
import com.example.ui.isTransactionLocked
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionClosureTest {
    @Test
    fun la_cloture_verrouille_la_borne_et_toutes_les_ecritures_anterieures() {
        val closedUntil = 1_800_000_000_000L

        assertTrue(isTransactionLocked(closedUntil - 1L, closedUntil))
        assertTrue(isTransactionLocked(closedUntil, closedUntil))
        assertFalse(isTransactionLocked(closedUntil + 1L, closedUntil))
        assertFalse(isTransactionLocked(closedUntil - 1L, 0L))
    }

    @Test
    fun le_message_de_cloture_affiche_la_date_reelle_de_fin_de_mois() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.FEBRUARY, 28, 23, 59, 59)
            set(java.util.Calendar.MILLISECOND, 999)
        }

        val label = closingDateLabel(cal.timeInMillis)

        assertTrue(label.contains("28"))
        assertTrue(label.contains("février", ignoreCase = true))
        assertTrue(label.contains("2026"))
        assertFalse(label.contains("31"))
    }
}
