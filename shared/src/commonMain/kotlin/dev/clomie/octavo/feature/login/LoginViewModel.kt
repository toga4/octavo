package dev.clomie.octavo.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LoginViewModel(
    private val deviceFlow: DeviceFlow,
    private val session: Session,
) : ViewModel() {
    private val mutableState = MutableStateFlow<LoginState>(LoginState.Requesting)
    val state: StateFlow<LoginState> = mutableState.asStateFlow()

    init {
        start()
    }

    fun start() {
        mutableState.value = LoginState.Requesting
        viewModelScope.launch {
            mutableState.value =
                try {
                    val code = deviceFlow.requestCode()
                    mutableState.value = LoginState.Waiting(code.userCode, code.verificationUri)
                    when (val answer = deviceFlow.awaitAnswer(code)) {
                        is DeviceFlow.Answer.Approved -> {
                            session.signIn(answer.token)
                            return@launch
                        }

                        DeviceFlow.Answer.Denied -> {
                            LoginState.Failed("拒否された")
                        }

                        DeviceFlow.Answer.Expired -> {
                            LoginState.Failed("期限切れ")
                        }
                    }
                } catch (e: GitHubException) {
                    LoginState.Failed(e.message.orEmpty())
                }
        }
    }
}

sealed interface LoginState {
    data object Requesting : LoginState

    data class Waiting(
        val userCode: String,
        val verificationUri: String,
    ) : LoginState

    data class Failed(
        val reason: String,
    ) : LoginState
}
