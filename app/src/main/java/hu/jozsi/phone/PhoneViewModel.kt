package hu.jozsi.phone

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.jozsi.phone.data.CallLogRepository
import hu.jozsi.phone.data.ContactsRepository
import hu.jozsi.phone.data.RecentGroup
import hu.jozsi.phone.search.ContactSearch
import hu.jozsi.phone.search.PhoneNumbers
import hu.jozsi.phone.search.SearchContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhoneViewModel(app: Application) : AndroidViewModel(app) {
    private val contactsRepo = ContactsRepository(app)
    private val callLogRepo = CallLogRepository(app)

    private val _search = MutableStateFlow(ContactSearch(emptyList()))
    val search: StateFlow<ContactSearch> = _search

    private val _recents = MutableStateFlow<List<RecentGroup>>(emptyList())
    val recents: StateFlow<List<RecentGroup>> = _recents

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    /** Digits typed on the keypad (survives tab switches). */
    val keypad = MutableStateFlow("")

    fun reload() {
        viewModelScope.launch {
            val (contacts, recents) = withContext(Dispatchers.IO) { contactsRepo.loadAll() to callLogRepo.recent() }
            _search.value = withContext(Dispatchers.Default) { ContactSearch(contacts) }
            byNumber = buildMap {
                for (c in contacts) for (n in c.numbers) {
                    val k = PhoneNumbers.normalize(n).takeLast(9)
                    if (k.isNotEmpty()) putIfAbsent(k, c)
                }
            }
            _recents.value = recents
            _loaded.value = true
        }
    }

    /** Contact name for a call-log number, from the loaded contacts. */
    fun contactFor(number: String): SearchContact? = byNumber[PhoneNumbers.normalize(number).takeLast(9)]

    @Volatile private var byNumber: Map<String, SearchContact> = emptyMap()
}
