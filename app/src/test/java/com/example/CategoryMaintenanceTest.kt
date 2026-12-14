package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BudgetEntity
import com.example.data.CategoryEntity
import com.example.data.LuminaDatabase
import com.example.data.TransactionEntity
import com.example.data.TransactionRepository
import com.example.data.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class CategoryMaintenanceTest {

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
    @Throws(IOException::class)
    fun closeDb() {
        database.close()
    }

    @Test
    fun renommer_vers_une_categorie_existante_ne_plante_pas_et_fusionne() = runBlocking {
        repository.insertCategory(CategoryEntity(name = "Carburant", type = TransactionType.EXPENSE))
        repository.insertCategory(CategoryEntity(name = "Transport", type = TransactionType.EXPENSE))
        repository.insert(
            TransactionEntity(
                title = "Plein",
                type = TransactionType.EXPENSE,
                amountCents = 12_000,
                category = "Carburant"
            )
        )
        repository.saveBudgetConstraint("Carburant", 50_000, "2026-11")
        repository.saveBudgetConstraint("Transport", 30_000, "2026-11")

        val source = repository.getCategoryByName("Carburant")!!
        repository.updateCategoryWithRename(
            source.copy(name = "Transport", updatedAt = System.currentTimeMillis()),
            previousName = "Carburant"
        )

        val transactions = database.transactionDao().getAllTransactions().first()
        assertEquals(1, transactions.size)
        assertEquals("Transport", transactions.single().category)

        val budgets = database.budgetDao().getBudgetsForPeriod("2026-11").first()
        assertEquals(1, budgets.size)
        assertEquals("Transport", budgets.single().categoryName)
        assertEquals(30_000L, budgets.single().amountCents)
        assertNotNull(repository.getCategoryByName("Transport"))
    }

    @Test
    fun renommer_une_categorie_conserve_les_mois_sans_conflit() = runBlocking {
        repository.insertCategory(CategoryEntity(name = "Eau", type = TransactionType.EXPENSE))
        repository.insertCategory(CategoryEntity(name = "Électricité", type = TransactionType.EXPENSE))
        repository.saveBudgetConstraint("Eau", 10_000, "2026-10")
        repository.saveBudgetConstraint("Eau", 15_000, "2026-11")
        repository.saveBudgetConstraint("Électricité", 40_000, "2026-11")

        val source = repository.getCategoryByName("Eau")!!
        repository.updateCategoryWithRename(
            source.copy(name = "Électricité", updatedAt = System.currentTimeMillis()),
            previousName = "Eau"
        )

        val october = database.budgetDao().getBudgetForCategoryAndPeriod("Électricité", "2026-10")
        val november = database.budgetDao().getBudgetForCategoryAndPeriod("Électricité", "2026-11")
        assertEquals(10_000L, october?.amountCents)
        assertEquals(40_000L, november?.amountCents)
        assertNull(database.budgetDao().getBudgetForCategoryAndPeriod("Eau", "2026-11"))
    }

    @Test
    fun renommer_vers_soi_meme_est_sans_effet() = runBlocking {
        repository.insertCategory(CategoryEntity(name = "Loyer", type = TransactionType.EXPENSE))
        repository.saveBudgetConstraint("Loyer", 80_000, "2026-11")

        repository.renameCategoryEverywhere("Loyer", "Loyer")

        val budget = database.budgetDao().getBudgetForCategoryAndPeriod("Loyer", "2026-11")
        assertEquals(80_000L, budget?.amountCents)
    }
}
