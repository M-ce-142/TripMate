package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TripMateDao {

    @Query("SELECT * FROM user_profile LIMIT 1")
    fun observeUserProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile LIMIT 1")
    suspend fun getUserProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM expense_groups ORDER BY isSampleData ASC, updatedAt DESC")
    fun observeGroups(): Flow<List<ExpenseGroupEntity>>

    @Query("SELECT COUNT(*) FROM expense_groups")
    suspend fun countGroups(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: ExpenseGroupEntity)

    @Update
    suspend fun updateGroup(group: ExpenseGroupEntity)

    @Query("DELETE FROM expense_groups WHERE id = :groupId")
    suspend fun deleteGroupById(groupId: String)

    @Query("DELETE FROM expense_groups WHERE isSampleData = 1")
    suspend fun deleteAllSampleGroups()

    @Query("SELECT * FROM group_members ORDER BY isCurrentUser DESC, displayName ASC")
    fun observeAllMembers(): Flow<List<MemberEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(member: MemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<MemberEntity>)

    @Query("DELETE FROM group_members WHERE id = :memberId")
    suspend fun deleteMemberById(memberId: String)

    @Query("SELECT * FROM expenses ORDER BY dateMillis DESC, createdAt DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expense_splits")
    fun observeAllSplits(): Flow<List<ExpenseSplitEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSplits(splits: List<ExpenseSplitEntity>)

    @Query("DELETE FROM expense_splits WHERE expenseId = :expenseId")
    suspend fun deleteSplitsForExpense(expenseId: String)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: String)

    @Transaction
    suspend fun saveExpenseWithSplits(expense: ExpenseEntity, splits: List<ExpenseSplitEntity>) {
        upsertExpense(expense)
        deleteSplitsForExpense(expense.id)
        upsertSplits(splits)
    }

    @Query("SELECT * FROM settlements ORDER BY dateMillis DESC, createdAt DESC")
    fun observeAllSettlements(): Flow<List<SettlementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettlement(settlement: SettlementEntity)

    @Query("DELETE FROM settlements WHERE id = :settlementId")
    suspend fun deleteSettlementById(settlementId: String)

    @Query("SELECT * FROM expense_groups WHERE id = :groupId LIMIT 1")
    suspend fun getGroupById(groupId: String): ExpenseGroupEntity?

    @Query("SELECT * FROM group_members WHERE groupId = :groupId")
    suspend fun getMembersForGroup(groupId: String): List<MemberEntity>

    @Query("SELECT * FROM group_members WHERE id = :memberId LIMIT 1")
    suspend fun getMemberById(memberId: String): MemberEntity?

    @Query("SELECT * FROM group_invitations ORDER BY createdAt DESC")
    fun observeAllInvitations(): Flow<List<GroupInvitationEntity>>

    @Query("SELECT * FROM group_invitations WHERE UPPER(inviteCode) = UPPER(:code) LIMIT 1")
    suspend fun getInvitationByCode(code: String): GroupInvitationEntity?

    @Query("SELECT * FROM group_invitations WHERE groupId = :groupId ORDER BY createdAt DESC")
    suspend fun getInvitationsForGroup(groupId: String): List<GroupInvitationEntity>

    @Query("UPDATE group_invitations SET isActive = 0 WHERE groupId = :groupId")
    suspend fun deactivateInvitationsForGroup(groupId: String)

    @Query("UPDATE group_invitations SET isActive = 0 WHERE id = :invitationId")
    suspend fun deactivateInvitationById(invitationId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvitation(invitation: GroupInvitationEntity)

    @Query("SELECT * FROM expense_groups WHERE isSyncedToCloud = 1")
    suspend fun getSyncedGroups(): List<ExpenseGroupEntity>

    @Query("SELECT * FROM expenses WHERE groupId = :groupId")
    suspend fun getExpensesForGroup(groupId: String): List<ExpenseEntity>

    @Query("SELECT * FROM expense_splits WHERE expenseId = :expenseId")
    suspend fun getSplitsForExpense(expenseId: String): List<ExpenseSplitEntity>

    @Query("SELECT * FROM settlements WHERE groupId = :groupId")
    suspend fun getSettlementsForGroup(groupId: String): List<SettlementEntity>

    @Query("DELETE FROM group_members WHERE groupId = :groupId")
    suspend fun deleteMembersForGroup(groupId: String)

    @Query("DELETE FROM expenses WHERE groupId = :groupId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedExpensesForGroup(groupId: String)

    @Query("DELETE FROM settlements WHERE groupId = :groupId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedSettlementsForGroup(groupId: String)

    @Query("DELETE FROM group_invitations WHERE groupId = :groupId")
    suspend fun deleteInvitationsForGroup(groupId: String)

    @Transaction
    suspend fun replaceRemoteGroupSnapshot(
        group: ExpenseGroupEntity,
        members: List<MemberEntity>,
        invitations: List<GroupInvitationEntity>,
        expenses: List<ExpenseEntity>,
        splits: List<ExpenseSplitEntity>,
        settlements: List<SettlementEntity>,
    ) {
        val existing = getGroupById(group.id)
        if (existing == null) {
            upsertGroup(group)
        } else {
            updateGroup(group)
        }
        deleteMembersForGroup(group.id)
        upsertMembers(members)
        if (invitations.isNotEmpty() || group.isRemoteAdmin) {
            deleteInvitationsForGroup(group.id)
            invitations.forEach { upsertInvitation(it) }
        }
        deleteSyncedExpensesForGroup(group.id)
        expenses.forEach { exp ->
            upsertExpense(exp)
            deleteSplitsForExpense(exp.id)
        }
        upsertSplits(splits)
        deleteSyncedSettlementsForGroup(group.id)
        settlements.forEach { upsertSettlement(it) }
    }
}
