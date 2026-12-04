package uz.ttpu.notes.data

import androidx.room.TypeConverter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * Q9. Registered once with @TypeConverters on AppDatabase.
 * Plain Kotlin, no Android types: tested on the JVM in ConvertersTest.
 */
class Converters {

    @TypeConverter
    fun instantToMillis(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)

    // JSON, not "a,b,c": a tag that contains a comma or a quote survives the round trip.
    @TypeConverter
    fun stringsToJson(list: List<String>): String = Json.encodeToString(stringList, list)

    @TypeConverter
    fun jsonToStrings(json: String): List<String> = Json.decodeFromString(stringList, json)

    // By NAME: adding or reordering enum constants doesn't change what old rows mean.
    @TypeConverter
    fun priorityToName(priority: Priority): String = priority.name

    @TypeConverter
    fun nameToPriority(name: String): Priority = Priority.valueOf(name)

    private companion object {
        val stringList = ListSerializer(String.serializer())
    }
}
