package br.com.casaemdia.ui.shopping

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.casaemdia.R
import br.com.casaemdia.domain.model.ShoppingItem
import br.com.casaemdia.domain.model.UnitType
import br.com.casaemdia.domain.usecase.AddSuggestionToShoppingList
import br.com.casaemdia.domain.usecase.SetItemPurchased
import br.com.casaemdia.testing.FakeInventoryRepository
import br.com.casaemdia.testing.FakeShoppingRepository
import br.com.casaemdia.ui.theme.CasaEmDiaTheme
import br.com.casaemdia.ui.viewmodel.ShoppingViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tela de Compras com o ViewModel real e repositórios em memória: fluxo do "Desfazer". */
@RunWith(AndroidJUnit4::class)
class ShoppingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val inventory = FakeInventoryRepository()
    private val shopping = FakeShoppingRepository(
        listOf(ShoppingItem(id = "1", name = "Arroz", quantity = 2.0, unit = UnitType.KG)),
        inventory,
    )

    @Before
    fun setUp() {
        val vm = ShoppingViewModel(inventory, shopping, AddSuggestionToShoppingList(shopping), SetItemPurchased(shopping, inventory))
        compose.setContent { CasaEmDiaTheme { ShoppingScreen(viewModel = vm) } }
    }

    private fun deleteFirstItem() {
        compose.onAllNodesWithContentDescription(context.getString(R.string.delete))[0].performClick()
    }

    @Test
    fun deletingShowsUndoSnackbarWithItemName() {
        deleteFirstItem()

        compose.onNodeWithText(context.getString(R.string.shopping_item_removed, "Arroz")).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.shopping_undo)).assertIsDisplayed()
        assertTrue(shopping.items.value.isEmpty())
    }

    @Test
    fun tappingUndoBringsTheItemBack() {
        deleteFirstItem()

        compose.onNodeWithText(context.getString(R.string.shopping_undo)).performClick()

        compose.onNodeWithText("Arroz", substring = true).assertIsDisplayed()
        assertEquals(listOf("1"), shopping.items.value.map { it.id })
    }

    @Test
    fun undoDisappearsAfterFiveSecondsAndItemStaysDeleted() {
        deleteFirstItem()
        compose.onNodeWithText(context.getString(R.string.shopping_undo)).assertIsDisplayed()

        compose.mainClock.advanceTimeBy(5_500)
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.shopping_undo)).assertDoesNotExist()
        assertTrue(shopping.items.value.isEmpty())
    }
}
