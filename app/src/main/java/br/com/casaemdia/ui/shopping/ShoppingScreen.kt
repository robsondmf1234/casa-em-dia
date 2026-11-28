package br.com.casaemdia.ui.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.casaemdia.R
import br.com.casaemdia.domain.model.Category
import br.com.casaemdia.domain.model.InventoryItem
import br.com.casaemdia.domain.model.ShoppingItem
import br.com.casaemdia.domain.model.UnitType
import br.com.casaemdia.ui.components.EmptyState
import br.com.casaemdia.ui.components.ErrorState
import br.com.casaemdia.ui.components.LoadingState
import br.com.casaemdia.ui.components.formatQuantity
import br.com.casaemdia.ui.components.labelRes
import br.com.casaemdia.ui.theme.CasaEmDiaTheme
import br.com.casaemdia.ui.viewmodel.ShoppingUiState
import br.com.casaemdia.ui.viewmodel.ShoppingViewModel
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.androidx.compose.koinViewModel

@Composable
fun ShoppingScreen(
    modifier: Modifier = Modifier,
    viewModel: ShoppingViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources

    // Ao apagar um item, oferece "Desfazer" por alguns segundos. Apagar outro item no meio
    // reinicia o efeito: a oferta anterior some e a exclusão dela fica valendo.
    val deleted = state.recentlyDeleted
    LaunchedEffect(deleted) {
        if (deleted == null) return@LaunchedEffect
        val result = withTimeoutOrNull(UNDO_DURATION_MS) {
            snackbarHostState.showSnackbar(
                message = resources.getString(R.string.shopping_item_removed, deleted.name),
                actionLabel = resources.getString(R.string.shopping_undo),
                duration = SnackbarDuration.Indefinite,
            )
        }
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoDelete(deleted)
        } else {
            viewModel.deleteUndoExpired()
        }
    }

    Box(modifier.fillMaxSize()) {
        when {
            state.isLoading -> LoadingState()
            state.hasError -> ErrorState(stringResource(R.string.generic_error), viewModel::retry)
            else -> ShoppingContent(
                state = state,
                onAddManual = viewModel::addManual,
                onAddSuggestion = viewModel::addSuggestion,
                onAddAllSuggestions = viewModel::addAllSuggestions,
                onTogglePurchased = viewModel::togglePurchased,
                onDelete = viewModel::delete,
                onClearPurchased = viewModel::clearPurchased,
            )
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

/** Tempo que o "Desfazer" fica disponível depois de apagar um item. */
private const val UNDO_DURATION_MS = 5_000L

@Composable
internal fun ShoppingContent(
    state: ShoppingUiState,
    onAddManual: (String, String) -> Unit,
    onAddSuggestion: (InventoryItem) -> Unit,
    onAddAllSuggestions: () -> Unit,
    onTogglePurchased: (ShoppingItem) -> Unit,
    onDelete: (ShoppingItem) -> Unit,
    onClearPurchased: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEmpty = state.pending.isEmpty() && state.purchased.isEmpty() && state.suggestions.isEmpty()
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { AddManualRow(onAdd = onAddManual) }
        if (state.actionFailed) {
            item {
                Text(
                    stringResource(R.string.action_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (isEmpty) {
            item {
                EmptyState(
                    title = stringResource(R.string.shopping_empty_title),
                    message = stringResource(R.string.shopping_empty_message),
                    icon = Icons.Filled.ShoppingCart,
                    modifier = Modifier.padding(top = 32.dp),
                    fillSize = false,
                )
            }
        }
        if (state.suggestions.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.shopping_suggestions),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onAddAllSuggestions) { Text(stringResource(R.string.shopping_add_all)) }
                }
            }
            items(state.suggestions, key = { "s${it.id}" }) { SuggestionRow(it) { onAddSuggestion(it) } }
        }
        if (state.pending.isNotEmpty()) {
            item { Text(stringResource(R.string.shopping_to_buy), style = MaterialTheme.typography.titleLarge) }
            items(state.pending, key = { "p${it.id}" }) { ShoppingRow(it, onTogglePurchased, onDelete) }
        }
        if (state.purchased.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.shopping_purchased),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearPurchased) {
                        Text(stringResource(R.string.shopping_clear_purchased))
                    }
                }
            }
            items(state.purchased, key = { "b${it.id}" }) { ShoppingRow(it, onTogglePurchased, onDelete) }
        }
    }
}

@Composable
private fun AddManualRow(onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = { Text(stringResource(R.string.shopping_add_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {
                onAdd(name, "1")
                name = ""
            },
            enabled = name.isNotBlank(),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add))
        }
    }
}

@Composable
private fun SuggestionRow(item: InventoryItem, onAdd: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${item.name} (${formatQuantity(item.quantity)} ${stringResource(item.unit.labelRes())})",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            IconButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add))
            }
        }
    }
}

@Composable
private fun ShoppingRow(
    item: ShoppingItem,
    onTogglePurchased: (ShoppingItem) -> Unit,
    onDelete: (ShoppingItem) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = item.purchased, onCheckedChange = { onTogglePurchased(item) })
            Text(
                "${item.name} • ${formatQuantity(item.quantity)} ${stringResource(item.unit.labelRes())}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (item.purchased) TextDecoration.LineThrough else null,
            )
            IconButton(onClick = { onDelete(item) }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShoppingScreenPreview() {
    val sampleItem = InventoryItem(
        id = "1",
        name = "Café Torrado e Moído 500g",
        category = Category.FOOD,
        quantity = 0.0,
        unit = UnitType.PACK,
        minQuantity = 1.0,
    )
    val pendingShopping = listOf(
        ShoppingItem(id = "1", name = "Açúcar 1kg", quantity = 1.0, unit = UnitType.KG, purchased = false),
        ShoppingItem(id = "2", name = "Papel Toalha", quantity = 2.0, unit = UnitType.PACK, purchased = false),
    )
    val purchasedShopping = listOf(
        ShoppingItem(id = "3", name = "Pão de Forma", quantity = 1.0, unit = UnitType.PACK, purchased = true),
    )
    CasaEmDiaTheme {
        ShoppingContent(
            state = ShoppingUiState(
                isLoading = false,
                suggestions = listOf(sampleItem),
                pending = pendingShopping,
                purchased = purchasedShopping,
            ),
            onAddManual = { _, _ -> },
            onAddSuggestion = {},
            onAddAllSuggestions = {},
            onTogglePurchased = {},
            onDelete = {},
            onClearPurchased = {},
        )
    }
}
