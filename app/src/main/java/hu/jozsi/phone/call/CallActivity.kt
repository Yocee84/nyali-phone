package hu.jozsi.phone.call

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.jozsi.phone.data.CallerContext
import hu.jozsi.phone.data.CallerContextLoader
import hu.jozsi.phone.search.EventMatch
import hu.jozsi.phone.search.EventMatchReason
import hu.jozsi.phone.search.GlassSpec
import hu.jozsi.phone.search.PhoneNumbers
import hu.jozsi.phone.ui.Avatar
import hu.jozsi.phone.ui.NyaliTheme
import hu.jozsi.phone.ui.avatarColor
import hu.jozsi.phone.ui.formatEventDate
import hu.jozsi.phone.ui.formatWhen
import hu.jozsi.phone.ui.rememberContactPhoto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Incoming / ongoing call screen in a "glass" style. Shown over the lock screen. */
class CallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (savedInstanceState == null) handleAction(intent)
        setContent {
            NyaliTheme { CallScreen(onAnswer = ::answer, onFinished = { finishAndRemoveTask() }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAction(intent)
    }

    private fun handleAction(intent: Intent?) {
        if (intent?.action == ACTION_ANSWER) {
            answer()
            intent.action = null // do not answer again on recreation
        }
    }

    /** Answer, then ask the system to dismiss the keyguard (only now, never while just ringing). */
    private fun answer() {
        CallManager.answer()
        val km = getSystemService(KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) km.requestDismissKeyguard(this, null)
    }

    companion object {
        const val ACTION_ANSWER = "hu.jozsi.phone.ANSWER"
        fun intent(ctx: Context): Intent = Intent(ctx, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

private fun stateLabel(state: Int): String = when (state) {
    Call.STATE_RINGING -> "Bejövő hívás"
    Call.STATE_DIALING, Call.STATE_CONNECTING -> "Hívás..."
    Call.STATE_ACTIVE -> "Folyamatban"
    Call.STATE_HOLDING -> "Tartásban"
    Call.STATE_DISCONNECTING -> "Bontás..."
    Call.STATE_DISCONNECTED -> "Vége"
    else -> ""
}

private fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private val GlassGreen = Color(0xFF2E7D32)
private val GlassRed = Color(0xFFC62828)
private val White = Color.White

/** Full-screen backdrop: blurred photo or a gradient from the initial colour, plus a dark scrim. */
@Composable
private fun GlassBackground(name: String?, contactId: Long?) {
    val photo = rememberContactPhoto(contactId, highRes = true)
    Box(Modifier.fillMaxSize()) {
        if (photo != null) {
            // Modifier.blur is a RenderEffect blur on API 31+; older devices get the plain photo under the scrim
            Image(
                photo, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(if (Build.VERSION.SDK_INT >= 31) 48.dp else 0.dp),
            )
        } else {
            val c = avatarColor(name)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(c, Color(0xFF101418), c.copy(alpha = 0.85f))),
                ),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = GlassSpec.SCRIM_ALPHA.toFloat())))
    }
}

/** Frosted translucent card: semi-transparent white surface, thin light border, 24 dp corners. */
@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.fillMaxWidth().clip(shape)
            .background(White.copy(alpha = GlassSpec.CARD_ALPHA.toFloat()))
            .border(1.dp, White.copy(alpha = GlassSpec.CARD_BORDER_ALPHA.toFloat()), shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) { content() }
}

@Composable
private fun CallScreen(onAnswer: () -> Unit, onFinished: () -> Unit) {
    val calls by CallManager.calls.collectAsState()
    val muted by CallManager.muted.collectAsState()
    val speaker by CallManager.speaker.collectAsState()
    val primary = CallManager.primary(calls)

    LaunchedEffect(primary == null) {
        if (primary == null) { delay(800); if (CallManager.primary() == null) onFinished() }
    }
    if (primary == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF101418)), contentAlignment = Alignment.Center) {
            Text("Hívás vége", color = White, style = MaterialTheme.typography.headlineSmall)
        }
        return
    }

    val ctx = LocalContext.current
    val number = primary.number
    var info by remember(number) { mutableStateOf(CallerContext(number = number)) }
    var loadingDetails by remember(number) { mutableStateOf(true) }
    LaunchedEffect(number) {
        val loader = CallerContextLoader(ctx.applicationContext)
        info = loader.loadBasic(number)
        info = loader.loadFull(number)
        loadingDetails = false
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }

    var showKeypad by remember { mutableStateOf(false) }
    val ringing = primary.state == Call.STATE_RINGING

    Box(Modifier.fillMaxSize()) {
        GlassBackground(info.name, info.contactId)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // --- header: big round photo, name, number ---
            Spacer(Modifier.height(16.dp))
            Box(Modifier.size(140.dp).border(2.dp, White.copy(alpha = 0.5f), CircleShape).padding(4.dp)) {
                Avatar(info.name, size = 132.dp, contactId = info.contactId, highRes = true)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                info.name ?: PhoneNumbers.format(number).ifBlank { "Rejtett szám" },
                color = White, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 38.sp,
            )
            val sub = when {
                info.name != null -> PhoneNumbers.format(number)
                !info.known && number.isNotBlank() -> "nem ismert"
                else -> null
            }
            sub?.let { Text(it, color = White, fontSize = 20.sp, modifier = Modifier.padding(top = 2.dp)) }
            val st = if (primary.state == Call.STATE_ACTIVE && primary.connectTimeMillis > 0)
                duration(now - primary.connectTimeMillis) else stateLabel(primary.state)
            Text(st, color = White, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
            if (calls.size > 1) Text("${calls.size} hívás", color = White, fontSize = 14.sp)

            // --- caller context / keypad ---
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showKeypad && !ringing) InCallKeypad() else ContextCards(info, loadingDetails)
            }

            // --- controls ---
            if (ringing) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 28.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom,
                ) {
                    GlassRoundButton("Elutasítás", "✕", GlassRed) { CallManager.reject() }
                    SwipeUpAnswer(onAnswer)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    GlassToggle(if (muted) "Némítva" else "Némítás", "🔇", muted) { CallManager.toggleMute() }
                    GlassToggle("Kihangosítás", "🔊", speaker) { CallManager.toggleSpeaker() }
                    GlassToggle("Billentyűzet", "⌗", showKeypad) { showKeypad = !showKeypad }
                }
                Spacer(Modifier.height(18.dp))
                GlassRoundButton("Bontás", "✆", GlassRed, Modifier.padding(bottom = 28.dp)) { CallManager.hangup() }
            }
        }
    }
}

