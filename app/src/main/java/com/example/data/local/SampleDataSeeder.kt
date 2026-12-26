package com.example.data.local

import com.example.data.AvatarPalette
import com.example.data.BalanceCalculator
import com.example.data.ExpenseCategory
import com.example.data.GroupType
import com.example.data.MemberRole
import com.example.data.PaymentMethod
import com.example.data.SplitMode
import com.example.data.SyncStatus
import java.util.Calendar

object SampleDataSeeder {
    const val LOCAL_USER_ID = "local_user_self"
    const val SAMPLE_GROUP_ID = "sample_group_gujarat_2026"

    private fun daysAgoMillis(days: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -days)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    suspend fun ensureDefaultProfile(dao: TripMateDao) {
        if (dao.getUserProfileOnce() == null) {
            dao.upsertUserProfile(
                UserProfileEntity(
                    id = LOCAL_USER_ID,
                    displayName = "You",
                    email = "",
                    phoneNumber = "",
                    isEmailVerified = false,
                    isPhoneVerified = false,
                    authConnected = false,
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun seedSampleGujaratTrip(dao: TripMateDao) {
        val profile = dao.getUserProfileOnce()
        val selfName = profile?.displayName?.ifBlank { "You" } ?: "You"
        val now = System.currentTimeMillis()

        val group = ExpenseGroupEntity(
            id = SAMPLE_GROUP_ID,
            name = "Gujarat Trip 2026",
            description = "Ahmedabad • Rann of Kutch • Gir • Dwarka road trip (Sample preview data)",
            type = GroupType.TRIP.name,
            coverKey = "gujarat",
            isSampleData = true,
            createdByUserId = LOCAL_USER_ID,
            maxMembers = 6,
            tripDateLabel = "14–19 Nov 2026",
            createdAt = daysAgoMillis(10),
            updatedAt = now,
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        dao.upsertGroup(group)

        val mSelf = MemberEntity(
            id = "sample_m_self",
            groupId = SAMPLE_GROUP_ID,
            userId = LOCAL_USER_ID,
            displayName = selfName,
            email = "",
            phoneNumber = "",
            role = MemberRole.OWNER.name,
            isCurrentUser = true,
            isSampleData = true,
            avatarColorHex = AvatarPalette[0],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val mAarav = MemberEntity(
            id = "sample_m_aarav",
            groupId = SAMPLE_GROUP_ID,
            userId = null,
            displayName = "Aarav Mehta",
            email = "aarav.sample@example.com",
            phoneNumber = "",
            role = MemberRole.MEMBER.name,
            isCurrentUser = false,
            isSampleData = true,
            avatarColorHex = AvatarPalette[1],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val mPriya = MemberEntity(
            id = "sample_m_priya",
            groupId = SAMPLE_GROUP_ID,
            userId = null,
            displayName = "Priya Nair",
            email = "priya.sample@example.com",
            phoneNumber = "",
            role = MemberRole.MEMBER.name,
            isCurrentUser = false,
            isSampleData = true,
            avatarColorHex = AvatarPalette[2],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val mRohan = MemberEntity(
            id = "sample_m_rohan",
            groupId = SAMPLE_GROUP_ID,
            userId = null,
            displayName = "Rohan Desai",
            email = "rohan.sample@example.com",
            phoneNumber = "",
            role = MemberRole.MEMBER.name,
            isCurrentUser = false,
            isSampleData = true,
            avatarColorHex = AvatarPalette[3],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val mKavya = MemberEntity(
            id = "sample_m_kavya",
            groupId = SAMPLE_GROUP_ID,
            userId = null,
            displayName = "Kavya Shah",
            email = "kavya.sample@example.com",
            phoneNumber = "",
            role = MemberRole.MEMBER.name,
            isCurrentUser = false,
            isSampleData = true,
            avatarColorHex = AvatarPalette[4],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val mVikram = MemberEntity(
            id = "sample_m_vikram",
            groupId = SAMPLE_GROUP_ID,
            userId = null,
            displayName = "Vikram Joshi",
            email = "vikram.sample@example.com",
            phoneNumber = "",
            role = MemberRole.MEMBER.name,
            isCurrentUser = false,
            isSampleData = true,
            avatarColorHex = AvatarPalette[5],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )

        val allMembers = listOf(mSelf, mAarav, mPriya, mRohan, mKavya, mVikram)
        val allIds = allMembers.map { it.id }
        dao.upsertMembers(allMembers)

        // 1. Tent City stay at Rann of Kutch - Paid by You (₹18,000) equal split
        val exp1Id = "sample_exp_stay"
        val exp1 = ExpenseEntity(
            id = exp1Id,
            groupId = SAMPLE_GROUP_ID,
            description = "Rann Utsav Eco Resort (2 nights)",
            amountPaise = 1800000L,
            payerMemberId = mSelf.id,
            category = ExpenseCategory.STAY.name,
            splitMode = SplitMode.EQUAL.name,
            dateMillis = daysAgoMillis(5),
            notes = "Two family cottages near Dhordo white desert",
            isSampleData = true,
            createdAt = daysAgoMillis(5),
            updatedAt = daysAgoMillis(5),
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val exp1Splits = BalanceCalculator.computeEqualSplits(exp1Id, exp1.amountPaise, allIds).map {
            ExpenseSplitEntity(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
        }
        dao.saveExpenseWithSplits(exp1, exp1Splits)

        // 2. Innova Crysta rental - Paid by Aarav (₹11,400) equal split
        val exp2Id = "sample_exp_suv"
        val exp2 = ExpenseEntity(
            id = exp2Id,
            groupId = SAMPLE_GROUP_ID,
            description = "Tempo Traveller & Innova Booking",
            amountPaise = 1140000L,
            payerMemberId = mAarav.id,
            category = ExpenseCategory.TRANSPORT.name,
            splitMode = SplitMode.EQUAL.name,
            dateMillis = daysAgoMillis(4),
            notes = "Ahmedabad to Bhuj & local sightseeing",
            isSampleData = true,
            createdAt = daysAgoMillis(4),
            updatedAt = daysAgoMillis(4),
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val exp2Splits = BalanceCalculator.computeEqualSplits(exp2Id, exp2.amountPaise, allIds).map {
            ExpenseSplitEntity(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
        }
        dao.saveExpenseWithSplits(exp2, exp2Splits)

        // 3. Gujarati Thali & street food - Paid by Priya (₹4,200) equal split
        val exp3Id = "sample_exp_food"
        val exp3 = ExpenseEntity(
            id = exp3Id,
            groupId = SAMPLE_GROUP_ID,
            description = "Manek Chowk & Agashiye Dinner",
            amountPaise = 420000L,
            payerMemberId = mPriya.id,
            category = ExpenseCategory.FOOD.name,
            splitMode = SplitMode.EQUAL.name,
            dateMillis = daysAgoMillis(3),
            notes = "Traditional thali, dhokla & late-night snacks",
            isSampleData = true,
            createdAt = daysAgoMillis(3),
            updatedAt = daysAgoMillis(3),
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val exp3Splits = BalanceCalculator.computeEqualSplits(exp3Id, exp3.amountPaise, allIds).map {
            ExpenseSplitEntity(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
        }
        dao.saveExpenseWithSplits(exp3, exp3Splits)

        // 4. Gir Safari permits - Paid by You (₹6,000) selected 4 members
        val exp4Id = "sample_exp_safari"
        val safariParticipants = listOf(mSelf.id, mRohan.id, mKavya.id, mVikram.id)
        val exp4 = ExpenseEntity(
            id = exp4Id,
            groupId = SAMPLE_GROUP_ID,
            description = "Sasan Gir Morning Safari Permits",
            amountPaise = 600000L,
            payerMemberId = mSelf.id,
            category = ExpenseCategory.ACTIVITIES.name,
            splitMode = SplitMode.SELECTED.name,
            dateMillis = daysAgoMillis(2),
            notes = "Open gypsy permit & forest guide fee (4 members)",
            isSampleData = true,
            createdAt = daysAgoMillis(2),
            updatedAt = daysAgoMillis(2),
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val exp4Splits = BalanceCalculator.computeEqualSplits(exp4Id, exp4.amountPaise, safariParticipants).map {
            ExpenseSplitEntity(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
        }
        dao.saveExpenseWithSplits(exp4, exp4Splits)

        // 5. Highway diesel & FASTag - Paid by Rohan (₹3,600) equal split
        val exp5Id = "sample_exp_fuel"
        val exp5 = ExpenseEntity(
            id = exp5Id,
            groupId = SAMPLE_GROUP_ID,
            description = "Highway Diesel & FASTag Tolls",
            amountPaise = 360000L,
            payerMemberId = mRohan.id,
            category = ExpenseCategory.FUEL.name,
            splitMode = SplitMode.EQUAL.name,
            dateMillis = daysAgoMillis(1),
            notes = "Bhuj to Dwarka highway fill-up",
            isSampleData = true,
            createdAt = daysAgoMillis(1),
            updatedAt = daysAgoMillis(1),
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val exp5Splits = BalanceCalculator.computeEqualSplits(exp5Id, exp5.amountPaise, allIds).map {
            ExpenseSplitEntity(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
        }
        dao.saveExpenseWithSplits(exp5, exp5Splits)

        // 6. Bandhani shopping - Paid by Kavya (₹3,000) custom exact split (Kavya 1800, Priya 1200)
        val exp6Id = "sample_exp_shop"
        val exp6 = ExpenseEntity(
            id = exp6Id,
            groupId = SAMPLE_GROUP_ID,
            description = "Bhujodi Handloom & Bandhani",
            amountPaise = 300000L,
            payerMemberId = mKavya.id,
            category = ExpenseCategory.SHOPPING.name,
            splitMode = SplitMode.EXACT.name,
            dateMillis = daysAgoMillis(1),
            notes = "Custom split between Kavya & Priya",
            isSampleData = true,
            createdAt = daysAgoMillis(1),
            updatedAt = daysAgoMillis(1),
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val exp6Splits = BalanceCalculator.computeExactSplits(
            exp6Id,
            300000L,
            mapOf(mKavya.id to 180000L, mPriya.id to 120000L),
        ).orEmpty().map {
            ExpenseSplitEntity(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
        }
        dao.saveExpenseWithSplits(exp6, exp6Splits)

        // 7. Sample repayment: Vikram paid You ₹1,500 via UPI
        dao.upsertSettlement(
            SettlementEntity(
                id = "sample_set_vikram",
                groupId = SAMPLE_GROUP_ID,
                fromMemberId = mVikram.id,
                toMemberId = mSelf.id,
                amountPaise = 150000L,
                paymentMethod = PaymentMethod.UPI.name,
                dateMillis = daysAgoMillis(0),
                note = "Partial repayment for Gir Safari",
                isSampleData = true,
                createdAt = daysAgoMillis(0),
                syncStatus = SyncStatus.LOCAL_ONLY.name,
            )
        )
    }
}
