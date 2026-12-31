package com.mailphonemanager.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.mailphonemanager.app.BuildConfig
import com.mailphonemanager.app.R
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.data.prefs.AppSettings
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.ui.Routes
import com.mailphonemanager.app.ui.components.AppTopBar
import com.mailphonemanager.app.ui.components.SectionTitle
import kotlinx.coroutines.launch

private enum class PinDialogMode { CREATE, DISABLE, CHANGE }

@Composable
fun SettingsScreen(container: AppContainer, navController: NavHostController) {
    val viewModel: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(container) } })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScopeCompat()
    var pinDialog by remember { mutableStateOf<PinDialogMode?>(null) }

    val biometricAvailable = remember {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setNotifications(granted)
        if (!granted) scope.launch { snackbar.showSnackbar(context.getString(R.string.settings_notifications_denied)) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is AppEvent.Message) {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(event.text)
            }
        }
    }

    val settings = state.settings

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(title = stringResource(R.string.settings_title))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item { SectionTitle(stringResource(R.string.settings_section_appearance)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = settings.theme == AppSettings.THEME_SYSTEM, onClick = { viewModel.setTheme(AppSettings.THEME_SYSTEM) }, label = { Text(stringResource(R.string.settings_theme_system)) })
                                FilterChip(selected = settings.theme == AppSettings.THEME_LIGHT, onClick = { viewModel.setTheme(AppSettings.THEME_LIGHT) }, label = { Text(stringResource(R.string.settings_theme_light)) })
                                FilterChip(selected = settings.theme == AppSettings.THEME_DARK, onClick = { viewModel.setTheme(AppSettings.THEME_DARK) }, label = { Text(stringResource(R.string.settings_theme_dark)) })
                            }
                        }
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.bodyLarge)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = settings.language == AppSettings.LANG_PT, onClick = { viewModel.setLanguage(AppSettings.LANG_PT) }, label = { Text(stringResource(R.string.settings_language_pt)) })
                                FilterChip(selected = settings.language == AppSettings.LANG_EN, onClick = { viewModel.setLanguage(AppSettings.LANG_EN) }, label = { Text(stringResource(R.string.settings_language_en)) })
                            }
                        }
                    }
                }

                item { SectionTitle(stringResource(R.string.settings_section_security)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            SettingSwitchRow(
                                icon = Icons.Filled.Lock,
                                title = stringResource(R.string.settings_lock_title),
                                subtitle = stringResource(R.string.settings_lock_sub),
                                checked = settings.lockEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) pinDialog = PinDialogMode.CREATE
                                    else pinDialog = PinDialogMode.DISABLE
                                }
                            )
                            SettingSwitchRow(
                                icon = Icons.Filled.Face,
                                title = stringResource(R.string.settings_biometric_title),
                                subtitle = if (biometricAvailable) stringResource(R.string.settings_biometric_sub) else stringResource(R.string.settings_biometric_unavailable),
                                checked = settings.biometricEnabled && biometricAvailable,
                                enabled = settings.lockEnabled && biometricAvailable && state.hasPin,
                                onCheckedChange = { viewModel.setBiometric(it) }
                            )
                            if (settings.lockEnabled) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { pinDialog = PinDialogMode.CHANGE }) { Text(stringResource(R.string.settings_pin_change)) }
                                    TextButton(onClick = { viewModel.lockNow() }) { Text(stringResource(R.string.settings_lock_now)) }
                                }
                            }
                        }
                    }
                }

                item { SectionTitle(stringResource(R.string.settings_section_notifications)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        SettingSwitchRow(
                            icon = Icons.Filled.Notifications,
                            title = stringResource(R.string.settings_notifications_title),
                            subtitle = stringResource(R.string.settings_notifications_sub),
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { checked ->
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setNotifications(checked)
                                }
                            }
                        )
                    }
                }

                item { SectionTitle(stringResource(R.string.settings_section_data)) }
                item {
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Column {
                            NavRow(Icons.Filled.Share, stringResource(R.string.settings_accounts_title), stringResource(R.string.settings_accounts_sub)) { navController.navigate(Routes.ACCOUNTS) }
                            NavRow(Icons.Filled.KeyboardArrowUp, stringResource(R.string.settings_backup_title), stringResource(R.string.settings_backup_sub)) { navController.navigate(Routes.BACKUP) }
                            NavRow(Icons.Filled.List, stringResource(R.string.settings_integrations_title), stringResource(R.string.settings_integrations_sub)) { navController.navigate(Routes.INTEGRATIONS) }
                            NavRow(Icons.Filled.Delete, stringResource(R.string.settings_storage_title), stringResource(R.string.settings_storage_sub)) { navController.navigate(Routes.STORAGE) }
                            NavRow(Icons.Filled.Lock, stringResource(R.string.settings_privacy_title), stringResource(R.string.settings_privacy_sub)) { navController.navigate(Routes.PRIVACY) }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    pinDialog?.let { mode ->
        PinEntryDialog(
            mode = mode,
            onDismiss = { pinDialog = null },
            onCreate = { pin, done ->
                viewModel.createPinAndEnable(pin) { ok ->
                    if (ok) {
                        pinDialog = null
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.settings_lock_enabled)) }
                    }
                    done(ok)
                }
            },
            onVerifyDisable = { pin, done ->
                viewModel.disableLock(pin) { ok ->
                    if (ok) pinDialog = null
                    done(ok)
                }
            },
            onChange = { current, newPin ->
                val ok = viewModel.changePin(current, newPin)
                if (ok) {
                    pinDialog = null
                    scope.launch { snackbar.showSnackbar(context.getString(R.string.settings_pin_changed)) }
                }
                ok
            }
        )
    }
}

