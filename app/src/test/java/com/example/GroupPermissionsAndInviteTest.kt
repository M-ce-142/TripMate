package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AdminPermissionException
import com.example.data.BalanceCalculator
import com.example.data.ExpenseCategory
import com.example.data.ExpenseGroup
import com.example.data.ExpenseItem
import com.example.data.ExpenseSplit
import com.example.data.GroupType
import com.example.data.InviteChannel
import com.example.data.InvitePreviewResult
import com.example.data.JoinGroupResult
import com.example.data.Member
import com.example.data.MemberRole
import com.example.data.SplitMode
import com.example.data.SyncStatus
import com.example.data.TripMateRepository
import com.example.data.local.TripMateDao
import com.example.data.local.TripMateDatabase
import com.example.data.sync.SupabaseClient
import com.example.data.sync.SupabaseConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroupPermissionsAndInviteTest {

    private lateinit var database: TripMateDatabase
    private lateinit var dao: TripMateDao
    private lateinit var repository: TripMateRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TripMateDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.tripMateDao()
        repository = TripMateRepository(dao)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun createTestGroupWithAdmin(
        name: String = "Goa Weekend",
        maxMembers: Int = 4,
        extraMembers: List<String> = emptyList(),
    ): Pair<String, Member> {
        repository.updateDisplayName("Aarav")
        val groupId = repository.createGroup(
            name = name,
            description = "Coastal road trip",
            type = GroupType.TRIP,
            memberNames = extraMembers,
            maxMembers = maxMembers,
            tripDateLabel = "10–13 Dec 2026",
        )
        val admin = repository.members.first().first { it.groupId == groupId && it.role == MemberRole.OWNER }
        return groupId to admin
    }

    @Test
    fun adminCreatesGroup_andGetsOwnerRoleAndMemberLimit() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(name = "Ladakh Loop", maxMembers = 5)

        val group = repository.groups.first().first { it.id == groupId }
        assertEquals("Ladakh Loop", group.name)
        assertEquals(5, group.maxMembers)
        assertEquals("10–13 Dec 2026", group.tripDateLabel)
        assertEquals(MemberRole.OWNER, admin.role)
        assertTrue(admin.isCurrentUser)
    }

    @Test
    fun adminUpdatesMemberLimit_andCannotGoBelowCurrentCount() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(
            maxMembers = 4,
            extraMembers = listOf("Priya", "Rohan"),
        )

        val increaseResult = repository.updateMemberLimit(groupId, admin.id, 6)
        assertTrue(increaseResult.isSuccess)
        assertEquals(6, repository.groups.first().first { it.id == groupId }.maxMembers)
        assertEquals(3, repository.members.first().count { it.groupId == groupId })

        val aboveSixResult = repository.updateMemberLimit(groupId, admin.id, 7)
        assertTrue("Expected limit > 6 to be rejected", aboveSixResult.isFailure)
        assertEquals(6, repository.groups.first().first { it.id == groupId }.maxMembers)

        val tooSmallResult = repository.updateMemberLimit(groupId, admin.id, 2)
        assertTrue(tooSmallResult.isFailure)
        assertEquals(6, repository.groups.first().first { it.id == groupId }.maxMembers)
    }

    @Test
    fun createGroup_strictlyEnforcesSixMemberLimit() = runBlocking {
        val (groupId, _) = createTestGroupWithAdmin(
            name = "Big Crew Attempt",
            maxMembers = 12,
            extraMembers = listOf("F1", "F2", "F3", "F4", "F5", "F6", "F7"),
        )
        val group = repository.groups.first().first { it.id == groupId }
        val members = repository.members.first().filter { it.groupId == groupId }
        assertEquals(6, group.maxMembers)
        assertEquals(6, members.size)
    }

    @Test
    fun adminGeneratesInviteLink_previewResolvesDeepLinkAndWebLink() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(
            name = "Udaipur Escape",
            maxMembers = 4,
            extraMembers = listOf("Meera"),
        )

        val genResult = repository.generateGroupInvitation(
            groupId = groupId,
            actorMemberId = admin.id,
            channel = InviteChannel.LINK,
            contactValue = "",
            expiryHours = 24L,
            regenerate = true,
        )
        assertTrue(genResult.isSuccess)
        val invite = genResult.getOrThrow()
        assertTrue(invite.isActive)
        assertTrue(invite.deepLinkUrl.startsWith("tripmate://join/TM-"))
        assertEquals(null, invite.webLinkUrl)

        val byCode = repository.previewInvitation(invite.inviteCode)
        val byDeepLink = repository.previewInvitation(invite.deepLinkUrl)
        val byWebLink = repository.previewInvitation("https://tripmate.app/join/${invite.inviteCode}?ref=whatsapp")

        listOf(byCode, byDeepLink, byWebLink).forEach { preview ->
            assertTrue("Expected Valid preview, got $preview", preview is InvitePreviewResult.Valid)
            val valid = preview as InvitePreviewResult.Valid
            assertEquals("Udaipur Escape", valid.group.name)
            assertEquals(2, valid.currentMemberCount)
            assertEquals(2, valid.availableSlots)
        }
    }

    @Test
    fun memberJoinsViaInvite_updatesCountsAndPreventsDuplicates() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(maxMembers = 3)
        val invite = repository.generateGroupInvitation(
            groupId = groupId,
            actorMemberId = admin.id,
            channel = InviteChannel.LINK,
            contactValue = "",
        ).getOrThrow()

        val joinResult = repository.joinGroupByInvitation(
            rawCode = invite.deepLinkUrl,
            memberName = "Kavya Patel",
            email = "kavya@example.com",
            phoneNumber = "+91 98765 43210",
        )
        assertTrue(joinResult is JoinGroupResult.Joined)

        val previewAfter = repository.previewInvitation(invite.inviteCode) as InvitePreviewResult.Valid
        assertEquals(2, previewAfter.currentMemberCount)
        assertEquals(1, previewAfter.availableSlots)

        // Duplicate by name (case-insensitive)
        val dupName = repository.joinGroupByInvitation(
            rawCode = invite.inviteCode,
            memberName = "kavya patel",
            email = "other@example.com",
        )
        assertTrue(dupName is JoinGroupResult.DuplicateMember)

        // Duplicate by email
        val dupEmail = repository.joinGroupByInvitation(
            rawCode = invite.inviteCode,
            memberName = "K. Patel",
            email = "KAVYA@EXAMPLE.COM",
        )
        assertTrue(dupEmail is JoinGroupResult.DuplicateMember)

        // Duplicate by phone
        val dupPhone = repository.joinGroupByInvitation(
            rawCode = invite.inviteCode,
            memberName = "Kavya P",
            phoneNumber = "+919876543210",
        )
        assertTrue(dupPhone is JoinGroupResult.DuplicateMember)

        // Fill remaining slot
        val thirdJoin = repository.joinGroupByInvitation(invite.inviteCode, "Dev")
        assertTrue(thirdJoin is JoinGroupResult.Joined)

        // Group is now full (3/3)
        val fullPreview = repository.previewInvitation(invite.inviteCode)
        assertTrue(fullPreview is InvitePreviewResult.GroupFull)
        val rejectedJoin = repository.joinGroupByInvitation(invite.inviteCode, "Extra Person")
        assertTrue(rejectedJoin is JoinGroupResult.Rejected)
    }

    @Test
    fun expiredDeactivatedAndUnknownInvites_areRejected() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(maxMembers = 5)
        val invite = repository.generateGroupInvitation(
            groupId = groupId,
            actorMemberId = admin.id,
            channel = InviteChannel.LINK,
            contactValue = "",
            expiryHours = 1L,
        ).getOrThrow()

        // Unknown code
        assertTrue(repository.previewInvitation("TM-NOPE00") is InvitePreviewResult.NotFound)
        assertTrue(repository.joinGroupByInvitation("TM-NOPE00", "Stranger") is JoinGroupResult.Rejected)

        // Expired invite (2 hours in the future)
        val futureTime = invite.expiresAtMillis + 60_000L
        assertTrue(repository.previewInvitation(invite.inviteCode, futureTime) is InvitePreviewResult.Expired)
        assertTrue(repository.joinGroupByInvitation(invite.inviteCode, "Late Guest", nowMillis = futureTime) is JoinGroupResult.Rejected)

        // Regenerate deactivates old link
        val newInvite = repository.generateGroupInvitation(
            groupId = groupId,
            actorMemberId = admin.id,
            channel = InviteChannel.LINK,
            contactValue = "",
            regenerate = true,
        ).getOrThrow()
        assertFalse(invite.inviteCode == newInvite.inviteCode)
        assertTrue(repository.previewInvitation(invite.inviteCode) is InvitePreviewResult.Deactivated)
        assertTrue(repository.joinGroupByInvitation(invite.inviteCode, "Old Link User") is JoinGroupResult.Rejected)
        assertTrue(repository.previewInvitation(newInvite.inviteCode) is InvitePreviewResult.Valid)

        // Admin explicitly deactivates new link
        assertTrue(repository.deactivateInvitation(groupId, admin.id, newInvite.id).isSuccess)
        assertTrue(repository.previewInvitation(newInvite.inviteCode) is InvitePreviewResult.Deactivated)
    }

    @Test
    fun nonAdminCannotPerformAdminActions() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(
            maxMembers = 5,
            extraMembers = listOf("Neha", "Vikram"),
        )
        val invite = repository.generateGroupInvitation(
            groupId = groupId,
            actorMemberId = admin.id,
            channel = InviteChannel.LINK,
            contactValue = "",
        ).getOrThrow()
        val nonAdmin = repository.members.first().first { it.groupId == groupId && it.role == MemberRole.MEMBER }
        val otherMember = repository.members.first().first { it.groupId == groupId && it.id != admin.id && it.id != nonAdmin.id }

        val limitAttempt = repository.updateMemberLimit(groupId, nonAdmin.id, 20)
        assertTrue(limitAttempt.exceptionOrNull() is AdminPermissionException)

        val settingsAttempt = repository.updateGroupSettings(
            groupId = groupId,
            actorMemberId = nonAdmin.id,
            name = "Hijacked Name",
            description = "",
            type = GroupType.HOME,
            maxMembers = 15,
            tripDateLabel = "",
        )
        assertTrue(settingsAttempt.exceptionOrNull() is AdminPermissionException)

        val genAttempt = repository.generateGroupInvitation(groupId, nonAdmin.id, InviteChannel.LINK, "")
        assertTrue(genAttempt.exceptionOrNull() is AdminPermissionException)

        val deactivateAttempt = repository.deactivateInvitation(groupId, nonAdmin.id, invite.id)
        assertTrue(deactivateAttempt.exceptionOrNull() is AdminPermissionException)

        val removeAttempt = repository.removeMember(groupId, nonAdmin.id, otherMember.id)
        assertTrue(removeAttempt.exceptionOrNull() is AdminPermissionException)

        val addAttempt = repository.addMember(groupId, nonAdmin.id, "Sneaky", "", "", false, 2)
        assertTrue(addAttempt.exceptionOrNull() is AdminPermissionException)

        // Confirm state remained untouched
        val groupAfter = repository.groups.first().first { it.id == groupId }
        assertEquals(5, groupAfter.maxMembers)
        assertEquals("Goa Weekend", groupAfter.name)
        assertEquals(3, repository.members.first().count { it.groupId == groupId })
    }

    @Test
    fun adminCanRemoveMember_butCannotRemoveSelf() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(
            maxMembers = 5,
            extraMembers = listOf("Siddharth"),
        )
        val member = repository.members.first().first { it.groupId == groupId && it.role == MemberRole.MEMBER }

        assertTrue(repository.removeMember(groupId, admin.id, admin.id).isFailure)
        assertTrue(repository.removeMember(groupId, admin.id, member.id).isSuccess)
        assertEquals(1, repository.members.first().count { it.groupId == groupId })
    }

    @Test
    fun joinedMemberAddsExpense_balancesRemainAccurateAndZeroSum() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(maxMembers = 5)
        val invite = repository.generateGroupInvitation(
            groupId = groupId,
            actorMemberId = admin.id,
            channel = InviteChannel.LINK,
            contactValue = "",
        ).getOrThrow()

        val joined = repository.joinGroupByInvitation(invite.inviteCode, "Riya") as JoinGroupResult.Joined
        val joined2 = repository.joinGroupByInvitation(invite.inviteCode, "Kabir") as JoinGroupResult.Joined

        val allMembers = repository.members.first().filter { it.groupId == groupId }
        val group = repository.groups.first().first { it.id == groupId }
        assertEquals(3, allMembers.size)

        // Riya (non-admin) adds an equal expense of ₹900.00 (90,000 paise) paid by Riya
        val totalPaise = 90_000L
        val splits = BalanceCalculator.computeEqualSplits("exp-1", totalPaise, allMembers.map { it.id })
        repository.saveExpense(
            existingExpenseId = null,
            groupId = groupId,
            description = "Ferry Tickets",
            amountPaise = totalPaise,
            payerMemberId = joined.memberId,
            createdByMemberId = joined.memberId,
            category = ExpenseCategory.TRANSPORT,
            splitMode = SplitMode.EQUAL,
            dateMillis = System.currentTimeMillis(),
            notes = "Round-trip ferry",
            isSampleData = false,
            splits = splits,
        )

        val storedExpenses = dao.observeAllExpenses().first()
        val storedSplits = dao.observeAllSplits().first()
        assertEquals(1, storedExpenses.size)
        assertEquals(joined.memberId, storedExpenses.first().createdByMemberId)

        val domainExpenses = storedExpenses.map { e ->
            ExpenseItem(
                id = e.id,
                groupId = e.groupId,
                description = e.description,
                amountPaise = e.amountPaise,
                payerMemberId = e.payerMemberId,
                createdByMemberId = e.createdByMemberId,
                category = ExpenseCategory.valueOf(e.category),
                splitMode = SplitMode.valueOf(e.splitMode),
                dateMillis = e.dateMillis,
                notes = e.notes,
                splits = storedSplits.filter { it.expenseId == e.id }.map { s ->
                    ExpenseSplit(s.id, s.expenseId, s.memberId, s.sharePaise, s.percentageBasisPoints)
                },
            )
        }

        val summary = BalanceCalculator.computeGroupSummary(
            group = ExpenseGroup(
                id = group.id,
                name = group.name,
                createdByUserId = group.createdByUserId,
                maxMembers = group.maxMembers,
            ),
            members = allMembers,
            expenses = domainExpenses,
            settlements = emptyList(),
        )

        assertEquals(90_000L, summary.totalSpendPaise)
        assertEquals(0L, summary.memberLedgers.sumOf { it.netBalancePaise })
        assertEquals(60_000L, summary.memberLedgers.first { it.memberId == joined.memberId }.netBalancePaise)
        assertEquals(-30_000L, summary.memberLedgers.first { it.memberId == admin.id }.netBalancePaise)
        assertEquals(-30_000L, summary.memberLedgers.first { it.memberId == joined2.memberId }.netBalancePaise)
        assertEquals(2, summary.simplifiedDebts.size)
        assertTrue(summary.simplifiedDebts.all { it.toMemberId == joined.memberId && it.amountPaise == 30_000L })
    }

    @Test
    fun createGroupWithInvite_autoGeneratesActiveInviteWithAdminName() = runBlocking {
        repository.updateDisplayName("Maan Patel")
        val (groupId, invite) = repository.createGroupWithInvite(
            name = "Manali Snow Trip",
            description = "Winter cabin stay",
            type = GroupType.TRIP,
            memberNames = emptyList(),
            maxMembers = 5,
            tripDateLabel = "15–20 Jan 2027",
        )

        assertTrue(invite.isActive)
        assertTrue(invite.deepLinkUrl.startsWith("tripmate://join/TM-"))
        assertEquals(null, invite.webLinkUrl)

        val preview = repository.previewInvitation(invite.deepLinkUrl)
        assertTrue(preview is InvitePreviewResult.Valid)
        val valid = preview as InvitePreviewResult.Valid
        assertEquals(groupId, valid.group.id)
        assertEquals("Manali Snow Trip", valid.group.name)
        assertEquals("Maan Patel", valid.adminName)
        assertEquals(1, valid.currentMemberCount)
        assertEquals(4, valid.availableSlots)
    }

    @Test
    fun extractInviteCode_handlesTrailingSlashesQueryParamsAndRawCodes() {
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("TM-AB12CD"))
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("  tm-ab12cd  "))
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("tripmate://join/TM-AB12CD"))
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("tripmate://join/TM-AB12CD/"))
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("tripmate://join?code=tm-ab12cd"))
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("https://tripmate.app/join/TM-AB12CD/?utm=wa"))
        assertEquals("TM-AB12CD", TripMateRepository.extractInviteCode("https://tripmate.app/join?ref=wa&code=TM-AB12CD#top"))
        assertEquals("", TripMateRepository.extractInviteCode("tripmate://join/"))
        assertEquals("", TripMateRepository.extractInviteCode(""))
    }

    @Test
    fun nonAdminCannotDeleteGroup_adminCanDeleteGroup() = runBlocking {
        val (groupId, admin) = createTestGroupWithAdmin(
            name = "Protected Trip",
            maxMembers = 4,
            extraMembers = listOf("Rohan"),
        )
        val regularMember = repository.members.first().first { it.groupId == groupId && it.role == MemberRole.MEMBER }

        val memberDelete = repository.deleteGroup(groupId, regularMember.id)
        assertTrue(memberDelete.exceptionOrNull() is AdminPermissionException)
        assertTrue(repository.groups.first().any { it.id == groupId })

        val adminDelete = repository.deleteGroup(groupId, admin.id)
        assertTrue(adminDelete.isSuccess)
        assertFalse(repository.groups.first().any { it.id == groupId })
    }

    @Test
    fun fullInvitationFlow_shareMessageAndEndToEndValidation() = runBlocking {
        repository.updateDisplayName("Ananya")
        val (groupId, invite) = repository.createGroupWithInvite(
            name = "Kerala Backwaters",
            description = "Houseboat weekend",
            type = GroupType.TRIP,
            memberNames = emptyList(),
            maxMembers = 2,
            tripDateLabel = "2–5 Feb 2027",
        )
        val group = repository.groups.first().first { it.id == groupId }
        val members = repository.members.first().filter { it.groupId == groupId }
        val admin = members.first { it.role == MemberRole.OWNER }

        val summary = BalanceCalculator.computeGroupSummary(group, members, emptyList(), emptyList())
        val shareText = com.example.ui.sheets.InviteLinkActions.buildShareMessage(summary, invite)
        assertTrue(shareText.contains("Kerala Backwaters"))
        assertTrue(shareText.contains(invite.deepLinkUrl))
        assertTrue(shareText.contains(invite.inviteCode))
        assertTrue(shareText.contains("1/2 members"))
        assertFalse("Share message must not emit unverified redirecting tripmate.app URL", shareText.contains("tripmate.app"))

        // Second member joins successfully via legacy HTTPS link with query string (if opened in app)
        val joinOk = repository.joinGroupByInvitation("https://tripmate.app/join/${invite.inviteCode}?ref=whatsapp", "Ishaan")
        assertTrue(joinOk is JoinGroupResult.Joined)

        // Duplicate rejected even before group is full (raise or check message)
        val dupCheck = repository.joinGroupByInvitation(invite.inviteCode, "Ishaan")
        assertTrue(dupCheck is JoinGroupResult.Rejected || dupCheck is JoinGroupResult.DuplicateMember)

        // Member count updated and group is now full
        assertEquals(2, repository.members.first().count { it.groupId == groupId })
        assertTrue(repository.previewInvitation(invite.inviteCode) is InvitePreviewResult.GroupFull)

        // Third member rejected because group is full
        val fullReject = repository.joinGroupByInvitation(invite.deepLinkUrl, "Tara")
        assertTrue(fullReject is JoinGroupResult.Rejected)

        // Regular member cannot change limit or regenerate/deactivate invite
        val joinedMemberId = (joinOk as JoinGroupResult.Joined).memberId
        assertTrue(repository.updateMemberLimit(groupId, joinedMemberId, 10).exceptionOrNull() is AdminPermissionException)
        assertTrue(repository.generateGroupInvitation(groupId, joinedMemberId, InviteChannel.LINK, "").exceptionOrNull() is AdminPermissionException)
        assertTrue(repository.deactivateInvitation(groupId, joinedMemberId, invite.id).exceptionOrNull() is AdminPermissionException)

        // Admin raises limit, regenerates link, old link deactivated, new link works
        assertTrue(repository.updateMemberLimit(groupId, admin.id, 3).isSuccess)
        val regenerated = repository.generateGroupInvitation(groupId, admin.id, InviteChannel.LINK, "", regenerate = true).getOrThrow()
        assertTrue(repository.previewInvitation(invite.inviteCode) is InvitePreviewResult.Deactivated)
        assertTrue(repository.previewInvitation(regenerated.inviteCode) is InvitePreviewResult.Valid)
        assertTrue(repository.joinGroupByInvitation(regenerated.inviteCode, "Tara") is JoinGroupResult.Joined)
        assertEquals(3, repository.members.first().count { it.groupId == groupId })
    }

    @Test
    fun joinTN_andEmptyInviteLinks_returnNotFoundCleanlyWithoutErrors() = runBlocking {
        assertEquals("TN", TripMateRepository.extractInviteCode("https://tripmate.app/join/TN"))
        assertEquals("TN", TripMateRepository.extractInviteCode("tripmate://join/TN"))

        val httpsTN = repository.previewInvitation("https://tripmate.app/join/TN")
        assertTrue(httpsTN is InvitePreviewResult.NotFound)
        assertEquals("TN", (httpsTN as InvitePreviewResult.NotFound).inviteCode)

        val deepTN = repository.previewInvitation("tripmate://join/TN")
        assertTrue(deepTN is InvitePreviewResult.NotFound)
        assertEquals("TN", (deepTN as InvitePreviewResult.NotFound).inviteCode)

        val emptyLink = repository.previewInvitation("tripmate://join/")
        assertTrue(emptyLink is InvitePreviewResult.NotFound)
        assertEquals("", (emptyLink as InvitePreviewResult.NotFound).inviteCode)

        val rejectTN = repository.joinGroupByInvitation("https://tripmate.app/join/TN", "Alex")
        assertTrue(rejectTN is JoinGroupResult.Rejected)
    }

    private fun buildMockSupabaseRepository(
        anonKey: String = "sb_publishable_mock_key_12345",
        handler: (rpcName: String, body: JSONObject, headers: okhttp3.Headers) -> Pair<Int, String>,
    ): TripMateRepository {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val rpcName = req.url.encodedPath.substringAfterLast("/rest/v1/rpc/")
            val buf = Buffer()
            req.body?.writeTo(buf)
            val json = runCatching { JSONObject(buf.readUtf8()) }.getOrDefault(JSONObject())
            val (code, respBody) = handler(rpcName, json, req.headers)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(respBody.toResponseBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }
        val http = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val client = SupabaseClient(
            config = SupabaseConfig(url = "https://mock-project.supabase.co", anonKey = anonKey),
            httpClient = http,
        )
        return TripMateRepository(dao, client)
    }

    @Test
    fun supabase_createGroupWithInvite_persistsSyncedGroupAndAuthHeaders() = runBlocking {
        val seenHeaders = mutableListOf<Pair<String?, String?>>()
        var capturedMaxMembers = 0
        val remoteRepo = buildMockSupabaseRepository { rpc, body, headers ->
            seenHeaders.add(headers["apikey"] to headers["Authorization"])
            assertEquals("create_group_with_invite", rpc)
            capturedMaxMembers = body.getInt("p_max_members")
            val now = System.currentTimeMillis()
            val resp = JSONObject().apply {
                put("group_id", body.getString("p_group_id"))
                put("admin_member_id", body.getString("p_admin_member_id"))
                put("max_members", body.getInt("p_max_members"))
                put(
                    "invitation",
                    JSONObject().apply {
                        put("id", "inv-remote-1")
                        put("group_id", body.getString("p_group_id"))
                        put("invite_code", "TM-SYNC01")
                        put("is_active", true)
                        put("expires_at_millis", now + 86_400_000L)
                        put("created_at_millis", now)
                    },
                )
            }
            200 to resp.toString()
        }

        val (groupId, invite) = remoteRepo.createGroupWithInvite(
            name = "Cloud Goa Trip",
            description = "Synced trip",
            type = GroupType.TRIP,
            memberNames = emptyList(),
            maxMembers = 10, // must be clamped to 6
            tripDateLabel = "1–4 Mar 2027",
        )
        assertEquals(6, capturedMaxMembers)
        assertEquals("TM-SYNC01", invite.inviteCode)
        assertEquals("sb_publishable_mock_key_12345", seenHeaders.first().first)
        assertEquals(null, seenHeaders.first().second)

        val stored = dao.getGroupById(groupId)!!
        assertTrue(stored.isSyncedToCloud)
        assertTrue(stored.isRemoteAdmin)
        assertTrue(stored.remoteAccessToken.isNotBlank())
        assertEquals(6, stored.maxMembers)
    }

    @Test
    fun supabase_previewInvitation_parsesValidExpiredDeactivatedFullAndNotFound() = runBlocking {
        val now = System.currentTimeMillis()
        val remoteRepo = buildMockSupabaseRepository { rpc, body, _ ->
            assertEquals("get_invite_preview", rpc)
            when (body.getString("p_invite_code")) {
                "TM-VALID1" -> 200 to JSONObject().apply {
                    put("status", "VALID")
                    put("invitation_id", "inv-1")
                    put("invite_code", "TM-VALID1")
                    put("expires_at_millis", now + 3_600_000L)
                    put("group_id", "grp-remote-1")
                    put("group_name", "Rann Utsav")
                    put("group_description", "Desert tents")
                    put("group_type", "TRIP")
                    put("cover_key", "default")
                    put("trip_date_label", "Dec 2026")
                    put("admin_name", "Maan")
                    put("member_count", 2)
                    put("max_members", 6)
                    put("available_slots", 4)
                }.toString()
                "TM-EXPRD1" -> 200 to JSONObject().apply {
                    put("status", "EXPIRED")
                    put("invite_code", "TM-EXPRD1")
                    put("group_name", "Rann Utsav")
                    put("expires_at_millis", now - 3_600_000L)
                }.toString()
                "TM-DEACT1" -> 200 to JSONObject().apply {
                    put("status", "DEACTIVATED")
                    put("invite_code", "TM-DEACT1")
                    put("group_name", "Rann Utsav")
                }.toString()
                "TM-FULL01" -> 200 to JSONObject().apply {
                    put("status", "GROUP_FULL")
                    put("invite_code", "TM-FULL01")
                    put("group_name", "Rann Utsav")
                    put("member_count", 6)
                    put("max_members", 6)
                }.toString()
                else -> 200 to JSONObject().apply {
                    put("status", "NOT_FOUND")
                    put("invite_code", body.getString("p_invite_code"))
                }.toString()
            }
        }

        val valid = remoteRepo.previewInvitation("https://invites.example.com/join/TM-VALID1")
        assertTrue(valid is InvitePreviewResult.Valid)
        assertEquals("Maan", (valid as InvitePreviewResult.Valid).adminName)
        assertTrue(valid.group.isSyncedToCloud)
        assertEquals(4, valid.availableSlots)

        assertTrue(remoteRepo.previewInvitation("TM-EXPRD1") is InvitePreviewResult.Expired)
        assertTrue(remoteRepo.previewInvitation("TM-DEACT1") is InvitePreviewResult.Deactivated)
        assertTrue(remoteRepo.previewInvitation("TM-FULL01") is InvitePreviewResult.GroupFull)
        assertTrue(remoteRepo.previewInvitation("TM-NOPE99") is InvitePreviewResult.NotFound)
    }

    @Test
    fun supabase_joinGroupByInvitation_syncsSnapshot_andNeverFakesSuccessOnFailure() = runBlocking {
        val now = System.currentTimeMillis()
        var failNetwork = false
        val remoteRepo = buildMockSupabaseRepository { rpc, body, _ ->
            if (failNetwork) {
                return@buildMockSupabaseRepository 500 to JSONObject().put("message", "Database temporarily unavailable").toString()
            }
            when (rpc) {
                "join_group_by_invite" -> {
                    val name = body.getString("p_display_name")
                    if (name.equals("Existing User", ignoreCase = true)) {
                        200 to JSONObject().apply {
                            put("status", "DUPLICATE")
                            put("group_name", "Coorg Escape")
                            put("member_name", name)
                        }.toString()
                    } else {
                        200 to JSONObject().apply {
                            put("status", "JOINED")
                            put("group_id", "grp-coorg")
                            put("group_name", "Coorg Escape")
                            put("member_id", "mem-new-2")
                            put("member_token", "tok-member-secret-xyz")
                            put("member_count", 2)
                            put("max_members", 6)
                        }.toString()
                    }
                }
                "sync_pull_group" -> 200 to JSONObject().apply {
                    put("is_admin", false)
                    put(
                        "group",
                        JSONObject().apply {
                            put("id", "grp-coorg")
                            put("name", "Coorg Escape")
                            put("description", "Coffee estate stay")
                            put("type", "TRIP")
                            put("cover_key", "default")
                            put("max_members", 6)
                            put("trip_date_label", "Jan 2027")
                            put("created_at_millis", now)
                            put("updated_at_millis", now)
                        },
                    )
                    put(
                        "members",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("id", "mem-admin-1")
                                    put("display_name", "Priya")
                                    put("role", "OWNER")
                                }
                            )
                            put(
                                JSONObject().apply {
                                    put("id", "mem-new-2")
                                    put("display_name", "Sneha")
                                    put("role", "MEMBER")
                                }
                            )
                        },
                    )
                    put("invitations", JSONArray())
                    put("expenses", JSONArray())
                    put("settlements", JSONArray())
                }.toString()
                else -> 404 to "{}"
            }
        }

        // Duplicate returns DuplicateMember
        val dup = remoteRepo.joinGroupByInvitation("TM-COORG1", "Existing User")
        assertTrue(dup is JoinGroupResult.DuplicateMember)

        // Network/server error returns Rejected — NEVER Joined
        failNetwork = true
        val errJoin = remoteRepo.joinGroupByInvitation("TM-COORG1", "Sneha")
        assertTrue("Expected Rejected on HTTP 500, got $errJoin", errJoin is JoinGroupResult.Rejected)

        // Success joins and persists snapshot + member token
        failNetwork = false
        val joined = remoteRepo.joinGroupByInvitation("TM-COORG1", "Sneha")
        assertTrue(joined is JoinGroupResult.Joined)
        val groupInDb = dao.getGroupById("grp-coorg")!!
        assertTrue(groupInDb.isSyncedToCloud)
        assertFalse(groupInDb.isRemoteAdmin)
        assertEquals("tok-member-secret-xyz", groupInDb.remoteAccessToken)
        assertEquals(2, remoteRepo.members.first().count { it.groupId == "grp-coorg" })
    }

    @Test
    fun supabase_adminUnauthorized_doesNotMutateLocalState() = runBlocking {
        val now = System.currentTimeMillis()
        var rejectAdmin = false
        val remoteRepo = buildMockSupabaseRepository { rpc, body, _ ->
            if (rejectAdmin) {
                return@buildMockSupabaseRepository 400 to JSONObject().put("message", "ADMIN_UNAUTHORIZED").toString()
            }
            when (rpc) {
                "create_group_with_invite" -> 200 to JSONObject().apply {
                    put("group_id", body.getString("p_group_id"))
                    put("admin_member_id", body.getString("p_admin_member_id"))
                    put("max_members", 5)
                    put(
                        "invitation",
                        JSONObject().apply {
                            put("id", "inv-adm-1")
                            put("group_id", body.getString("p_group_id"))
                            put("invite_code", "TM-ADM001")
                            put("is_active", true)
                            put("expires_at_millis", now + 86_400_000L)
                            put("created_at_millis", now)
                        },
                    )
                }.toString()
                else -> 200 to "{}"
            }
        }

        val (groupId, invite) = remoteRepo.createGroupWithInvite("Admin Test", "", GroupType.TRIP, emptyList(), maxMembers = 5)
        val admin = remoteRepo.members.first().first { it.groupId == groupId }

        rejectAdmin = true
        assertTrue(remoteRepo.deactivateInvitation(groupId, admin.id, invite.id).isFailure)
        assertTrue(remoteRepo.updateMemberLimit(groupId, admin.id, 6).isFailure)

        // Confirm local state was NOT mutated after server rejection
        assertEquals(5, dao.getGroupById(groupId)!!.maxMembers)
        assertTrue(remoteRepo.invitations.first().first { it.id == invite.id }.isActive)
    }

    @Test
    fun supabase_offlineExpense_markedPendingSync_thenPromotedToSyncedOnRetry() = runBlocking {
        val now = System.currentTimeMillis()
        var serverDown = false
        val remoteRepo = buildMockSupabaseRepository { rpc, body, _ ->
            if (serverDown && rpc == "upsert_group_expense") {
                return@buildMockSupabaseRepository 503 to JSONObject().put("message", "Offline").toString()
            }
            when (rpc) {
                "create_group_with_invite" -> 200 to JSONObject().apply {
                    put("group_id", body.getString("p_group_id"))
                    put("admin_member_id", body.getString("p_admin_member_id"))
                    put("max_members", 4)
                    put(
                        "invitation",
                        JSONObject().apply {
                            put("id", "inv-sync-1")
                            put("group_id", body.getString("p_group_id"))
                            put("invite_code", "TM-EXP001")
                            put("is_active", true)
                            put("expires_at_millis", now + 86_400_000L)
                            put("created_at_millis", now)
                        },
                    )
                }.toString()
                "upsert_group_expense" -> 200 to JSONObject().put("ok", true).toString()
                "sync_pull_group" -> {
                    val gId = body.getString("p_group_id")
                    val mList = runBlocking { dao.getMembersForGroup(gId) }
                    val eList = runBlocking { dao.getExpensesForGroup(gId) }
                    200 to JSONObject().apply {
                        put("is_admin", true)
                        put(
                            "group",
                            JSONObject().apply {
                                put("id", gId)
                                put("name", "Sync Test")
                                put("description", "")
                                put("type", "TRIP")
                                put("cover_key", "default")
                                put("max_members", 4)
                                put("trip_date_label", "")
                                put("created_at_millis", now)
                                put("updated_at_millis", now)
                            },
                        )
                        put(
                            "members",
                            JSONArray().apply {
                                mList.forEach { m ->
                                    put(
                                        JSONObject().apply {
                                            put("id", m.id)
                                            put("display_name", m.displayName)
                                            put("role", m.role)
                                        }
                                    )
                                }
                            },
                        )
                        put("invitations", JSONArray())
                        put(
                            "expenses",
                            JSONArray().apply {
                                eList.forEach { e ->
                                    put(
                                        JSONObject().apply {
                                            put("id", e.id)
                                            put("group_id", e.groupId)
                                            put("description", e.description)
                                            put("amount_paise", e.amountPaise)
                                            put("payer_member_id", e.payerMemberId)
                                            put("created_by_member_id", e.createdByMemberId)
                                            put("category", e.category)
                                            put("split_mode", e.splitMode)
                                            put("date_millis", e.dateMillis)
                                            put("notes", e.notes)
                                            put("splits", JSONArray())
                                        }
                                    )
                                }
                            },
                        )
                        put("settlements", JSONArray())
                    }.toString()
                }
                else -> 200 to "{}"
            }
        }

        val (groupId, _) = remoteRepo.createGroupWithInvite("Sync Test", "", GroupType.TRIP, emptyList(), maxMembers = 4)
        val admin = remoteRepo.members.first().first { it.groupId == groupId }

        serverDown = true
        remoteRepo.saveExpense(
            existingExpenseId = null,
            groupId = groupId,
            description = "Highway Chai",
            amountPaise = 12_000L,
            payerMemberId = admin.id,
            createdByMemberId = admin.id,
            category = ExpenseCategory.FOOD,
            splitMode = SplitMode.EQUAL,
            dateMillis = now,
            notes = "",
            isSampleData = false,
            splits = listOf(ExpenseSplit("sp-1", "tmp", admin.id, 12_000L)),
        )
        assertEquals(SyncStatus.PENDING_SYNC.name, dao.getExpensesForGroup(groupId).first().syncStatus)

        serverDown = false
        val syncResult = remoteRepo.syncAllCloudGroups()
        assertTrue(syncResult.isSuccess)
        assertEquals(1, syncResult.getOrNull())
        assertEquals(SyncStatus.SYNCED.name, dao.getExpensesForGroup(groupId).first().syncStatus)
    }

    @Test
    fun supabase_legacyJwtAnonKey_sendsBothApikeyAndBearer() = runBlocking {
        val fakeJwt = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiYW5vbiJ9.sig"
        var capturedApiKey: String? = null
        var capturedAuth: String? = null
        val remoteRepo = buildMockSupabaseRepository(anonKey = fakeJwt) { _, _, headers ->
            capturedApiKey = headers["apikey"]
            capturedAuth = headers["Authorization"]
            200 to JSONObject().put("status", "NOT_FOUND").put("invite_code", "TM-0CE809").toString()
        }

        val preview = remoteRepo.previewInvitation("TM-0CE809")
        assertTrue(preview is InvitePreviewResult.NotFound)
        assertEquals(fakeJwt, capturedApiKey)
        assertEquals("Bearer $fakeJwt", capturedAuth)
    }

    @Test
    fun supabase_previewInvitation_returnsServiceErrorOnMissingSchema_neverSilentNotFound() = runBlocking {
        val remoteRepo = buildMockSupabaseRepository { _, _, _ ->
            404 to JSONObject().apply {
                put("code", "PGRST202")
                put("message", "Could not find the function public.get_invite_preview(p_invite_code) in the schema cache")
            }.toString()
        }

        val preview = remoteRepo.previewInvitation("TM-0CE809")
        assertTrue("Expected ServiceError on PGRST202, got $preview", preview is InvitePreviewResult.ServiceError)
        val err = preview as InvitePreviewResult.ServiceError
        assertEquals("TM-0CE809", err.inviteCode)
        assertTrue(err.message.contains("supabase/schema.sql"))
    }

    @Test
    fun supabase_createGroup_throwsRealErrorWhenSchemaMissing() = runBlocking {
        val remoteRepo = buildMockSupabaseRepository { _, _, _ ->
            404 to JSONObject().apply {
                put("code", "PGRST202")
                put("message", "Could not find the function public.create_group_with_invite in the schema cache")
            }.toString()
        }

        val res = runCatching {
            remoteRepo.createGroup("Should Fail", "", GroupType.TRIP, emptyList(), maxMembers = 6)
        }
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message.orEmpty().contains("supabase/schema.sql"))
    }
}
