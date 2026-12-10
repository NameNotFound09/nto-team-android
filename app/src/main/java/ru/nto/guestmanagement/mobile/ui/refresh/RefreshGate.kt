package ru.nto.guestmanagement.mobile.ui.refresh
import kotlinx.coroutines.*
class RefreshGate {
    private var job: Job? = null
    fun launch(scope: CoroutineScope, block: suspend () -> Unit): Job? {
        if (job?.isActive == true) return null
        return scope.launch(start = CoroutineStart.LAZY) { block() }.also { job = it; it.start() }
    }
    fun cancel() { job?.cancel(); job = null }
}
