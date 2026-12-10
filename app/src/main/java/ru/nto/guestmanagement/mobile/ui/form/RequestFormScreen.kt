package ru.nto.guestmanagement.mobile.ui.form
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
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import ru.nto.guestmanagement.mobile.data.*
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
private class FormModel(private val container: AppContainer) : ViewModel() {
    var values by mutableStateOf(List(7) { "" })
    var attempted by mutableStateOf(false)
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
    var serverErrors by mutableStateOf<Map<String, String>>(emptyMap())
    var commonError by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    private val keys = listOf("fullName", "phone", "organization", "purpose", "date", "validFrom", "validTo")
    fun edit(index: Int, text: String) {
        values = values.toMutableList().also { it[index] = text }
        serverErrors = serverErrors - keys[index]
        commonError = null
        if (attempted) validate()
    }
    private fun date(): LocalDate? = try {
        require(Regex("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}").matches(values[4]))
        LocalDate.parse(values[4], DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT))
    } catch (_: Exception) { null }
    private fun time(index: Int): LocalTime? = try {
        require(Regex("[0-9]{2}:[0-9]{2}").matches(values[index]))
        LocalTime.parse(values[index], DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT))
    } catch (_: Exception) { null }
    private fun validate() {
        val result = linkedMapOf<String, String>()
        if (values[0].trim().length !in 5..150) result["fullName"] = "Введите ФИО от 5 до 150 символов"
        if (!Regex("\\+7[0-9]{10}").matches(values[1].trim())) result["phone"] = "Введите +7 и 10 цифр"
        if (values[2].trim().length > 150) result["organization"] = "Не более 150 символов"
        if (values[3].trim().length !in 5..200) result["purpose"] = "Укажите цель от 5 до 200 символов"
        val day = date()
        val from = time(5)
        val to = time(6)
        if (day == null) result["date"] = "Введите существующую дату"
        if (from == null) result["validFrom"] = "Введите время ЧЧ:ММ"
        if (to == null) result["validTo"] = "Введите время ЧЧ:ММ"
        if (day != null && from != null && day.atTime(from) < container.timeProvider.now()) result["validFrom"] = "Начало уже прошло"
        if (from != null && to != null && to <= from) result["validTo"] = "Окончание должно быть позже начала"
        errors = result
    }
    fun submit(created: () -> Unit, expired: () -> Unit) {
        if (busy) return
        attempted = true
        validate()
        if (errors.isNotEmpty()) return
        serverErrors = emptyMap()
        commonError = null
        busy = true
        val normalized = values.map(String::trim)
        val day = requireNotNull(date())
        val body = CreateRequestBody(normalized[0], normalized[1], normalized[2].ifEmpty { null }, normalized[3],
            day.atTime(requireNotNull(time(5))).toApi(), day.atTime(requireNotNull(time(6))).toApi())
        viewModelScope.launch {
            try {
                val code = container.session.current()
                if (code == null) { expired(); return@launch }
                when (val result = RequestsApi(container.httpClient).create(code, body)) {
                    is ApiResult.Success -> created()
                    ApiResult.Unauthorized -> { container.session.clear(); expired() }
                    is ApiResult.FieldErrors -> serverErrors = result.errors
                    is ApiResult.Conflict -> commonError = "На это время уже есть заявка для указанного телефона"
                    else -> commonError = "Не удалось отправить заявку. Проверьте соединение"
                }
            } finally { busy = false }
        }
    }
}
@Composable
fun RequestFormScreen(container: AppContainer, onBack: () -> Unit, onCreated: () -> Unit, onSessionExpired: () -> Unit) {
    val model = containerViewModel { FormModel(container) }
    val labels = listOf("ФИО", "Телефон", "Организация", "Цель", "Дата ДД.ММ.ГГГГ", "Начало ЧЧ:ММ", "Окончание ЧЧ:ММ")
    val keys = listOf("fullName", "phone", "organization", "purpose", "date", "validFrom", "validTo")
    val tags = listOf(TestIds.FORM_FULL_NAME, TestIds.FORM_PHONE, TestIds.FORM_ORGANIZATION, TestIds.FORM_PURPOSE, TestIds.FORM_DATE, TestIds.FORM_TIME_FROM, TestIds.FORM_TIME_TO)
    val errorTags = listOf(TestIds.FORM_ERROR_FULL_NAME, TestIds.FORM_ERROR_PHONE, TestIds.FORM_ERROR_ORGANIZATION, TestIds.FORM_ERROR_PURPOSE, TestIds.FORM_ERROR_DATE, TestIds.FORM_ERROR_VALID_FROM, TestIds.FORM_ERROR_VALID_TO)
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onBack, Modifier.testTag(TestIds.FORM_BACK)) { Text("Назад") }
        Text("Новая заявка", style = MaterialTheme.typography.headlineSmall)
        labels.forEachIndexed { index, label ->
            val error = model.serverErrors[keys[index]] ?: model.errors[keys[index]]
            OutlinedTextField(model.values[index], { model.edit(index, it) }, label = { Text(label) },
                singleLine = true, isError = error != null, enabled = !model.busy,
                modifier = Modifier.fillMaxWidth().testTag(tags[index]))
            error?.let { Text(it, Modifier.testTag(errorTags[index]), color = MaterialTheme.colorScheme.error) }
        }
        model.commonError?.let { Text(it, Modifier.testTag(TestIds.FORM_ERROR_COMMON)) }
        if (model.busy) CircularProgressIndicator(Modifier.testTag(TestIds.FORM_LOADING))
        Button({ model.submit(onCreated, onSessionExpired) }, enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().testTag(TestIds.FORM_SUBMIT)) { Text("Отправить") }
    }
}
