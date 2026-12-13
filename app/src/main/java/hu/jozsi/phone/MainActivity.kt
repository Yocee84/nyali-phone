package hu.jozsi.phone

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentUris
import android.provider.ContactsContract
import androidx.lifecycle.lifecycleScope
import hu.jozsi.phone.search.SearchContact
import hu.jozsi.phone.ui.ContactActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    /** Contact waiting for the WRITE_CONTACTS grant before it is deleted. */
    private var pendingDelete: SearchContact? = null
    private val writeLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val c = pendingDelete
        pendingDelete = null
        if (granted && c != null) deleteNow(c)
        else if (c != null) Toast.makeText(this, "Törléshez névjegy-írási engedély kell", Toast.LENGTH_SHORT).show()
    }

    private val contactActions by lazy {
        ContactActions(
            call = ::placeCall,
            sms = ::openSms,
            edit = ::editContact,
            insert = ::insertContact,
            delete = ::deleteContact,
        )
    }

    private fun lookupUri(c: SearchContact): Uri =
        c.lookupKey?.let { ContactsContract.Contacts.getLookupUri(c.id, it) }
            ?: ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, c.id)

    private fun safeStart(i: Intent) {
        try { startActivity(i) } catch (e: Exception) {
            Log.w(TAG, "no activity for ${i.action}", e)
            Toast.makeText(this, "Nincs ehhez alkalmazás a telefonon", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSms(number: String) =
        safeStart(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

    /** System contact editor; the list reloads in onResume when we come back. */
    private fun editContact(c: SearchContact) = safeStart(
        Intent(Intent.ACTION_EDIT)
            .setDataAndType(lookupUri(c), ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            .putExtra("finishActivityOnSaveCompleted", true),
    )

    private fun insertContact(number: String?) = safeStart(
        Intent(ContactsContract.Intents.Insert.ACTION)
            .setType(ContactsContract.RawContacts.CONTENT_TYPE)
            .apply { if (!number.isNullOrBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, number) }
            .putExtra("finishActivityOnSaveCompleted", true),
    )

    /** Called after the user confirmed; asks WRITE_CONTACTS the first time. */
    private fun deleteContact(c: SearchContact) {
        if (Perms.has(this, Manifest.permission.WRITE_CONTACTS)) deleteNow(c)
        else { pendingDelete = c; writeLauncher.launch(Manifest.permission.WRITE_CONTACTS) }
    }

    private fun deleteNow(c: SearchContact) {
        lifecycleScope.launch {
            val rows = withContext(Dispatchers.IO) {
                try { contentResolver.delete(lookupUri(c), null, null) } catch (e: Exception) {
                    Log.w(TAG, "delete failed", e); -1
                }
            }
            Toast.makeText(
                this@MainActivity,
                if (rows > 0) "Törölve: ${c.displayName}" else "A törlés nem sikerült",
                Toast.LENGTH_SHORT,
            ).show()
            vm.reload()
        }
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
                        actions = contactActions,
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
