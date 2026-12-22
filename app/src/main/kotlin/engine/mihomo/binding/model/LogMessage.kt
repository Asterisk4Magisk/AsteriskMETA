@file:UseSerializers(DateSerializer::class)

package engine.mihomo.binding.model

import engine.mihomo.binding.util.DateSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.util.*

@Serializable
data class LogMessage(
    val level: Level,
    val message: String,
    val time: Date,
) {
    @Serializable
    enum class Level {
        @SerialName("debug")
        Debug,
        @SerialName("info")
        Info,
        @SerialName("warning")
        Warning,
        @SerialName("error")
        Error,
        @SerialName("silent")
        Silent,
        @SerialName("unknown")
        Unknown,
    }
}
