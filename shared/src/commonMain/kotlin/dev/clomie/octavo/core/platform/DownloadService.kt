package dev.clomie.octavo.core.platform

/** 端末にファイルを保存する、OS の機能。保存はアプリを閉じても続き、OS も進み具合と終わりを通知で見せる */
interface DownloadService {
    /**
     * [url] のファイルを [name] の名前で保存し始め、[stateOf] と [cancel] に渡す番号を返す。
     *
     * 始められなければ `IOException` を投げる。
     */
    fun start(
        url: String,
        name: String,
    ): Long

    /** 保存の状態。利用者が通知から消したら null を返す */
    fun stateOf(id: Long): DownloadState?

    fun cancel(id: Long)
}

/** ファイルの保存の状態 */
sealed interface DownloadState {
    data class Running(
        /** 保存したバイト数 */
        val bytes: Long,
        /** ファイルの大きさ。まだ分からなければ null */
        val total: Long?,
    ) : DownloadState

    data object Saved : DownloadState

    data object Failed : DownloadState
}
