package com.mailphonemanager.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mailphonemanager.app.core.AppEvent
import com.mailphonemanager.app.data.database.MailAccountEntity
import com.mailphonemanager.app.di.AppContainer
import com.mailphonemanager.app.network.DriveFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupUiState(
    val accounts: List<MailAccountEntity> = emptyList(),
    val driveAccount: String? = null,
    val driveUsable: Boolean = false,
    val driveFiles: List<DriveFile> = emptyList(),
    val driveLoading: Boolean = false,
    val busy: Boolean = false,
    val busyLabel: String? = null
)

class BackupViewModel(private val container: AppContainer) : ViewModel() {
    private val driveAccount = MutableStateFlow<String?>(null)
    private val driveFiles = MutableStateFlow<List<DriveFile>>(emptyList())
    private val driveLoading = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val busyLabel = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private val driveSelection = combine(driveAccount, driveLoading) { account, loading -> account to loading }

    val uiState: StateFlow<BackupUiState> = combine(
        container.mailRepository.accounts,
        driveSelection,
        driveFiles,
        busy,
        busyLabel
    ) { accounts, drive, files, isBusy, label ->
        val selected = drive.first ?: accounts.firstOrNull()?.email
        BackupUiState(
            accounts = accounts,
            driveAccount = selected,
            driveUsable = selected != null && container.mailRepository.hasValidToken(selected),
            driveFiles = files,
            driveLoading = drive.second,
            busy = isBusy,
            busyLabel = label
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    fun selectDriveAccount(email: String) {
        driveAccount.value = email
        driveFiles.value = emptyList()
        loadDrive()
    }

    fun loadDrive() {
        val email = uiState.value.driveAccount ?: return
        if (!container.mailRepository.hasValidToken(email)) {
            _events.tryEmit(AppEvent.Message("Token desta conta expirou. Reconecte em Contas para acessar o Drive."))
            return
        }
        viewModelScope.launch {
            driveLoading.value = true
            container.driveBackupClient.list(email)
                .onSuccess { files -> driveFiles.value = files }
                .onFailure { _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao listar backups no Drive.")) }
            driveLoading.value = false
        }
    }

    private fun runBusy(label: String, block: suspend () -> String) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            busyLabel.value = label
            val message = runCatching { block() }.getOrElse { it.message ?: "Falha na operação." }
            busy.value = false
            busyLabel.value = null
            _events.tryEmit(AppEvent.Message(message))
        }
    }

    /** Gera o arquivo criptografado e entrega bytes + nome sugerido para o seletor de destino. */
    fun prepareExport(passphrase: CharArray, onReady: (ByteArray, String) -> Unit) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            busyLabel.value = "Gerando backup..."
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    val payload = container.backupManager.buildPayload()
                    container.backupManager.encrypt(payload, passphrase)
                }
            }
            busy.value = false
            busyLabel.value = null
            result.onSuccess { bytes ->
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                onReady(bytes, "mpm-backup-$stamp.mpmbak")
            }.onFailure {
                _events.tryEmit(AppEvent.Message(it.message ?: "Falha ao gerar backup."))
            }
        }
    }

    fun importLocal(bytes: ByteArray, passphrase: CharArray) {
        runBusy("Importando backup...") {
            val payload = withContext(Dispatchers.Default) { container.backupManager.decrypt(bytes, passphrase) }
            val report = container.backupManager.import(payload)
            "Backup importado: ${report.accountsAdded} conta(s), ${report.numbersAdded} número(s) novo(s), ${report.numbersUpdated} atualizado(s), ${report.vaultAdded} item(ns) no cofre (${report.vaultSkipped} duplicado(s) ignorado(s))."
        }
    }

    fun uploadDrive(passphrase: CharArray) {
        val email = uiState.value.driveAccount
        if (email == null) {
            _events.tryEmit(AppEvent.Message("Conecte uma conta Google primeiro."))
            return
        }
        runBusy("Enviando backup ao Drive...") {
            val payload = withContext(Dispatchers.Default) { container.backupManager.buildPayload() }
            val bytes = withContext(Dispatchers.Default) { container.backupManager.encrypt(payload, passphrase) }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val fileName = "mpm-backup-$stamp.mpmbak"
            container.driveBackupClient.upload(email, fileName, bytes).getOrThrow()
            container.driveBackupClient.list(email).onSuccess { driveFiles.value = it }
            "Backup enviado ao Google Drive: $fileName"
        }
    }

    fun downloadDrive(file: DriveFile, passphrase: CharArray) {
        val email = uiState.value.driveAccount ?: return
        runBusy("Baixando backup...") {
            val bytes = container.driveBackupClient.download(email, file.id).getOrThrow()
            val payload = withContext(Dispatchers.Default) { container.backupManager.decrypt(bytes, passphrase) }
            val report = container.backupManager.import(payload)
            "Backup importado: ${report.accountsAdded} conta(s), ${report.numbersAdded} número(s) novo(s), ${report.numbersUpdated} atualizado(s), ${report.vaultAdded} item(ns) no cofre (${report.vaultSkipped} duplicado(s) ignorado(s))."
        }
    }

    fun deleteDrive(file: DriveFile) {
        val email = uiState.value.driveAccount ?: return
        runBusy("Excluindo backup do Drive...") {
            container.driveBackupClient.delete(email, file.id).getOrThrow()
            driveFiles.update { list -> list.filter { it.id != file.id } }
            "Backup excluído do Drive."
        }
    }
}
