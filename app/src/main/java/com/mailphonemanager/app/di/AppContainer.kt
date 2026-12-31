package com.mailphonemanager.app.di

import android.content.Context
import com.mailphonemanager.app.BuildConfig
import com.mailphonemanager.app.authentication.GoogleAuthManager
import com.mailphonemanager.app.data.database.AppDatabase
import com.mailphonemanager.app.data.prefs.SettingsStore
import com.mailphonemanager.app.data.repository.MailRepository
import com.mailphonemanager.app.data.repository.PhoneRepository
import com.mailphonemanager.app.data.repository.TwilioRepository
import com.mailphonemanager.app.data.repository.VaultRepository
import com.mailphonemanager.app.data.temp.TempMailRepository
import com.mailphonemanager.app.data.temp.TempPhoneRepository
import com.mailphonemanager.app.mail.SyncScheduler
import com.mailphonemanager.app.network.NetworkModule
import com.mailphonemanager.app.notifications.NotificationHelper
import com.mailphonemanager.app.phone.DeviceSmsReader
import com.mailphonemanager.app.security.AppLockManager
import com.mailphonemanager.app.security.KeystoreCrypto
import com.mailphonemanager.app.security.PinManager
import com.mailphonemanager.app.security.TokenVault
import com.mailphonemanager.app.storage.BackupManager
import com.mailphonemanager.app.storage.DriveBackupClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val networkModule = NetworkModule(BuildConfig.DEBUG)
    val crypto = KeystoreCrypto()
    val gson = networkModule.gson
    val database = AppDatabase.get(appContext)
    val settingsStore = SettingsStore(appContext)
    val tokenVault = TokenVault(appContext, crypto, gson)
    val pinManager = PinManager(appContext, crypto)
    val appLock = AppLockManager(settingsStore, pinManager)
    val notifications = NotificationHelper(appContext)

    val authManager = GoogleAuthManager(tokenVault, database.mailAccountDao(), networkModule.userInfoApi)
    val mailRepository = MailRepository(database, tokenVault, networkModule.gmailApi, notifications, settingsStore, gson)
    val vaultRepository = VaultRepository(database.vaultDao())
    val phoneRepository = PhoneRepository(database.phoneNumberDao())
    val deviceSmsReader = DeviceSmsReader(appContext)
    val twilioRepository = TwilioRepository(appContext, crypto, networkModule.twilioApi, database.phoneNumberDao(), database.providerSmsDao(), notifications, settingsStore)
    val tempMailRepository = TempMailRepository(appContext, crypto, gson, networkModule.tempMailApi)
    val tempPhoneRepository = TempPhoneRepository(networkModule.tempPhoneApi)
    val backupManager = BackupManager(database, gson)
    val driveBackupClient = DriveBackupClient(networkModule.okHttp, gson, tokenVault, networkModule.driveApi)
    val syncScheduler = SyncScheduler(appContext)
    /** Escopo de vida do processo para tarefas que devem sobreviver à tela (ex.: sync pós-envio). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
