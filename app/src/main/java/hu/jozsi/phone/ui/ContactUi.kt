package hu.jozsi.phone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hu.jozsi.phone.search.PhoneNumbers
import hu.jozsi.phone.search.SearchContact

/** Contact operations provided by the activity (intents, deletion with permission). */
class ContactActions(
    val call: (String) -> Unit,
    val sms: (String) -> Unit,
    /** Opens the system contact editor. */
    val edit: (SearchContact) -> Unit,
    /** Opens the system "new contact" editor, prefilled with the number if given. */
    val insert: (String?) -> Unit,
    /** Deletes after the user already confirmed (asks WRITE_CONTACTS on first use). */
    val delete: (SearchContact) -> Unit,
)

/** Which contact dialogs are open. Hoisted in MainScreen, shared by every tab. */
@Stable
class ContactUiState {
    var menuFor by mutableStateOf<SearchContact?>(null)
    var sheetFor by mutableStateOf<SearchContact?>(null)
    var confirmDelete by mutableStateOf<SearchContact?>(null)
    /** Number picker: contact + what to do with the chosen number. */
    var pickFor by mutableStateOf<Pair<SearchContact, (String) -> Unit>?>(null)
    /** Menu for a number that is not in the contacts. */
    var unknownNumber by mutableStateOf<String?>(null)

    /** Run [action] on the contact's number, asking which one when there are several. */
    fun withNumber(c: SearchContact, action: (String) -> Unit) {
        when (c.numbers.size) {
            0 -> {}
            1 -> action(c.numbers[0])
            else -> pickFor = c to action
        }
    }
}

@Composable
private fun MenuItem(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

/** All contact dialogs: long-press menu, detail sheet, number picker, delete confirmation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDialogs(ui: ContactUiState, actions: ContactActions) {
    ui.menuFor?.let { c ->
        AlertDialog(
            onDismissRequest = { ui.menuFor = null },
            title = { Text(c.displayName) },
            text = {
                Column {
                    if (c.numbers.isNotEmpty()) {
                        MenuItem("Hívás") { ui.menuFor = null; ui.withNumber(c, actions.call) }
                        MenuItem("SMS") { ui.menuFor = null; ui.withNumber(c, actions.sms) }
                    }
                    MenuItem("Részletek") { ui.menuFor = null; ui.sheetFor = c }
                    MenuItem("Szerkesztés") { ui.menuFor = null; actions.edit(c) }
                    MenuItem("Törlés", danger = true) { ui.menuFor = null; ui.confirmDelete = c }
                }
            },
            confirmButton = { TextButton(onClick = { ui.menuFor = null }) { Text("Mégse") } },
        )
    }

    ui.unknownNumber?.let { n ->
        AlertDialog(
            onDismissRequest = { ui.unknownNumber = null },
            title = { Text(PhoneNumbers.format(n)) },
            text = {
                Column {
                    MenuItem("Hívás") { ui.unknownNumber = null; actions.call(n) }
                    MenuItem("SMS") { ui.unknownNumber = null; actions.sms(n) }
                    MenuItem("Mentés névjegyként") { ui.unknownNumber = null; actions.insert(n) }
                }
            },
            confirmButton = { TextButton(onClick = { ui.unknownNumber = null }) { Text("Mégse") } },
        )
    }

    ui.pickFor?.let { (c, action) ->
        AlertDialog(
            onDismissRequest = { ui.pickFor = null },
            title = { Text(c.displayName) },
            text = {
                Column {
                    c.numbers.forEach { n -> MenuItem(PhoneNumbers.format(n)) { ui.pickFor = null; action(n) } }
                }
            },
            confirmButton = { TextButton(onClick = { ui.pickFor = null }) { Text("Mégse") } },
        )
    }

    ui.confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { ui.confirmDelete = null },
            title = { Text("Névjegy törlése") },
            text = { Text("Biztosan törlöd: ${c.displayName}?", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                Button(
                    onClick = { ui.confirmDelete = null; ui.sheetFor = null; actions.delete(c) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Törlés") }
            },
            dismissButton = { TextButton(onClick = { ui.confirmDelete = null }) { Text("Mégse") } },
        )
    }

    ui.sheetFor?.let { c ->
        ModalBottomSheet(onDismissRequest = { ui.sheetFor = null }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(c.displayName, size = 112.dp, contactId = c.id, highRes = true)
                Spacer(Modifier.height(10.dp))
                Text(
                    (if (c.starred) "★ " else "") + c.displayName,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
                c.organization?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.height(12.dp))
                c.numbers.forEach { n ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(PhoneNumbers.format(n), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { actions.sms(n) }) { Text("SMS") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { ui.sheetFor = null; actions.call(n) }, colors = ButtonDefaults.buttonColors(containerColor = CallGreen)) {
                            Text("Hívás")
                        }
                    }
                }
                if (c.emails.isNotEmpty()) {
                    HorizontalDivider()
                    c.emails.forEach { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) }
                }
                c.note?.let {
                    HorizontalDivider()
                    Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { ui.sheetFor = null; actions.edit(c) }, modifier = Modifier.weight(1f).height(52.dp)) {
                        Text("Szerkesztés")
                    }
                    OutlinedButton(onClick = { ui.confirmDelete = c }, modifier = Modifier.weight(1f).height(52.dp)) {
                        Text("Törlés", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
