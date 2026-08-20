package com.carepill.family.data.local

import androidx.room.TypeConverter
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.UnableReason
import java.time.Instant
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun instantToEpochMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMillisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun frequencyTypeToString(value: FrequencyType?): String? = value?.name

    @TypeConverter
    fun stringToFrequencyType(value: String?): FrequencyType? = value?.let(FrequencyType::valueOf)

    @TypeConverter
    fun doseStatusToString(value: DoseStatus?): String? = value?.name

    @TypeConverter
    fun stringToDoseStatus(value: String?): DoseStatus? = value?.let(DoseStatus::valueOf)

    @TypeConverter
    fun unableReasonToString(value: UnableReason?): String? = value?.name

    @TypeConverter
    fun stringToUnableReason(value: String?): UnableReason? = value?.let(UnableReason::valueOf)
}
