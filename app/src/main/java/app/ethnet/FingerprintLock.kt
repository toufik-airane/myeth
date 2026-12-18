package app.ethnet

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal enum class LockAction { Unlock, Enable, Disable }

// Retain a pending system prompt across rotation, never across process death.
internal class LockSession : ViewModel() {
    var unlocked by mutableStateOf(false)
    var pending: LockAction? = null
    var error by mutableStateOf<String?>(null)
}

internal class FingerprintLock(
    private val activity: FragmentActivity,
    private val tracker: Tracker,
) : DefaultLifecycleObserver {
    private val session by activity.viewModels<LockSession>()
    private val manager = BiometricManager.from(activity)
    private var status by mutableIntStateOf(BiometricManager.BIOMETRIC_STATUS_UNKNOWN)
    fun isLocked(data: Portfolio?) = data?.fingerprintLock == true && !session.unlocked
    val needsEnrollment get() = status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
    val available get() = status == BiometricManager.BIOMETRIC_SUCCESS || status == BiometricManager.BIOMETRIC_STATUS_UNKNOWN
    val message: String? get() = when (status) {
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "Set up a fingerprint in Android settings first."
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "This device has no supported biometric sensor."
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "The biometric sensor is temporarily unavailable."
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> "Update Android to use biometric authentication."
        else -> session.error
    }

    private val prompt = BiometricPrompt(activity, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            val action = session.pending ?: return
            session.pending = null
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
            session.unlocked = true
            if (action != LockAction.Unlock) tracker.setFingerprintLock(action == LockAction.Enable)
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            if (session.pending == null) return
            session.pending = null
            session.error = when (errorCode) {
                BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED -> "Authentication canceled."
                else -> errString.toString()
            }
        }
    })

    init {
        activity.lifecycle.addObserver(this)
        // Keep snapshots private until the saved preference has been read.
        activity.window.addFlags(FLAG_SECURE)
        activity.lifecycleScope.launch {
            tracker.state.map { it.data?.fingerprintLock }.filterNotNull().distinctUntilChanged().collect { enabled ->
                if (enabled) activity.window.addFlags(FLAG_SECURE) else activity.window.clearFlags(FLAG_SECURE)
                promptIfLocked()
            }
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        status = manager.canAuthenticate(BIOMETRIC_STRONG)
        promptIfLocked()
    }

    override fun onStop(owner: LifecycleOwner) {
        if (activity.isChangingConfigurations) return
        session.unlocked = false
        session.error = null
        if (session.pending != null) {
            session.pending = null
            prompt.cancelAuthentication()
        }
    }

    private fun promptIfLocked() {
        if (isLocked(tracker.state.value.data) && session.error == null && available) {
            authenticate(LockAction.Unlock)
        }
    }

    fun authenticate(action: LockAction) {
        if (session.pending != null || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        status = manager.canAuthenticate(BIOMETRIC_STRONG)
        if (!available) return
        session.error = null
        session.pending = action
        val title = when (action) {
            LockAction.Unlock -> "Unlock ${activity.getString(R.string.app_name)}"
            LockAction.Enable -> "Enable fingerprint lock"
            LockAction.Disable -> "Disable fingerprint lock"
        }
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setNegativeButtonText("Cancel")
            .build())
    }

    fun enroll() {
        val intent = when {
            Build.VERSION.SDK_INT >= 30 -> Intent(AndroidSettings.ACTION_BIOMETRIC_ENROLL)
                .putExtra(AndroidSettings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BIOMETRIC_STRONG)
            Build.VERSION.SDK_INT >= 28 -> Intent(AndroidSettings.ACTION_FINGERPRINT_ENROLL)
            else -> Intent(AndroidSettings.ACTION_SECURITY_SETTINGS)
        }
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            activity.startActivity(Intent(AndroidSettings.ACTION_SECURITY_SETTINGS))
        }
    }
}
