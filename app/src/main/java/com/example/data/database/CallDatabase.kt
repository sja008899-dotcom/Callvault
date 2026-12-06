package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class CallTypeConverters {
    @TypeConverter
    fun fromDirection(value: CallDirection): String = value.name

    @TypeConverter
    fun toDirection(value: String): CallDirection =
        runCatching { CallDirection.valueOf(value) }.getOrDefault(CallDirection.UNKNOWN)

    @TypeConverter
    fun fromAudioSource(value: AudioSourceLabel): String = value.name

    @TypeConverter
    fun toAudioSource(value: String): AudioSourceLabel =
        runCatching { AudioSourceLabel.valueOf(value) }.getOrDefault(AudioSourceLabel.NONE)

    @TypeConverter
    fun fromRecordingStatus(value: RecordingStatus): String = value.name

    @TypeConverter
    fun toRecordingStatus(value: String): RecordingStatus =
        runCatching { RecordingStatus.valueOf(value) }.getOrDefault(RecordingStatus.UNSUPPORTED)
}

@Database(
    entities = [CallEntity::class, ImportedFileEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(CallTypeConverters::class)
abstract class CallDatabase : RoomDatabase() {
    abstract fun callDao(): CallDao

    companion object {
        @Volatile
        private var INSTANCE: CallDatabase? = null

        fun getInstance(context: Context): CallDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CallDatabase::class.java,
                    "callvault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
