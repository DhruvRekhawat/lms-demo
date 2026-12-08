package app.practicepal.core

import java.util.UUID

object Ids {
    fun event(): String = UUID.randomUUID().toString()
    fun quiz(): String = "q-" + UUID.randomUUID().toString().take(8)
}
