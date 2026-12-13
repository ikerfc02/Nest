package com.cuentascasa.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cuentascasa.app.data.NotificationPrefs
import com.cuentascasa.app.ui.AppRoot
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.Button
import com.cuentascasa.app.ui.theme.CuentasCasaTheme

/** Single activity hosting the whole Compose UI. Extends AppCompatActivity for per-app locales and BiometricPrompt. */
class MainActivity : AppCompatActivity() {

    private var unlocked by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialRoute = intent?.getStringExtra("open_route")
        val lockRequired = NotificationPrefs(this).biometricLockEnabled && canAuthenticate()
        unlocked = !lockRequired
        if (lockRequired) promptUnlock()

        setContent {
            CuentasCasaTheme {
                if (unlocked) {
                    val viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory)
                    AppRoot(viewModel, initialRoute = initialRoute)
                } else {
                    LockScreen(onUnlock = ::promptUnlock)
                }
            }
        }
    }

    private fun canAuthenticate(): Boolean {
        val manager = BiometricManager.from(this)
        return manager.canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun promptUnlock() {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlocked = true
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_name))
            .setSubtitle(getString(R.string.lock_subtitle))
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(AppColors.Background).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = AppColors.Purple)
        Text(stringResource(R.string.lock_subtitle), color = AppColors.Muted)
        Button(onClick = onUnlock) { Text(stringResource(R.string.lock_unlock_button)) }
    }
}
