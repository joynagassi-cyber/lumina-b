package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.LuminaDatabase
import com.example.data.TransactionEntity
import com.example.data.TransactionRepository
import com.example.data.TransactionType
import com.example.ui.budgetAlertReached
import com.example.ui.hardLimitViolationMessage
import com.example.ui.monthBounds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
class BudgetHardLimitTest {

    private lateinit var database: LuminaDatabase
    private lateinit var repository: TransactionRepository

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TransactionRepository(
            database.transactionDao(),
            database.categoryDao(),
            database.budgetDao(),
            database.cashRegisterDao(),
            database.churchProfileDao(),
            database.memberDao(),
            database.userDao(),
            database.projectDao(),
            database = database
        )
    }

    @After
    fun closeDb() {
        database.close()
    }

    private fun midMonth(day: Int = 15): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun monthKey(timestamp: Long): String =
        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.FRANCE).format(java.util.Date(timestamp))

    @Test
    fun un_plafond_strict_refuse_la_depense_qui_le_depasserait() = runBlocking {
        val timestamp = midMonth()
        repository.saveBudgetConstraint(
            categoryName = "Carburant",
            amountCents = 100_000,
            monthYearKey = monthKey(timestamp),
            alertThresholdPercent = 80,
            isHardLimit = true
        )
        repository.insert(
            TransactionEntity(
                title = "Plein 1",
                type = TransactionType.EXPENSE,
                amountCents = 70_000,
                category = "Carburant",
                timestamp = timestamp
            )
        )

        // 70 000 + 40 000 > 100 000 : refusée avec un message explicite
        val refused = hardLimitViolationMessage(
            repository = repository,
            category = "Carburant",
            type = TransactionType.EXPENSE,
            timestamp = timestamp,
            amountCents = 40_000,
            replacing = null
        )
        assertNotNull(refused)
        assertTrue(refused!!.contains("Plafond strict dépassé"))
        assertTrue(refused.contains("Carburant"))

        // 70 000 + 30 000 = 100 000 : acceptée
        assertNull(
            hardLimitViolationMessage(
                repository = repository,
                category = "Carburant",
                type = TransactionType.EXPENSE,
                timestamp = timestamp,
                amountCents = 30_000,
                replacing = null
            )
        )

        // Les entrées ne sont jamais bloquées par le plafond strict.
        assertNull(
            hardLimitViolationMessage(
                repository = repository,
                category = "Carburant",
                type = TransactionType.INCOME,
                timestamp = timestamp,
                amountCents = 5_000_000,
                replacing = null
            )
        )
    }

    @Test
    fun modifier_une_ecriture_ne_compte_pas_deux_fois_la_meme_depense() = runBlocking {
        val timestamp = midMonth()
        repository.saveBudgetConstraint(
            categoryName = "Carburant",
            amountCents = 100_000,
            monthYearKey = monthKey(timestamp),
            isHardLimit = true
        )
        val existing = TransactionEntity(
            id = 1,
            title = "Plein",
            type = TransactionType.EXPENSE,
            amountCents = 90_000,
            category = "Carburant",
            timestamp = timestamp
        )
        repository.insert(existing)
        val stored = database.transactionDao().getAllTransactions().first().single()

        // Porter la même écriture à 100 000 reste dans le plafond.
        assertNull(
            hardLimitViolationMessage(
                repository = repository,
                category = "Carburant",
                type = TransactionType.EXPENSE,
                timestamp = timestamp,
                amountCents = 100_000,
                replacing = stored
            )
        )
        // La porter à 110 000 dépasse.
        assertNotNull(
            hardLimitViolationMessage(
                repository = repository,
                category = "Carburant",
                type = TransactionType.EXPENSE,
                timestamp = timestamp,
                amountCents = 110_000,
                replacing = stored
            )
        )
    }

    @Test
    fun un_budget_sans_plafond_strict_accepte_le_depassement() = runBlocking {
        val timestamp = midMonth()
        repository.saveBudgetConstraint(
            categoryName = "Électricité",
            amountCents = 50_000,
            monthYearKey = monthKey(timestamp),
            isHardLimit = false
        )

        assertNull(
            hardLimitViolationMessage(
                repository = repository,
                category = "Électricité",
                type = TransactionType.EXPENSE,
                timestamp = timestamp,
                amountCents = 90_000,
                replacing = null
            )
        )
    }

    @Test
    fun les_contre_ecritures_ne_sont_pas_comptees_dans_le_plafond_strict() = runBlocking {
        val timestamp = midMonth()
        val (start, end) = monthBounds(Calendar.getInstance().apply { timeInMillis = timestamp })
        repository.insert(
            TransactionEntity(
                title = "Dépense annulée",
                type = TransactionType.EXPENSE,
                amountCents = 40_000,
                category = "Carburant",
                timestamp = timestamp,
                isCancelled = true
            )
        )
        repository.insert(
            TransactionEntity(
                title = "Virement",
                type = TransactionType.EXPENSE,
                amountCents = 30_000,
                category = "Carburant",
                timestamp = timestamp,
                transferGroupId = "transfer-1"
            )
        )

        assertEquals(0L, repository.sumActiveExpenseForCategory("Carburant", start, end))

        repository.insert(
            TransactionEntity(
                title = "Plein actif",
                type = TransactionType.EXPENSE,
                amountCents = 12_000,
                category = "Carburant",
                timestamp = timestamp
            )
        )
        assertEquals(12_000L, repository.sumActiveExpenseForCategory("Carburant", start, end))
    }

    @Test
    fun le_seuil_d_alerte_est_respecte_sans_declencher_sur_un_depassement() {
        // Seuil à 70 % : 69 % reste sous le seuil, 70 % l'atteint.
        assertFalse(budgetAlertReached(spentCents = 69_000, ceilingCents = 100_000, thresholdPercent = 70))
        assertTrue(budgetAlertReached(spentCents = 70_000, ceilingCents = 100_000, thresholdPercent = 70))
        // Un dépassement est signalé par isExceeded, pas par l'alerte de seuil.
        assertFalse(budgetAlertReached(spentCents = 120_000, ceilingCents = 100_000, thresholdPercent = 80))
        // Un seuil hors bornes est normalisé.
        assertTrue(budgetAlertReached(spentCents = 100, ceilingCents = 100, thresholdPercent = 0))
        assertFalse(budgetAlertReached(spentCents = 0, ceilingCents = 0, thresholdPercent = 80))
    }
}
