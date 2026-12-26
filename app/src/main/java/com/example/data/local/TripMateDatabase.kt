package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        ExpenseGroupEntity::class,
        MemberEntity::class,
        ExpenseEntity::class,
        ExpenseSplitEntity::class,
        SettlementEntity::class,
        GroupInvitationEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class TripMateDatabase : RoomDatabase() {
    abstract fun tripMateDao(): TripMateDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN maxMembers INTEGER NOT NULL DEFAULT 6")
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN tripDateLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN createdByMemberId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE group_invitations ADD COLUMN isActive INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE group_invitations ADD COLUMN expiresAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE group_invitations ADD COLUMN createdByMemberId TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_group_invitations_inviteCode ON group_invitations (inviteCode)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN remoteAccessToken TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN isRemoteAdmin INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE expense_groups ADD COLUMN isSyncedToCloud INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: TripMateDatabase? = null

        fun getInstance(context: Context): TripMateDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TripMateDatabase::class.java,
                    "tripmate_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
