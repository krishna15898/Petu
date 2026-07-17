package com.example.petu.feature.todo.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/** java.time.DayOfWeek has no built-in KSerializer - it's a JDK enum, not a Kotlin one. */
object DayOfWeekSerializer : KSerializer<DayOfWeek> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("DayOfWeek", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: DayOfWeek) = encoder.encodeString(value.name)
    override fun deserialize(decoder: Decoder): DayOfWeek = DayOfWeek.valueOf(decoder.decodeString())
}

/**
 * A small RRULE subset (see docs/super-app/04-feature-specs/todo.md) - enough for
 * "every day" / "every Mon+Wed" / "the 15th of every month" / "every year", not a
 * full iCal RRULE implementation. `interval` defaults to 1 (every occurrence).
 */
@Serializable
sealed class Recurrence {
    abstract val interval: Int?

    @Serializable
    data class Daily(override val interval: Int? = null) : Recurrence()

    @Serializable
    data class Weekly(
        val days: Set<@Serializable(with = DayOfWeekSerializer::class) DayOfWeek>,
        override val interval: Int? = null,
    ) : Recurrence()

    @Serializable
    data class Monthly(val dayOfMonth: Int, override val interval: Int? = null) : Recurrence()

    @Serializable
    data class Yearly(override val interval: Int? = null) : Recurrence()

    /** Materialize-on-complete: the next occurrence's due instant after [from]. */
    fun nextOccurrenceAfter(from: Instant): Instant {
        val zone = ZoneId.systemDefault()
        val base = from.atZone(zone)
        val step = interval?.coerceAtLeast(1) ?: 1
        return when (this) {
            is Daily -> base.plusDays(step.toLong())
            is Yearly -> base.plusYears(step.toLong())
            is Monthly -> {
                val target = base.plusMonths(step.toLong())
                target.withDayOfMonth(dayOfMonth.coerceAtMost(target.toLocalDate().lengthOfMonth()))
            }
            is Weekly -> {
                // `interval` (skip N-1 weeks) isn't handled yet for Weekly - always
                // returns the very next matching weekday. Fine for the common "every
                // Mon+Wed" case; revisit if "every other Tuesday" is ever needed.
                require(days.isNotEmpty()) { "Weekly recurrence needs at least one day" }
                var candidate = base.plusDays(1)
                while (candidate.dayOfWeek !in days) candidate = candidate.plusDays(1)
                candidate
            }
        }.toInstant()
    }
}
