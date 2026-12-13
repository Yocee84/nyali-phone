package hu.jozsi.phone.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import hu.jozsi.phone.data.PhotoLoader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val avatarColors = listOf(
    Color(0xFF5C6BC0), Color(0xFF26A69A), Color(0xFFEF6C00), Color(0xFF8D6E63),
    Color(0xFFAB47BC), Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFEC407A),
)

fun avatarColor(name: String?): Color = avatarColors[(name?.hashCode() ?: 0).mod(avatarColors.size)]

/** Contact photo loaded async through PhotoLoader (cached); null while loading or when there is none. */
@Composable
fun rememberContactPhoto(contactId: Long?, highRes: Boolean): ImageBitmap? {
    val ctx = LocalContext.current.applicationContext
    val id = contactId ?: 0L
    val initial = if (id > 0) PhotoLoader.cached(id, highRes)?.asImageBitmap() else null
    val state = produceState(initial, id, highRes) {
        if (id > 0 && value == null && !PhotoLoader.knownMissing(id, highRes)) {
            value = PhotoLoader.load(ctx, id, highRes)?.asImageBitmap()
        }
    }
    return state.value
}

/** Round contact photo, or a coloured circle with the initial when there is no photo. */
@Composable
fun Avatar(name: String?, size: Dp = 44.dp, contactId: Long? = null, highRes: Boolean = false) {
    val photo = rememberContactPhoto(contactId, highRes)
    if (photo != null) {
        Image(photo, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        return
    }
    val letter = name?.trim()?.firstOrNull { it.isLetter() }?.uppercaseChar()?.toString() ?: "#"
    val color = avatarColor(name)
    Box(
        Modifier.size(size).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = Color.White, fontSize = (size.value * 0.45f).sp, style = MaterialTheme.typography.titleMedium)
    }
}

private val hu = Locale.forLanguageTag("hu")

/** "14:05", "tegnap 14:05", "12. 03. 14:05", "2025. 12. 03." */
fun formatWhen(millis: Long, now: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    val n = Calendar.getInstance().apply { timeInMillis = now }
    val time = SimpleDateFormat("HH:mm", hu).format(Date(millis))
    val sameYear = c.get(Calendar.YEAR) == n.get(Calendar.YEAR)
    val dayDiff = n.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "ma $time"
        sameYear && dayDiff == 1 -> "tegnap $time"
        sameYear && dayDiff == -1 -> "holnap $time"
        sameYear -> SimpleDateFormat("MMM d. HH:mm", hu).format(Date(millis))
        else -> SimpleDateFormat("yyyy. MMM d.", hu).format(Date(millis))
    }
}

/** Hungarian date for event cards: "nov. 28." this year, "2025. nov. 28." otherwise; time added if not midnight. */
fun formatEventDate(millis: Long, now: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    val n = Calendar.getInstance().apply { timeInMillis = now }
    val date = if (c.get(Calendar.YEAR) == n.get(Calendar.YEAR)) SimpleDateFormat("MMM d.", hu).format(Date(millis))
    else SimpleDateFormat("yyyy. MMM d.", hu).format(Date(millis))
    val midnight = c.get(Calendar.HOUR_OF_DAY) == 0 && c.get(Calendar.MINUTE) == 0
    return if (midnight) date else date + " " + SimpleDateFormat("HH:mm", hu).format(Date(millis))
}