@Composable
private fun rememberCoroutineScopeCompat() = androidx.compose.runtime.rememberCoroutineScope()

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun PinEntryDialog(
    mode: PinDialogMode,
    onDismiss: () -> Unit,
    onCreate: (String, (Boolean) -> Unit) -> Unit,
    onVerifyDisable: (String, (Boolean) -> Unit) -> Unit,
    onChange: (String, String) -> Boolean
) {
    var currentPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun validatePin(value: String): Boolean = value.length in 4..6 && value.all { it.isDigit() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when (mode) {
                        PinDialogMode.CREATE -> R.string.pin_dialog_create
                        PinDialogMode.DISABLE -> R.string.pin_dialog_disable
                        PinDialogMode.CHANGE -> R.string.pin_dialog_change
                    }
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode != PinDialogMode.CREATE) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) currentPin = v },
                        label = { Text(stringResource(R.string.pin_current)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next)
                    )
                }
                if (mode != PinDialogMode.DISABLE) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) pin = v },
                        label = { Text(stringResource(if (mode == PinDialogMode.CHANGE) R.string.pin_new else R.string.pin_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next)
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() }) confirm = v },
                        label = { Text(stringResource(R.string.pin_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done)
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (mode) {
                    PinDialogMode.CREATE -> {
                        if (!validatePin(pin)) { error = "O PIN deve ter de 4 a 6 dígitos."; return@TextButton }
                        if (pin != confirm) { error = "Os PINs não coincidem."; return@TextButton }
                        onCreate(pin) { ok -> if (!ok) error = "Não foi possível definir o PIN." }
                    }
                    PinDialogMode.DISABLE -> {
                        if (currentPin.isBlank()) { error = "Informe o PIN atual."; return@TextButton }
                        onVerifyDisable(currentPin) { ok -> if (!ok) error = "PIN incorreto." }
                    }
                    PinDialogMode.CHANGE -> {
                        if (currentPin.isBlank()) { error = "Informe o PIN atual."; return@TextButton }
                        if (!validatePin(pin)) { error = "O PIN deve ter de 4 a 6 dígitos."; return@TextButton }
                        if (pin != confirm) { error = "Os PINs não coincidem."; return@TextButton }
                        if (!onChange(currentPin, pin)) error = "PIN atual incorreto."
                    }
                }
            }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
