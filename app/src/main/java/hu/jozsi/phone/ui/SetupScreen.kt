package hu.jozsi.phone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class OnboardingState(
    val isDialer: Boolean = false,
    val roleAvailable: Boolean = true,
    val missingPerms: List<String> = emptyList(),
    val fullScreenAllowed: Boolean = true,
    val isXiaomi: Boolean = false,
)

/** First-run screen: default dialer role, runtime permissions, full-screen incoming calls. */
@Composable
fun SetupScreen(
    state: OnboardingState,
    onRequestRole: () -> Unit,
    onRequestPerms: () -> Unit,
    onFullScreenSettings: () -> Unit,
    onXiaomiSettings: () -> Unit,
    onDone: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Nyali Phone", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(if (state.isXiaomi) "Beállítás négy lépésben." else "Beállítás három lépésben.", style = MaterialTheme.typography.bodyLarge)

            Step(
                n = 1, title = "Alapértelmezett telefon app",
                done = state.isDialer,
                body = if (state.isDialer) "Kész: a hívások ezen az appon futnak."
                else if (!state.roleAvailable) "Ezen a készüléken a telefon-szerep nem elérhető."
                else "Csak így tudja az app fogadni és kezelni a hívásokat.",
                button = if (state.isDialer || !state.roleAvailable) null else "Beállítás alapértelmezettnek",
                onClick = onRequestRole,
            )
            Step(
                n = 2, title = "Engedélyek",
                done = state.missingPerms.isEmpty(),
                body = if (state.missingPerms.isEmpty()) "Minden engedély megvan."
                else "Hiányzik: " + state.missingPerms.joinToString(", ") +
                    ". Ami hiányzik, az a funkció kimarad, az app nem áll le.",
                button = if (state.missingPerms.isEmpty()) null else "Engedélyek megadása",
                onClick = onRequestPerms,
            )
            Step(
                n = 3, title = "Teljes képernyős bejövő hívás",
                done = state.fullScreenAllowed,
                body = if (state.fullScreenAllowed) "Engedélyezve."
                else "Zárolt képernyőn enélkül csak értesítés jelenik meg a bejövő hívásról.",
                button = if (state.fullScreenAllowed) null else "Beállítások megnyitása",
                onClick = onFullScreenSettings,
            )

            if (state.isXiaomi) Step(
                n = 4, title = "Xiaomi zárolt képernyő",
                done = false,
                body = "Xiaomi: Egyéb engedélyek - Megjelenítés a zárolási képernyőn, Felugró ablakok megjelenítése háttérben",
                button = "Xiaomi engedélyek megnyitása",
                onClick = onXiaomiSettings,
            )

            Spacer(Modifier.height(8.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (state.isDialer) "Tovább" else "Tovább beállítás nélkül")
            }
        }
    }
}

@Composable
private fun Step(n: Int, title: String, done: Boolean, body: String, button: String?, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$n. $title" + if (done) "  ✓" else "", style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyLarge)
            if (button != null) OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(button) }
        }
    }
}
