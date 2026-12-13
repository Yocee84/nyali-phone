package hu.jozsi.phone.ui

import android.Manifest
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import hu.jozsi.phone.search.AlphaIndex
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import android.provider.CallLog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.jozsi.phone.MainActivity
import hu.jozsi.phone.PhoneViewModel
import hu.jozsi.phone.data.Perms
import hu.jozsi.phone.data.RecentGroup
import hu.jozsi.phone.search.MatchKind
import hu.jozsi.phone.search.PhoneNumbers
import hu.jozsi.phone.search.SearchContact

private val tabs = listOf("Kedvencek" to "★", "Előzmények" to "◷", "Névjegyek" to "☰", "Billentyűzet" to "⌗")

@Composable
fun MainScreen(
    vm: PhoneViewModel,
    isDialer: Boolean,
    requestedTab: Int,
    onTabConsumed: () -> Unit,
    onCall: (String) -> Unit,
    onOpenSetup: () -> Unit,
    actions: ContactActions,
) {
    var tab by rememberSaveable { mutableIntStateOf(MainActivity.TAB_RECENTS) }
    LaunchedEffect(requestedTab) {
        if (requestedTab >= 0) { tab = requestedTab; onTabConsumed() }
    }
    val ui = remember { ContactUiState() }
    val callContact: (SearchContact) -> Unit = { c -> ui.withNumber(c, onCall) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, glyph) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(glyph, fontSize = 22.sp) },
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (!isDialer) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().clickable { onOpenSetup() }) {
                    Text(
                        "Nem ez az alapértelmezett telefon app. Koppints a beállításhoz.",
                        modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    MainActivity.TAB_FAVORITES -> FavoritesTab(vm, ui, callContact)
                    MainActivity.TAB_RECENTS -> RecentsTab(vm, ui, onCall)
                    MainActivity.TAB_CONTACTS -> ContactsTab(vm, ui, actions, callContact)
                    else -> KeypadTab(vm, ui, actions, onCall, callContact)
                }
            }
        }
    }

    ContactDialogs(ui, actions)
}

