package hu.jozsi.phone.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object Perms {
    fun has(ctx: Context, perm: String): Boolean =
        ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

    /** Runtime permissions the app asks for on the first-run screen. */
    fun runtime(): Array<String> = buildList {
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.READ_CALL_LOG)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.READ_CALENDAR)
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.ANSWER_PHONE_CALLS)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    fun label(perm: String): String = when (perm) {
        Manifest.permission.READ_CONTACTS -> "Névjegyek olvasása"
        Manifest.permission.READ_CALL_LOG -> "Híváslista olvasása"
        Manifest.permission.CALL_PHONE -> "Hívás indítása"
        Manifest.permission.READ_PHONE_STATE -> "Telefon állapota"
        Manifest.permission.READ_CALENDAR -> "Naptár olvasása"
        Manifest.permission.READ_SMS -> "SMS olvasása"
        Manifest.permission.ANSWER_PHONE_CALLS -> "Hívás fogadása"
        "android.permission.POST_NOTIFICATIONS" -> "Értesítések"
        else -> perm.substringAfterLast('.')
    }
}
