package br.com.casaemdia.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Confere as migrações contra os schemas exportados em app/schemas (1.json, 2.json, 3.json).
 * O helper valida que, depois de migrar, as tabelas e índices batem exatamente com o schema.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate1To2KeepsDataAndAddsIndexes() {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO inventory_items (name, category, quantity, unit, minQuantity, expirationEpochDay, location, notes) " +
                    "VALUES ('Arroz', 'FOOD', 2.0, 'KG', 1.0, NULL, 'PANTRY', '')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)

        db.query("SELECT name FROM inventory_items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Arroz", c.getString(0))
        }
        db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_shopping_items_inventoryItemId'").use { c ->
            assertEquals(1, c.count)
        }
    }

    @Test
    fun migrate2To3RecreatesEmptyTablesWithTextIds() {
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO shopping_items (name, quantity, unit, purchased, inventoryItemId) " +
                    "VALUES ('Pão', 1.0, 'UNIT', 0, NULL)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_2_3)

        // Começar do zero: os dados locais antigos saem; o Firestore os traz de volta.
        db.query("SELECT COUNT(*) FROM shopping_items").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
        db.execSQL(
            "INSERT INTO inventory_items (id, name, category, quantity, unit, minQuantity, expirationEpochDay, location, notes, createdAt) " +
                "VALUES ('doc-1', 'Leite', 'FOOD', 1.0, 'L', 1.0, NULL, 'FRIDGE', '', 123)",
        )
        db.query("SELECT id, createdAt FROM inventory_items").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("doc-1", c.getString(0))
            assertEquals(123L, c.getLong(1))
        }
    }

    @Test
    fun migrateAllTheWayFrom1To3() {
        helper.createDatabase(dbName, 1).close()

        helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_1_2, MIGRATION_2_3)
    }
}
