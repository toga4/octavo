package dev.clomie.octavo

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.platform.Platform
import dev.clomie.octavo.feature.login.DeviceFlow
import dev.clomie.octavo.feature.pull.PullApi
import dev.clomie.octavo.feature.pulls.PullsApi

/** アプリが動いている間、1 つだけ作って使い回すもの */
class AppContainer(
    val platform: Platform,
) {
    val session = Session(platform.tokenStore)
    private val gitHub = GitHubClient(platform.httpEngine, session)
    val pullsApi = PullsApi(gitHub)
    val pullApi = PullApi(gitHub)
    val deviceFlow = DeviceFlow(platform.httpEngine, OAUTH_CLIENT_ID)

    companion object {
        /** 公開してよい値で、Secret ではない */
        private const val OAUTH_CLIENT_ID = "Ov23li92V3bhhscU7IxR"

        /** 組織ごとに、このアプリのアクセスを承認・依頼する画面 */
        const val ORGANIZATION_ACCESS_URL = "https://github.com/settings/connections/applications/$OAUTH_CLIENT_ID"
    }
}