@Composable
private fun permissionHint(perm: String, text: String): Boolean {
    val ctx = LocalContext.current
    if (Perms.has(ctx, perm)) return false
    Text(text, modifier = Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
    return true
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactRow(c: SearchContact, subtitle: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(c.displayName, contactId = c.id)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (c.starred) "★ " else "") + c.displayName,
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = subtitle ?: listOfNotNull(c.organization, c.numbers.firstOrNull()?.let { PhoneNumbers.format(it) })
                .joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// --- Favorites ----------------------------------------------------------------------------------

@Composable
private fun FavoritesTab(vm: PhoneViewModel, ui: ContactUiState, onCall: (SearchContact) -> Unit) {
    if (permissionHint(Manifest.permission.READ_CONTACTS, "Névjegy-engedély nélkül nincsenek kedvencek.")) return
    val search by vm.search.collectAsState()
    val favs = search.all.filter { it.starred && it.numbers.isNotEmpty() }
    if (favs.isEmpty()) {
        Text("Nincs kedvenc névjegy. A névjegyek appban csillagozhatsz.", modifier = Modifier.padding(20.dp))
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        gridItems(favs, key = { it.id }) { c ->
            FavoriteTile(
                c,
                onClick = { onCall(c) },
                onLongClick = { ui.menuFor = c },
            )
        }
    }
}

/** Large square photo (or initial on a coloured tile) with the name under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteTile(c: SearchContact, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val photo = rememberContactPhoto(c.id, highRes = true)
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(avatarColor(c.displayName)),
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) {
                Image(photo, contentDescription = c.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                val letter = c.displayName.trim().firstOrNull { it.isLetter() }?.uppercaseChar()?.toString() ?: "#"
                Text(letter, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Medium)
            }
        }
        Text(
            c.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 2, textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )
    }
}

// --- Recents ------------------------------------------------------------------------------------

@Composable
private fun RecentsTab(vm: PhoneViewModel, ui: ContactUiState, onCall: (String) -> Unit) {
    if (permissionHint(Manifest.permission.READ_CALL_LOG, "Híváslista-engedély nélkül nincsenek előzmények.")) return
    val recents by vm.recents.collectAsState()
    vm.search.collectAsState().value // recompose when contacts load (names)
    if (recents.isEmpty()) {
        Text("Nincs hívás az előzményekben.", modifier = Modifier.padding(20.dp))
        return
    }
    LazyColumn {
        items(recents) { r ->
            val c = vm.contactFor(r.number)
            RecentRow(r, c, onCall) {
                if (c != null) ui.menuFor = c else if (r.number.isNotBlank()) ui.unknownNumber = r.number
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRow(r: RecentGroup, contact: SearchContact?, onCall: (String) -> Unit, onLongClick: () -> Unit) {
    val missed = r.type == CallLog.Calls.MISSED_TYPE || r.type == CallLog.Calls.REJECTED_TYPE
    val (glyph, label) = when (r.type) {
        CallLog.Calls.INCOMING_TYPE -> "↙" to "bejövő"
        CallLog.Calls.OUTGOING_TYPE -> "↗" to "kimenő"
        CallLog.Calls.MISSED_TYPE -> "↙" to "nem fogadott"
        CallLog.Calls.REJECTED_TYPE -> "✕" to "elutasított"
        CallLog.Calls.BLOCKED_TYPE -> "⊘" to "letiltott"
        else -> "•" to ""
    }
    val name = contact?.displayName ?: r.name
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .combinedClickable(enabled = r.number.isNotBlank(), onClick = { onCall(r.number) }, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, contactId = contact?.id)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (name ?: PhoneNumbers.format(r.number).ifBlank { "Rejtett szám" }) + if (r.count > 1) "  (${r.count})" else "",
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (missed) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
            Text(
                "$glyph $label · ${formatWhen(r.date)}" + (if (name != null) " · ${PhoneNumbers.format(r.number)}" else ""),
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (missed) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
        }
    }
}

// --- Contacts -----------------------------------------------------------------------------------

@Composable
private fun ContactsTab(vm: PhoneViewModel, ui: ContactUiState, actions: ContactActions, onCall: (SearchContact) -> Unit) {
    if (permissionHint(Manifest.permission.READ_CONTACTS, "Névjegy-engedély nélkül nincs névjegylista.")) return
    val search by vm.search.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = q, onValueChange = { q = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Keresés: név, cég, megjegyzés, szám") },
                singleLine = true, shape = RoundedCornerShape(28.dp),
            )
            TextButton(onClick = { actions.insert(null) }, modifier = Modifier.size(56.dp)) { Text("+", fontSize = 30.sp) }
        }
        if (q.isBlank()) {
            IndexedContactList(search.all, ui, onCall)
        } else {
            val hits = remember(search, q) { search.searchText(q) }
            if (hits.isEmpty()) Text("Nincs találat.", modifier = Modifier.padding(20.dp))
            LazyColumn {
                items(hits, key = { it.contact.id }) { h ->
                    val sub = when (h.kind) {
                        MatchKind.NUMBER -> h.matchedNumber?.let { PhoneNumbers.format(it) }
                        MatchKind.ORG_OR_NOTE -> listOfNotNull(h.contact.organization, h.contact.note?.take(60)).joinToString(" · ")
                        else -> null
                    }
                    ContactRow(h.contact, sub, onLongClick = { ui.menuFor = h.contact }) { onCall(h.contact) }
                }
            }
        }
    }
}

/** Alphabetical list with sticky letter headers and an A-Z rail on the right edge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IndexedContactList(all: List<SearchContact>, ui: ContactUiState, onCall: (SearchContact) -> Unit) {
    if (all.isEmpty()) {
        Text("Nincs névjegy.", modifier = Modifier.padding(20.dp))
        return
    }
    val sections = remember(all) { AlphaIndex.build(all.map { it.displayName }) }
    val rail = remember(sections) { AlphaIndex.railLabels(sections) }
    // lazy index of each section header: headers before it + items before it
    val headerIndex = remember(sections) {
        buildMap { sections.forEachIndexed { i, sec -> putIfAbsent(sec.label, sec.start + i) } }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var dragLabel by remember { mutableStateOf<String?>(null) }

    fun jump(label: String) {
        if (label == dragLabel) return
        dragLabel = label
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        headerIndex[label]?.let { scope.launch { listState.scrollToItem(it) } }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(end = 28.dp)) {
            sections.forEach { sec ->
                stickyHeader(key = "h_${sec.label}_${sec.start}") {
                    Text(
                        sec.label,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                items(all.subList(sec.start, sec.start + sec.count), key = { it.id }) { c ->
                    ContactRow(c, onLongClick = { ui.menuFor = c }) { onCall(c) }
                }
            }
        }

        // the rail
        var railHeight by remember { mutableIntStateOf(1) }
        fun labelAt(y: Float): String {
            val i = (y / railHeight * rail.size).toInt().coerceIn(0, rail.size - 1)
            return rail[i]
        }
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(28.dp).padding(vertical = 4.dp)
                .onSizeChanged { railHeight = it.height.coerceAtLeast(1) }
                .pointerInput(rail) {
                    detectTapGestures(onPress = { o ->
                        jump(labelAt(o.y))
                        tryAwaitRelease()
                        dragLabel = null
                    })
                }
                .pointerInput(rail) {
                    detectVerticalDragGestures(
                        onDragStart = { o -> jump(labelAt(o.y)) },
                        onDragEnd = { dragLabel = null },
                        onDragCancel = { dragLabel = null },
                    ) { change, _ -> jump(labelAt(change.position.y)) }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            rail.forEach { l ->
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        l, fontSize = if (l.length > 1) 9.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        color = if (l == dragLabel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // big letter bubble while touching the rail
        dragLabel?.let { l ->
            Box(
                Modifier.align(Alignment.Center).size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) { Text(l, color = MaterialTheme.colorScheme.onPrimary, fontSize = 44.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// --- Keypad with T9 -----------------------------------------------------------------------------

private val keyLetters = mapOf(
    '1' to "", '2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO",
    '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '*' to "", '0' to "+", '#' to "",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadTab(
    vm: PhoneViewModel,
    ui: ContactUiState,
    actions: ContactActions,
    onCall: (String) -> Unit,
    onCallContact: (SearchContact) -> Unit,
) {
    val digits by vm.keypad.collectAsState()
    val search by vm.search.collectAsState()
    val ctx = LocalContext.current
    val canSearch = Perms.has(ctx, Manifest.permission.READ_CONTACTS)
    val hits = remember(search, digits) { if (canSearch) search.searchT9(digits).take(30) else emptyList() }

    Column(Modifier.fillMaxSize()) {
        // T9 results above the keypad
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (digits.isNotEmpty() && !canSearch) {
                Text("Névjegy-engedély nélkül nincs névkeresés.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
            LazyColumn {
                items(hits, key = { it.contact.id }) { h ->
                    val sub = if (h.kind == MatchKind.NUMBER) h.matchedNumber?.let { PhoneNumbers.format(it) } else null
                    ContactRow(h.contact, sub, onLongClick = { ui.menuFor = h.contact }) {
                        if (h.kind == MatchKind.NUMBER && h.matchedNumber != null) onCall(h.matchedNumber) else onCallContact(h.contact)
                    }
                }
            }
        }
        HorizontalDivider()
        val unknown = digits.count { it.isDigit() } >= 3 && vm.contactFor(digits) == null
        if (unknown) {
            TextButton(onClick = { actions.insert(digits) }, modifier = Modifier.fillMaxWidth()) {
                Text("Mentés névjegyként", fontSize = 16.sp)
            }
        }
        Text(
            digits.ifEmpty { " " },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 16.dp, end = 16.dp),
            textAlign = TextAlign.Center, fontSize = 32.sp, maxLines = 1, overflow = TextOverflow.StartEllipsis,
        )
        val rows = listOf("123", "456", "789", "*0#")
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (k in r) {
                        Surface(
                            shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(width = 84.dp, height = 64.dp).combinedClickable(
                                onClick = { vm.keypad.value = digits + k },
                                onLongClick = { vm.keypad.value = digits + if (k == '0') '+' else k },
                            ),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(k.toString(), fontSize = 28.sp, fontWeight = FontWeight.Medium)
                                val l = keyLetters[k].orEmpty()
                                if (l.isNotEmpty()) Text(l, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(64.dp))
            Button(
                onClick = { onCall(digits) }, enabled = digits.isNotEmpty(),
                modifier = Modifier.size(width = 120.dp, height = 64.dp), shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = CallGreen, contentColor = Color.White),
            ) { Text("Hívás", fontSize = 18.sp) }
            Surface(
                shape = CircleShape, color = Color.Transparent,
                modifier = Modifier.size(64.dp).combinedClickable(
                    onClick = { vm.keypad.value = digits.dropLast(1) },
                    onLongClick = { vm.keypad.value = "" },
                ),
            ) { Box(contentAlignment = Alignment.Center) { Text("⌫", fontSize = 26.sp) } }
        }
        Spacer(Modifier.height(4.dp))
    }
}