@Composable
private fun ContextCards(info: CallerContext, loading: Boolean) {
    @Composable
    fun Item(title: String, body: String) {
        GlassCard {
            Column {
                Text(title, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(body, color = White, fontSize = 17.sp, lineHeight = 22.sp)
            }
        }
    }
    info.organization?.let { Item("Cég", it) }
    @Composable
    fun EventItem(m: EventMatch, past: Boolean) {
        val e = m.event
        val title = when {
            !info.known && m.reason == EventMatchReason.NUMBER ->
                "Naptárban szerepel ez a szám · " + if (past) "utolsó" else "következő"
            past -> "Utolsó esemény"
            else -> "Következő esemény"
        } + if (info.known && m.reason == EventMatchReason.NUMBER) " · szám egyezik" else ""
        val body = buildString {
            append(e.title.ifBlank { "(cím nélkül)" })
            append(" - ")
            append(formatEventDate(e.beginMillis))
            e.location?.takeIf { it.isNotBlank() }?.let { append("\nHelyszín: ").append(it) }
        }
        Item(title, body)
    }
    info.lastEvent?.let { EventItem(it, past = true) }
    info.nextEvent?.let { EventItem(it, past = false) }
    info.lastSms?.let { Item("Utolsó SMS · ${if (it.incoming) "bejövő" else "kimenő"} · ${formatWhen(it.date)}", it.preview) }
    if (info.insights.isNotEmpty()) Item("Megjegyzések", info.insights.joinToString("\n"))
    if (loading) {
        Text("Részletek betöltése...", color = White, fontSize = 14.sp, modifier = Modifier.padding(4.dp))
    } else if (info.known && info.lastEvent == null && info.nextEvent == null && info.lastSms == null &&
        info.insights.isEmpty() && info.organization == null
    ) {
        Text("Nincs kapcsolódó esemény vagy SMS.", color = White, fontSize = 14.sp, modifier = Modifier.padding(4.dp))
    }
    // permission hints: white on a frosted card (red text would fail contrast on the dark scrim)
    if (info.hints.isNotEmpty()) GlassCard { Text(info.hints.joinToString("\n"), color = White, fontSize = 14.sp) }
}

@Composable
private fun InCallKeypad() {
    var typed by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Text(typed, color = White, fontSize = 28.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
    for (r in listOf("123", "456", "789", "*0#")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (c in r) {
                Box(
                    Modifier.size(76.dp).clip(CircleShape)
                        .background(White.copy(alpha = 0.14f))
                        .border(1.dp, White.copy(alpha = GlassSpec.CARD_BORDER_ALPHA.toFloat()), CircleShape)
                        .clickable {
                            typed += c
                            scope.launch { CallManager.dtmfDown(c); delay(180); CallManager.dtmfUp() }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(c.toString(), color = White, fontSize = 30.sp) }
            }
        }
    }
}

/** Translucent toggle: brighter fill when on. */
@Composable
private fun GlassToggle(label: String, glyph: String, on: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape)
                .background(if (on) White.copy(alpha = 0.85f) else White.copy(alpha = 0.14f))
                .border(1.dp, White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(glyph, fontSize = 26.sp, color = if (on) Color.Black else White) }
        Text(label, color = White, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Large round translucent button tinted green or red. */
@Composable
private fun GlassRoundButton(label: String, glyph: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp).clip(CircleShape)
                .background(tint.copy(alpha = 0.78f))
                .border(1.5.dp, White.copy(alpha = 0.45f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(glyph, fontSize = 34.sp, color = White) }
        Text(label, color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Answer button: tap answers, swiping it up (more than ~90 dp) answers too. */
@Composable
private fun SwipeUpAnswer(onAnswer: () -> Unit) {
    var dy by remember { mutableFloatStateOf(0f) }
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 90.dp.toPx() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("▲", color = White, fontSize = 14.sp)
        Box(
            Modifier.offset { IntOffset(0, dy.roundToInt()) }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (-dy > threshold) onAnswer(); dy = 0f },
                        onDragCancel = { dy = 0f },
                    ) { _, drag -> dy = (dy + drag).coerceIn(-threshold * 1.5f, 0f) }
                },
        ) {
            GlassRoundButton("Felvétel", "✆", GlassGreen, onClick = onAnswer)
        }
    }
}
