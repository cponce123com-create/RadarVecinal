package pe.miradar.vecinal.core

import java.time.Duration
import java.time.Instant

/** "hace 3 min" a partir de una fecha ISO del servidor. */
fun timeAgo(iso: String, now: Instant = Instant.now()): String {
    val then = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val elapsed = Duration.between(then, now)
    return when {
        elapsed.toMinutes() < 1 -> "ahora"
        elapsed.toHours() < 1 -> "hace ${elapsed.toMinutes()} min"
        elapsed.toDays() < 1 -> "hace ${elapsed.toHours()} h"
        elapsed.toDays() == 1L -> "ayer"
        else -> "hace ${elapsed.toDays()} días"
    }
}
