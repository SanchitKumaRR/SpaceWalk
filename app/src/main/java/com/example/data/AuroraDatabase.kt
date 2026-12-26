package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        AgentStepEntity::class,
        ScheduledCheckInEntity::class,
        AgentMemoryEntity::class,
        SavedRoutineEntity::class,
        CustomToolkitEntity::class,
        CustomToolEntity::class,
        ScriptRunLogEntity::class,
        TaskGraphNodeEntity::class,
        ActionReplayFrameEntity::class,
        PocketItemEntity::class,
        ScreenWatchdogEntity::class,
        SixthSenseTriggerEntity::class,
        ReportCitationEntity::class,
        ScheduledBriefingEntity::class,
        DailyContextEntryEntity::class,
        ModelSlotEntity::class,
        ProjectEntity::class,
        ProjectBotEntity::class,
        ProjectLogEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class AuroraDatabase : RoomDatabase() {
    abstract fun auroraDao(): AuroraDao

    companion object {
        @Volatile
        private var instance: AuroraDatabase? = null

        fun getInstance(context: Context): AuroraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuroraDatabase::class.java,
                    "aurora_spacewalk.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
    }
}
