package com.splice.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class SpliceTypeConverters {
    @TypeConverter
    fun fromSourcePlatform(value: SourcePlatform): String = value.name

    @TypeConverter
    fun toSourcePlatform(value: String): SourcePlatform =
        runCatching { SourcePlatform.valueOf(value) }.getOrDefault(SourcePlatform.GENERIC)

    @TypeConverter
    fun fromMediaFormat(value: MediaFormat): String = value.name

    @TypeConverter
    fun toMediaFormat(value: String): MediaFormat =
        runCatching { MediaFormat.valueOf(value) }.getOrDefault(MediaFormat.MP3)

    @TypeConverter
    fun fromOutputQuality(value: OutputQuality): String = value.name

    @TypeConverter
    fun toOutputQuality(value: String): OutputQuality =
        runCatching { OutputQuality.valueOf(value) }.getOrDefault(OutputQuality.AUDIO_192)

    @TypeConverter
    fun fromJobStatus(value: JobStatus): String = value.name

    @TypeConverter
    fun toJobStatus(value: String): JobStatus =
        runCatching { JobStatus.valueOf(value) }.getOrDefault(JobStatus.QUEUED)

    @TypeConverter
    fun fromFailureReason(value: FailureReason): String = value.name

    @TypeConverter
    fun toFailureReason(value: String): FailureReason =
        runCatching { FailureReason.valueOf(value) }.getOrDefault(FailureReason.NONE)
}

@Database(
    entities = [
        QueueItemEntity::class,
        HistoryItemEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(SpliceTypeConverters::class)
abstract class SpliceDatabase : RoomDatabase() {
    abstract fun queueDao(): QueueDao
    abstract fun historyDao(): HistoryDao

    companion object {
        private const val DB_NAME = "splice_queue.db"

        @Volatile
        private var instance: SpliceDatabase? = null

        fun getInstance(context: Context): SpliceDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpliceDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
