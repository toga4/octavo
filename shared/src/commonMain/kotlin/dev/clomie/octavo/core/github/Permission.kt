package dev.clomie.octavo.core.github

/** リポジトリに書き込める利用者の `viewerPermission`。残りの `TRIAGE` と `READ` では書き込めない */
internal val WRITERS = setOf("ADMIN", "MAINTAIN", "WRITE")
