package dev.clomie.octavo.feature.licenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.resources.Res
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** [read] は、リソースのファイルを読む */
class LicensesViewModel(
    private val read: suspend (path: String) -> ByteArray = Res::readBytes,
) : ViewModel() {
    val state: StateFlow<LicensesUiState>
        field = MutableStateFlow(LicensesUiState())

    private var reading: Job? = null

    init {
        viewModelScope.launch {
            val software = Json.decodeFromString<List<Software>>(read(LIST).decodeToString())
            state.update { it.copy(software = software) }
        }
    }

    /** [software] のライセンスの文を開く。もう一度押すと閉じる */
    fun toggle(software: Software) {
        reading?.cancel()
        if (state.value.opened?.software == software) {
            state.update { it.copy(opened = null) }
            return
        }
        reading =
            viewModelScope.launch {
                val paragraphs = software.texts.flatMap { paragraphsOf(read(it).decodeToString()) }
                state.update { it.copy(opened = OpenedLicense(software, paragraphs)) }
            }
    }

    private companion object {
        const val LIST = "files/licenses/software.json"
    }
}

data class LicensesUiState(
    val software: List<Software> = emptyList(),
    val opened: OpenedLicense? = null,
)

/** 文を開いているライセンス */
data class OpenedLicense(
    val software: Software,
    val paragraphs: List<String>,
)
