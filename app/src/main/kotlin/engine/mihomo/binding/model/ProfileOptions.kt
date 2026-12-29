package engine.mihomo.binding.model

import kotlinx.serialization.Serializable

@Serializable
data class ProfileOptions(
    val userAgent: String = "",
    val requestHeaders: Map<String, String> = emptyMap(),
    val proxy: FetchProxy? = null,
    val ageKey: String = "",
)

@Serializable
data class FetchProxy(
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
)
