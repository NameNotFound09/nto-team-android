package ru.nto.guestmanagement.mobile.ui.list
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.*
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.*
import ru.nto.guestmanagement.mobile.ui.refresh.*
private class ListModel(private val container: AppContainer) : ViewModel() {
    var filter by mutableStateOf<RequestStatus?>(null)
    var rows by mutableStateOf<List<RequestSummary>?>(null)
    var error by mutableStateOf(false)
    var busy by mutableStateOf(false)
    private val gate = RefreshGate()
    fun load(expired: () -> Unit) {
        gate.launch(viewModelScope) {
            busy = true
            try {
                val code = container.session.current()
                if (code == null) { expired(); return@launch }
                when (val result = RequestsApi(container.httpClient).list(code, filter)) {
                    is ApiResult.Success -> { rows = result.value; error = false }
                    ApiResult.Unauthorized -> { container.session.clear(); expired() }
                    else -> error = true
                }
            } finally { busy = false }
        }
    }
    fun logout(done: () -> Unit) { viewModelScope.launch { container.session.clear(); done() } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestListScreen(container: AppContainer, onOpenDetails: (Long) -> Unit, onAddRequest: () -> Unit, onLogout: () -> Unit, onSessionExpired: () -> Unit) {
    val model = containerViewModel { ListModel(container) }
    ResumeEffect { model.load(onSessionExpired) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("Заявки", style = MaterialTheme.typography.headlineMedium)
        Row {
            TextButton({ model.load(onSessionExpired) }, Modifier.testTag(TestIds.REQUESTS_REFRESH)) { Text("Обновить") }
            TextButton({ model.logout(onLogout) }, Modifier.testTag(TestIds.REQUESTS_LOGOUT)) { Text("Выйти") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val filters = listOf(null) + RequestStatus.entries
            val labels = listOf("Все", "На рассмотрении", "Одобрены", "Отклонены", "Отменены")
            val tags = listOf(TestIds.REQUESTS_FILTER_ALL, TestIds.REQUESTS_FILTER_PENDING, TestIds.REQUESTS_FILTER_APPROVED, TestIds.REQUESTS_FILTER_REJECTED, TestIds.REQUESTS_FILTER_CANCELLED)
            filters.forEachIndexed { index, status ->
                FilterChip(selected = model.filter == status, onClick = {
                    if (!model.busy && model.filter != status) { model.filter = status; model.load(onSessionExpired) }
                }, label = { Text(labels[index]) }, modifier = Modifier.testTag(tags[index]))
            }
        }
        Button(onAddRequest, Modifier.fillMaxWidth().testTag(TestIds.REQUESTS_ADD)) { Text("Новая заявка") }
        if (model.error) Text(if (model.rows == null) "Не удалось загрузить заявки" else "Нет связи",
            Modifier.testTag(if (model.rows == null) TestIds.REQUESTS_ERROR else TestIds.REQUESTS_OFFLINE))
        if (model.rows?.isEmpty() == true) Text("Заявок нет", Modifier.testTag(TestIds.REQUESTS_EMPTY))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(model.rows.orEmpty(), key = { _, row -> row.id }) { index, row ->
                Card(Modifier.fillMaxWidth().testTag(TestIds.requestsPos(index))
                    .pointerInput(row.id) { detectTapGestures { onOpenDetails(row.id) } }
                    .semantics { onClick { onOpenDetails(row.id); true } }) {
                    Column(Modifier.padding(10.dp)) {
                        Text(row.fullName, Modifier.testTag(TestIds.REQUEST_NAME))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(formatDate(row.validFrom), Modifier.testTag(TestIds.REQUEST_DATE))
                            Text(formatInterval(row.validFrom, row.validTo), Modifier.testTag(TestIds.REQUEST_TIME))
                        }
                        StatusLabel(row.status, TestIds.REQUEST_STATUS)
                    }
                }
            }
        }
    }
}
