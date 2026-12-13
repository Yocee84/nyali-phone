package hu.jozsi.phone

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hu.jozsi.phone.call.CallNotifications
import hu.jozsi.phone.data.Perms
import hu.jozsi.phone.ui.MainScreen
import hu.jozsi.phone.ui.NyaliTheme
import hu.jozsi.phone.ui.OnboardingState
import hu.jozsi.phone.ui.SetupScreen

class MainActivity : ComponentActivity() {

    private val vm: PhoneViewModel by viewModels()

    private var onboarding by mutableStateOf(OnboardingState())
    private var showSetup by mutableStateOf(false)
    /** Tab requested from outside (DIAL intent -> keypad). */
    var requestedTab by mutableIntStateOf(-1)

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("asked_perms", true).apply()
        refresh(); vm.reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CallNotifications.ensureChannels(this)
        refresh()
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        showSetup = !prefs.getBoolean("setup_done_v2", false) || !onboarding.isDialer
        handleIntent(intent)
        setContent {
            NyaliTheme {
                if (showSetup) {
                    SetupScreen(
                        state = onboarding,
                        onRequestRole = ::requestRole,
                        onRequestPerms = { permLauncher.launch(Perms.runtime()) },
                        onFullScreenSettings = ::openFullScreenSettings,
                        onXiaomiSettings = ::openXiaomiPermissions,
                        onDone = {
                            prefs.edit().putBoolean("setup_done_v2", true).apply()
                            showSetup = false
                            vm.reload()
                        },
                    )
                } else {
                    MainScreen(
                        vm = vm,
                        isDialer = onboarding.isDialer,
                        requestedTab = requestedTab,
                        onTabConsumed = { requestedTab = -1 },
                        onCall = ::placeCall,
                        onOpenSetup = { refresh(); showSetup = true },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        vm.reload()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** ACTION_DIAL / VIEW tel:xxx -> prefill the keypad. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.action == Intent.ACTION_DIAL || intent.action == Intent.ACTION_VIEW) {
            val number = intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
            vm.keypad.value = number?.filter { it.isDigit() || it in "+*#" } ?: ""
            requestedTab = TAB_KEYPAD
            if (onboarding.isDialer) showSetup = false
        }
    }

    private fun refresh() {
        val rm = getSystemService(RoleManager::class.java)
        val missing = Perms.runtime().filterNot { Perms.has(this, it) }
        onboarding = OnboardingState(
            isDialer = rm?.isRoleHeld(RoleManager.ROLE_DIALER) == true,
            roleAvailable = rm?.isRoleAvailable(RoleManager.ROLE_DIALER) == true,
            missingPerms = missing.map { Perms.label(it) },
            fullScreenAllowed = CallNotifications.canUseFullScreen(this),
            isXiaomi = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true),
        )
    }

    private fun requestRole() {
        val rm = getSystemService(RoleManager::class.java) ?: return
        try {
            roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        } catch (e: Exception) {
            Log.w(TAG, "role request failed", e)
            startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }
    }

    private fun openFullScreenSettings() {
        val i = if (Build.VERSION.SDK_INT >= 34) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName"))
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        try { startActivity(i) } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    /** MIUI / HyperOS "Other permissions" editor (lock screen display, background pop-ups). */
    private fun openXiaomiPermissions() {
        val miui = Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", packageName)
        try {
            startActivity(miui)
        } catch (e: Exception) {
            Log.w(TAG, "MIUI permission editor not available", e)
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    fun placeCall(number: String) {
        val clean = number.filter { it.isDigit() || it in "+*#," }
        if (clean.isEmpty()) return
        if (!Perms.has(this, Manifest.permission.CALL_PHONE)) {
            Toast.makeText(this, "Hívás-engedély szükséges", Toast.LENGTH_SHORT).show()
            permLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE))
            return
        }
        try {
            getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", clean, null), Bundle())
        } catch (e: SecurityException) {
            Log.w(TAG, "placeCall denied", e)
            Toast.makeText(this, "A hívás nem indítható (engedély)", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "NyaliMain"
        const val TAB_FAVORITES = 0
        const val TAB_RECENTS = 1
        const val TAB_CONTACTS = 2
        const val TAB_KEYPAD = 3
    }
}
