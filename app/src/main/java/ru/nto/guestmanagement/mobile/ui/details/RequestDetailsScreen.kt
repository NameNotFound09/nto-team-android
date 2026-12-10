package ru.nto.guestmanagement.mobile.ui.details
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.*
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.*
import ru.nto.guestmanagement.mobile.ui.refresh.*
private class DetailsModel(private val container: AppContainer, private val id: Long) : ViewModel() {
    var details by mutableStateOf<RequestDetails?>(null)
    var error by mutableStateOf(false)
    var cancelError by mutableStateOf<String?>(null)
    var cancelling by mutableStateOf(false)
    var confirm by mutableStateOf(false)
    private val gate = RefreshGate()
    fun load(expired: () -> Unit) {
        gate.launch(viewModelScope) {
            val code = container.session.current()
            if (code == null) { expired(); return@launch }
            when (val result = RequestsApi(container.httpClient).get(code, id)) {
                is ApiResult.Success -> { details = result.value; error = false }
                ApiResult.Unauthorized -> { container.session.clear(); expired() }
                else -> error = true
            }
        }
    }
    fun cancel(expired: () -> Unit) {
        if (cancelling) return
        confirm = false
        cancelling = true
        cancelError = null
        viewModelScope.launch {
            try {
                val code = container.session.current()
                if (code == null) { expired(); return@launch }
                when (val result = RequestsApi(container.httpClient).cancel(code, id)) {
                    is ApiResult.Success -> { details = result.value; error = false }
                    ApiResult.Unauthorized -> { container.session.clear(); expired() }
                    is ApiResult.Conflict -> { cancelError = "Заявка уже рассмотрена"; load(expired) }
                    else -> cancelError = "Не удалось отменить заявку. Проверьте соединение"
                }
            } finally { cancelling = false }
        }
    }
}
@Composable
fun RequestDetailsScreen(container: AppContainer, requestId: Long, onBack: () -> Unit, onSessionExpired: () -> Unit) {
    val model = containerViewModel { DetailsModel(container, requestId) }
    ResumeEffect { model.load(onSessionExpired) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row {
            TextButton(onBack, Modifier.testTag(TestIds.DETAILS_BACK)) { Text("Назад") }
            TextButton({ model.load(onSessionExpired) }, Modifier.testTag(TestIds.DETAILS_REFRESH)) { Text("Обновить") }
        }
        if (model.error) {
            Text(if (model.details == null) "Не удалось загрузить заявку" else "Нет связи",
                Modifier.testTag(if (model.details == null) TestIds.DETAILS_ERROR else TestIds.DETAILS_OFFLINE))
            if (model.details == null) TextButton({ model.load(onSessionExpired) }, Modifier.testTag(TestIds.DETAILS_RETRY)) { Text("Повторить") }
        }
        model.cancelError?.let { Text(it, Modifier.testTag(TestIds.DETAILS_CANCEL_ERROR)) }
        model.details?.let { details ->
            if (details.status == RequestStatus.PENDING) Button(
                { model.confirm = true }, enabled = !model.cancelling,
                modifier = Modifier.fillMaxWidth().testTag(TestIds.DETAILS_CANCEL)
            ) { Text("Отменить заявку") }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(details.id.toString(), Modifier.testTag(TestIds.DETAILS_ID))
                Text(details.fullName, Modifier.testTag(TestIds.DETAILS_NAME), style = MaterialTheme.typography.titleLarge)
                Text(details.phone, Modifier.testTag(TestIds.DETAILS_PHONE))
                details.organization?.let { Text(it, Modifier.testTag(TestIds.DETAILS_ORGANIZATION)) }
                Text(details.purpose, Modifier.testTag(TestIds.DETAILS_PURPOSE))
                Text(formatDateTime(details.validFrom), Modifier.testTag(TestIds.DETAILS_VALID_FROM))
                Text(formatDateTime(details.validTo), Modifier.testTag(TestIds.DETAILS_VALID_TO))
                StatusLabel(details.status, TestIds.DETAILS_STATUS)
                Text(formatDateTime(details.createdAt), Modifier.testTag(TestIds.DETAILS_CREATED_AT))
                Text(formatDateTime(details.updatedAt), Modifier.testTag(TestIds.DETAILS_UPDATED_AT))
                if (details.status == RequestStatus.REJECTED) Text(details.comment.orEmpty(), Modifier.testTag(TestIds.DETAILS_COMMENT))
            }
        }
    }
    if (model.confirm) AlertDialog(
        onDismissRequest = { model.confirm = false },
        title = { Text("Отменить заявку?") },
        text = { Text("После отмены потребуется создать новую заявку.") },
        confirmButton = { TextButton({ model.cancel(onSessionExpired) }, Modifier.testTag(TestIds.DETAILS_CANCEL_CONFIRM)) { Text("Отменить заявку") } },
        dismissButton = { TextButton({ model.confirm = false }, Modifier.testTag(TestIds.DETAILS_CANCEL_DISMISS)) { Text("Назад") } },
    )
}
