package com.mailphonemanager.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.mailphonemanager.app.R
import com.mailphonemanager.app.ui.components.AppTopBar

@Composable
fun PrivacyScreen(navController: NavHostController) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(title = stringResource(R.string.privacy_title), onBack = { navController.popBackStack() })
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            PrivacySection(stringResource(R.string.privacy_s1_title), stringResource(R.string.privacy_s1_body))
            PrivacySection(stringResource(R.string.privacy_s2_title), stringResource(R.string.privacy_s2_body))
            PrivacySection(stringResource(R.string.privacy_s3_title), stringResource(R.string.privacy_s3_body))
            PrivacySection(stringResource(R.string.privacy_s4_title), stringResource(R.string.privacy_s4_body))
            PrivacySection(stringResource(R.string.privacy_s5_title), stringResource(R.string.privacy_s5_body))
            PrivacySection(stringResource(R.string.privacy_s6_title), stringResource(R.string.privacy_s6_body))
            PrivacySection(stringResource(R.string.privacy_s7_title), stringResource(R.string.privacy_s7_body))
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.privacy_footer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun PrivacySection(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(4.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(16.dp))
}
