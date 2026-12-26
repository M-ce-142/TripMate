package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val email: String,
    val phoneNumber: String,
    val isEmailVerified: Boolean,
    val isPhoneVerified: Boolean,
    val authConnected: Boolean,
    val updatedAt: Long,
)

@Entity(tableName = "expense_groups")
data class ExpenseGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val type: String,
    val coverKey: String,
    val isSampleData: Boolean,
    val createdByUserId: String,
    val maxMembers: Int = 6,
    val tripDateLabel: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String,
    val remoteAccessToken: String = "",
    val isRemoteAdmin: Boolean = true,
    val isSyncedToCloud: Boolean = false,
)

@Entity(
    tableName = "group_members",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("groupId")],
)
data class MemberEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val userId: String?,
    val displayName: String,
    val email: String,
    val phoneNumber: String,
    val role: String,
    val isCurrentUser: Boolean,
    val isSampleData: Boolean,
    val avatarColorHex: Long,
    val syncStatus: String,
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("groupId")],
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val description: String,
    val amountPaise: Long,
    val payerMemberId: String,
    val createdByMemberId: String = "",
    val category: String,
    val splitMode: String,
    val dateMillis: Long,
    val notes: String,
    val isSampleData: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String,
)

@Entity(
    tableName = "expense_splits",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("expenseId"), Index("memberId")],
)
data class ExpenseSplitEntity(
    @PrimaryKey val id: String,
    val expenseId: String,
    val memberId: String,
    val sharePaise: Long,
    val percentageBasisPoints: Int?,
)

@Entity(
    tableName = "settlements",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("groupId")],
)
data class SettlementEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val amountPaise: Long,
    val paymentMethod: String,
    val dateMillis: Long,
    val note: String,
    val isSampleData: Boolean,
    val createdAt: Long,
    val syncStatus: String,
)

@Entity(
    tableName = "group_invitations",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("groupId"), Index("inviteCode", unique = true)],
)
data class GroupInvitationEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val channel: String,
    val contactValue: String,
    val inviteCode: String,
    val isActive: Boolean = true,
    val expiresAtMillis: Long = 0L,
    val createdByMemberId: String = "",
    val createdAt: Long,
    val syncStatus: String,
)
