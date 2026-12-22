package engine.mihomo.binding.model

import kotlinx.serialization.Serializable

@Serializable
data class FetchStatus(
    val action: Action,
    val args: List<String>,
    val progress: Int,
    val max: Int,
    val subUpload: Long? = null,
    val subDownload: Long? = null,
    val subTotal: Long? = null,
    val subExpire: Long? = null,
    val subUpdateInterval: Long? = null,
    val subContentDisposition: String? = null,
) {
    enum class Action {
        FetchConfiguration,
        Decrypting,
        FetchProviders,
        SubscriptionInfo,
        Verifying,
    }
}
