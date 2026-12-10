package ru.nto.guestmanagement.mobile.ui.login
import androidx.compose.foundation.layout.*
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
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
private class LoginModel(private val container: AppContainer) : ViewModel() {
    var code by mutableStateOf("")
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    fun login(done: () -> Unit) {
        if (busy) return
        val submittedCode = code
        busy = true
        error = null
        viewModelScope.launch {
            try {
                when (RequestsApi(container.httpClient).auth(submittedCode)) {
                    is ApiResult.Success -> { container.session.save(submittedCode); done() }
                    else -> error = "Не удалось войти. Проверьте код и соединение"
                }
            } finally { busy = false }
        }
    }
}
@Composable
fun LoginScreen(container: AppContainer, sessionExpired: Boolean, onLoggedIn: () -> Unit) {
    val model = containerViewModel { LoginModel(container) }
    LaunchedEffect(Unit) { if (container.session.current() != null) onLoggedIn() }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Заявки на пропуск", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))
        if (sessionExpired) Text("Сессия завершена", Modifier.testTag(TestIds.AUTH_SESSION_EXPIRED))
        OutlinedTextField(model.code, { model.code = it; model.error = null },
            label = { Text("Код сотрудника") }, singleLine = true, enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_CODE))
        model.error?.let { Text(it, Modifier.testTag(TestIds.AUTH_ERROR), color = MaterialTheme.colorScheme.error) }
        Button({ model.login(onLoggedIn) }, enabled = !model.busy && Regex("[A-Za-z0-9]{4}").matches(model.code),
            modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_SUBMIT)) { Text("Войти") }
        if (model.busy) CircularProgressIndicator(Modifier.testTag(TestIds.AUTH_LOADING))
    }
}

