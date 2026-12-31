package com.mailphonemanager.app.ui.vault

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.core.formatDateTime
import com.mailphonemanager.app.data.database.VaultItemEntity
import com.mailphonemanager.app.data.database.VaultType
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.Routes
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.ConfirmDialog
import com.mailphonemanager.app.ui.components.EmptyState
import kotlinx.coroutines.launch

fun vaultTypeLabel(type: String): Int = when (type) {
    VaultType.EMAIL -> R.string.vault_type_email
    VaultType.PHONE -> R.string.vault_type_phone
    VaultType.CONTACT -> R.string.vault_type_contact
    else -> R.string.vault_type_note
}

fun vaultTypeIcon(type: String): ImageVector = when (type) {
    VaultType.EMAIL -> Icons.Filled.Email
    VaultType.PHONE -> Icons.Filled.Phone
    VaultType.CONTACT -> Icons.Filled.Person
    else -> Icons.Filled.Edit
}

@Composable
fun VaultScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: VaultViewModel = viewModel(factory = viewModelFactory { initializer { VaultViewModel(container) } })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var pendingDelete by remember { mutableStateOf<VaultItemEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is AppEvent.Message) {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(event.text)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(title = stringResource(R.string.vault_title))
            if (state.loading) {
                EmptyState(icon = Icons.Filled.Lock, title = "")
            } else {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.vault_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = state.favoritesOnly,
                            onClick = viewModel::toggleFavoritesOnly,
                            label = { Text(stringResource(R.string.vault_favorites)) },
                            leadingIcon = { Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.typeFilter == null,
                            onClick = { viewModel.setTypeFilter(null) },
                            label = { Text(stringResource(R.string.all)) }
                        )
                    }
                    items(VaultType.all) { type ->
                        FilterChip(
                            selected = state.typeFilter == type,
                            onClick = { viewModel.setTypeFilter(if (state.typeFilter == type) null else type) },
                            label = { Text(stringResource(vaultTypeLabel(type))) },
                            leadingIcon = { Icon(vaultTypeIcon(type), contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                if (state.categories.isNotEmpty()) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.categories) { category ->
                            FilterChip(
                                selected = state.categoryFilter == category,
                                onClick = { viewModel.setCategoryFilter(if (state.categoryFilter == category) null else category) },
                                label = { Text(category) }
                            )
                        }
                    }
                }
                if (state.items.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Filled.Lock,
                            title = if (state.totalCount == 0) stringResource(R.string.vault_empty) else stringResource(R.string.vault_empty_filter),
                            subtitle = if (state.totalCount == 0) stringResource(R.string.vault_empty_sub) else null
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.items, key = { it.id }) { item ->
                            VaultCard(
                                item = item,
                                onOpen = { navController.navigate(Routes.vaultEdit(item.id, item.type)) },
                                onFavorite = { viewModel.toggleFavorite(item) },
                                onCopy = {
                                    clipboard.setText(AnnotatedString(item.content))
                                    viewModel.copy(item)
                                },
                                onDelete = { pendingDelete = item }
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { navController.navigate(Routes.vaultEdit(null, VaultType.NOTE)) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.vault_add)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    pendingDelete?.let { item ->
        ConfirmDialog(
            title = stringResource(R.string.vault_delete_title),
            text = stringResource(R.string.vault_delete_text, item.title),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { viewModel.delete(item) },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun VaultCard(
    item: VaultItemEntity,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(vaultTypeIcon(item.type), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        item.category + " • " + stringResource(vaultTypeLabel(item.type)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onFavorite) {
                    Icon(
                        if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(R.string.vault_favorite),
                        tint = if (item.favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                    )
                }
            }
            if (item.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(item.content, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.updatedAt.formatDateTime(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCopy) { Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.copy)) }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
