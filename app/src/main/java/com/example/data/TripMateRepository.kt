package com.example.data

import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseGroupEntity
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GroupInvitationEntity
import com.example.data.local.MemberEntity
import com.example.data.local.SampleDataSeeder
import com.example.data.local.SettlementEntity
import com.example.data.local.TripMateDao
import com.example.data.local.UserProfileEntity
import com.example.data.sync.BackendIntegrationStatus
import com.example.data.sync.RemoteGroupSnapshot
import com.example.data.sync.RemoteJoinResult
import com.example.data.sync.SupabaseBackendGateway
import com.example.data.sync.SupabaseClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import java.util.UUID

class TripMateRepository(
    private val dao: TripMateDao,
    private val supabaseClient: SupabaseClient = SupabaseClient(),
) {
    private val backendGateway = SupabaseBackendGateway(supabaseClient)
    val backendStatus: BackendIntegrationStatus get() = backendGateway.status
    val isCloudConfigured: Boolean get() = supabaseClient.isConfigured

    val userProfile: Flow<UserProfile> = dao.observeUserProfile().map { entity ->
        entity?.toDomain() ?: UserProfile(
            id = SampleDataSeeder.LOCAL_USER_ID,
            displayName = "You",
        )
    }

    val groups: Flow<List<ExpenseGroup>> = dao.observeGroups().map { list ->
        list.map { it.toDomain() }
    }

    val members: Flow<List<Member>> = dao.observeAllMembers().map { list ->
        list.map { it.toDomain() }
    }

    val expenses: Flow<List<ExpenseEntity>> = dao.observeAllExpenses()
    val splits: Flow<List<ExpenseSplitEntity>> = dao.observeAllSplits()

    val settlements: Flow<List<SettlementItem>> = dao.observeAllSettlements().map { list ->
        list.map { it.toDomain() }
    }

    val invitations: Flow<List<GroupInvitation>> = dao.observeAllInvitations().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun initializeIfNeeded() {
        SampleDataSeeder.ensureDefaultProfile(dao)
        if (dao.countGroups() == 0) {
            SampleDataSeeder.seedSampleGujaratTrip(dao)
        }
    }

    suspend fun updateDisplayName(newName: String) {
        val current = dao.getUserProfileOnce() ?: UserProfileEntity(
            id = SampleDataSeeder.LOCAL_USER_ID,
            displayName = "You",
            email = "",
            phoneNumber = "",
            isEmailVerified = false,
            isPhoneVerified = false,
            authConnected = false,
            updatedAt = System.currentTimeMillis(),
        )
        val trimmed = newName.trim().ifEmpty { "You" }
        dao.upsertUserProfile(current.copy(displayName = trimmed, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateLocalContactDraft(email: String, phone: String) {
        val current = dao.getUserProfileOnce() ?: return
        dao.upsertUserProfile(
            current.copy(
                email = email.trim(),
                phoneNumber = phone.trim(),
                isEmailVerified = false,
                isPhoneVerified = false,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun requireAdminMember(groupId: String, actorMemberId: String): MemberEntity {
        val member = dao.getMemberById(actorMemberId)
            ?: throw AdminPermissionException("Member not found in this group.")
        if (member.groupId != groupId || member.role != MemberRole.OWNER.name) {
            throw AdminPermissionException("Only the group administrator can perform this action.")
        }
        return member
    }

    suspend fun createGroup(
        name: String,
        description: String,
        type: GroupType,
        memberNames: List<String>,
        maxMembers: Int = InviteLinkConfig.MAX_GROUP_MEMBERS,
        tripDateLabel: String = "",
    ): String {
        val (groupId, _) = createGroupInternal(
            name = name,
            description = description,
            type = type,
            memberNames = memberNames,
            maxMembers = maxMembers,
            tripDateLabel = tripDateLabel,
            generateInvite = false,
        )
        return groupId
    }

    suspend fun createGroupWithInvite(
        name: String,
        description: String,
        type: GroupType,
        memberNames: List<String>,
        maxMembers: Int = InviteLinkConfig.MAX_GROUP_MEMBERS,
        tripDateLabel: String = "",
        expiryHours: Long = 24L * 7L,
    ): Pair<String, GroupInvitation> {
        val (groupId, invite) = createGroupInternal(
            name = name,
            description = description,
            type = type,
            memberNames = memberNames,
            maxMembers = maxMembers,
            tripDateLabel = tripDateLabel,
            generateInvite = true,
            expiryHours = expiryHours,
        )
        return groupId to requireNotNull(invite) { "Invitation link could not be generated." }
    }

    private suspend fun createGroupInternal(
        name: String,
        description: String,
        type: GroupType,
        memberNames: List<String>,
        maxMembers: Int,
        tripDateLabel: String,
        generateInvite: Boolean,
        expiryHours: Long = 24L * 7L,
    ): Pair<String, GroupInvitation?> {
        val now = System.currentTimeMillis()
        val groupId = UUID.randomUUID().toString()
        val adminMemberId = UUID.randomUUID().toString()
        val adminToken = generateAccessToken()
        val profile = dao.getUserProfileOnce()
        val selfName = profile?.displayName?.ifBlank { "You" } ?: "You"

        val distinctExtras = memberNames
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals(selfName, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(InviteLinkConfig.MAX_GROUP_MEMBERS - 1)

        val clampedMax = maxMembers
            .coerceAtLeast((1 + distinctExtras.size).coerceAtLeast(2))
            .coerceAtMost(InviteLinkConfig.MAX_GROUP_MEMBERS)

        val extrasDomain = distinctExtras.mapIndexed { idx, friendName ->
            Member(
                id = UUID.randomUUID().toString(),
                groupId = groupId,
                userId = null,
                displayName = friendName,
                role = MemberRole.MEMBER,
                isCurrentUser = false,
                isSampleData = false,
                avatarColorHex = AvatarPalette[(idx + 1) % AvatarPalette.size],
            )
        }

        // If Supabase is configured, create the group + admin + invite atomically on Supabase first
        if (supabaseClient.isConfigured) {
            val remoteRes = supabaseClient.createGroupWithInvite(
                groupId = groupId,
                name = name.trim(),
                description = description.trim(),
                type = type,
                tripDateLabel = tripDateLabel.trim(),
                maxMembers = clampedMax,
                adminName = selfName,
                adminEmail = profile?.email.orEmpty(),
                adminPhone = profile?.phoneNumber.orEmpty(),
                adminMemberId = adminMemberId,
                adminToken = adminToken,
                expiryHours = expiryHours,
                initialMembers = extrasDomain,
            )
            if (remoteRes.isSuccess) {
                val created = remoteRes.getOrThrow()
                dao.upsertGroup(
                    ExpenseGroupEntity(
                        id = created.groupId,
                        name = name.trim(),
                        description = description.trim(),
                        type = type.name,
                        coverKey = "default",
                        isSampleData = false,
                        createdByUserId = SampleDataSeeder.LOCAL_USER_ID,
                        maxMembers = created.maxMembers,
                        tripDateLabel = tripDateLabel.trim(),
                        createdAt = now,
                        updatedAt = now,
                        syncStatus = SyncStatus.SYNCED.name,
                        remoteAccessToken = adminToken,
                        isRemoteAdmin = true,
                        isSyncedToCloud = true,
                    )
                )
                val selfMember = MemberEntity(
                    id = created.adminMemberId,
                    groupId = created.groupId,
                    userId = SampleDataSeeder.LOCAL_USER_ID,
                    displayName = selfName,
                    email = profile?.email.orEmpty(),
                    phoneNumber = profile?.phoneNumber.orEmpty(),
                    role = MemberRole.OWNER.name,
                    isCurrentUser = true,
                    isSampleData = false,
                    avatarColorHex = AvatarPalette[0],
                    syncStatus = SyncStatus.SYNCED.name,
                )
                val extraEntities = extrasDomain.map {
                    MemberEntity(
                        id = it.id,
                        groupId = created.groupId,
                        userId = null,
                        displayName = it.displayName,
                        email = "",
                        phoneNumber = "",
                        role = MemberRole.MEMBER.name,
                        isCurrentUser = false,
                        isSampleData = false,
                        avatarColorHex = it.avatarColorHex,
                        syncStatus = SyncStatus.SYNCED.name,
                    )
                }
                dao.upsertMembers(listOf(selfMember) + extraEntities)

                val invEntity = GroupInvitationEntity(
                    id = created.invitation.id,
                    groupId = created.groupId,
                    channel = InviteChannel.LINK.name,
                    contactValue = "",
                    inviteCode = created.invitation.inviteCode,
                    isActive = created.invitation.isActive,
                    expiresAtMillis = created.invitation.expiresAtMillis,
                    createdByMemberId = created.adminMemberId,
                    createdAt = created.invitation.createdAtMillis,
                    syncStatus = SyncStatus.SYNCED.name,
                )
                dao.upsertInvitation(invEntity)
                return created.groupId to invEntity.toDomain()
            } else {
                // Do not pretend a cloud group/invite succeeded if Supabase rejected or failed
                throw remoteRes.exceptionOrNull()
                    ?: IllegalStateException("Could not create shared group on Supabase.")
            }
        }

        // Local-only Room storage (when Supabase is not configured yet)
        dao.upsertGroup(
            ExpenseGroupEntity(
                id = groupId,
                name = name.trim(),
                description = description.trim(),
                type = type.name,
                coverKey = "default",
                isSampleData = false,
                createdByUserId = SampleDataSeeder.LOCAL_USER_ID,
                maxMembers = clampedMax,
                tripDateLabel = tripDateLabel.trim(),
                createdAt = now,
                updatedAt = now,
                syncStatus = SyncStatus.LOCAL_ONLY.name,
                remoteAccessToken = "",
                isRemoteAdmin = true,
                isSyncedToCloud = false,
            )
        )

        val selfMember = MemberEntity(
            id = adminMemberId,
            groupId = groupId,
            userId = SampleDataSeeder.LOCAL_USER_ID,
            displayName = selfName,
            email = profile?.email.orEmpty(),
            phoneNumber = profile?.phoneNumber.orEmpty(),
            role = MemberRole.OWNER.name,
            isCurrentUser = true,
            isSampleData = false,
            avatarColorHex = AvatarPalette[0],
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        val extraEntities = extrasDomain.map {
            MemberEntity(
                id = it.id,
                groupId = groupId,
                userId = null,
                displayName = it.displayName,
                email = "",
                phoneNumber = "",
                role = MemberRole.MEMBER.name,
                isCurrentUser = false,
                isSampleData = false,
                avatarColorHex = it.avatarColorHex,
                syncStatus = SyncStatus.LOCAL_ONLY.name,
            )
        }
        dao.upsertMembers(listOf(selfMember) + extraEntities)

        val invite = if (generateInvite) {
            generateGroupInvitation(
                groupId = groupId,
                actorMemberId = adminMemberId,
                channel = InviteChannel.LINK,
                contactValue = "",
                expiryHours = expiryHours,
                regenerate = true,
            ).getOrThrow()
        } else null

        return groupId to invite
    }

    suspend fun updateGroupSettings(
        groupId: String,
        actorMemberId: String,
        name: String,
        description: String,
        type: GroupType,
        maxMembers: Int,
        tripDateLabel: String,
    ): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        val currentCount = dao.getMembersForGroup(groupId).size
        require(name.isNotBlank()) { "Group name cannot be empty." }
        require(maxMembers in 2..InviteLinkConfig.MAX_GROUP_MEMBERS) {
            "Member limit must be between 2 and ${InviteLinkConfig.MAX_GROUP_MEMBERS}."
        }
        require(maxMembers >= currentCount) {
            "Maximum limit ($maxMembers) cannot be below the current member count ($currentCount)."
        }

        if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            supabaseClient.updateGroupSettings(
                groupId = groupId,
                adminToken = group.remoteAccessToken,
                name = name.trim(),
                description = description.trim(),
                type = type,
                maxMembers = maxMembers,
                tripDateLabel = tripDateLabel.trim(),
            ).getOrThrow()
        }

        dao.updateGroup(
            group.copy(
                name = name.trim(),
                description = description.trim(),
                type = type.name,
                maxMembers = maxMembers,
                tripDateLabel = tripDateLabel.trim(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateMemberLimit(
        groupId: String,
        actorMemberId: String,
        newMaxMembers: Int,
    ): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        val currentCount = dao.getMembersForGroup(groupId).size
        require(newMaxMembers in 2..InviteLinkConfig.MAX_GROUP_MEMBERS) {
            "Member limit must be between 2 and ${InviteLinkConfig.MAX_GROUP_MEMBERS}."
        }
        require(newMaxMembers >= currentCount) {
            "Member limit cannot be smaller than current members ($currentCount)."
        }

        if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            supabaseClient.updateGroupSettings(
                groupId = groupId,
                adminToken = group.remoteAccessToken,
                name = group.name,
                description = group.description,
                type = runCatching { GroupType.valueOf(group.type) }.getOrDefault(GroupType.TRIP),
                maxMembers = newMaxMembers,
                tripDateLabel = group.tripDateLabel,
            ).getOrThrow()
        }

        dao.updateGroup(group.copy(maxMembers = newMaxMembers, updatedAt = System.currentTimeMillis()))
    }

    suspend fun removeMember(
        groupId: String,
        actorMemberId: String,
        targetMemberId: String,
    ): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        val target = dao.getMemberById(targetMemberId) ?: error("Member not found.")
        require(target.groupId == groupId) { "Member does not belong to this group." }
        require(target.role != MemberRole.OWNER.name) { "The group administrator cannot be removed." }

        if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            supabaseClient.removeMember(
                groupId = groupId,
                adminToken = group.remoteAccessToken,
                targetMemberId = targetMemberId,
            ).getOrThrow()
        }
        dao.deleteMemberById(targetMemberId)
    }

    suspend fun deleteGroup(groupId: String, actorMemberId: String): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        if (group.isSyncedToCloud && supabaseClient.isConfigured && group.isRemoteAdmin) {
            supabaseClient.deleteGroup(groupId, group.remoteAccessToken).getOrThrow()
        }
        dao.deleteGroupById(groupId)
    }

    suspend fun addMember(
        groupId: String,
        actorMemberId: String,
        displayName: String,
        email: String,
        phoneNumber: String,
        isSampleGroup: Boolean,
        colorIndex: Int,
    ): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        val existingMembers = dao.getMembersForGroup(groupId)
        if (existingMembers.size >= group.maxMembers) {
            throw IllegalStateException("Group is full (${existingMembers.size}/${group.maxMembers}). Maximum limit is ${InviteLinkConfig.MAX_GROUP_MEMBERS} members.")
        }
        if (isDuplicateMember(existingMembers, displayName, email, phoneNumber)) {
            throw IllegalStateException("\"${displayName.trim()}\" is already a member of this group.")
        }

        val newMemberId = UUID.randomUUID().toString()
        val avatarColor = AvatarPalette[colorIndex % AvatarPalette.size]
        val syncStatus = if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            supabaseClient.addMemberDirect(
                groupId = groupId,
                adminToken = group.remoteAccessToken,
                memberId = newMemberId,
                displayName = displayName.trim(),
                email = email.trim(),
                phone = phoneNumber.trim(),
                avatarColorHex = avatarColor,
            ).getOrThrow()
            SyncStatus.SYNCED.name
        } else {
            SyncStatus.LOCAL_ONLY.name
        }

        dao.upsertMember(
            MemberEntity(
                id = newMemberId,
                groupId = groupId,
                userId = null,
                displayName = displayName.trim(),
                email = email.trim(),
                phoneNumber = phoneNumber.trim(),
                role = MemberRole.MEMBER.name,
                isCurrentUser = false,
                isSampleData = isSampleGroup,
                avatarColorHex = avatarColor,
                syncStatus = syncStatus,
            )
        )
    }

    suspend fun generateGroupInvitation(
        groupId: String,
        actorMemberId: String,
        channel: InviteChannel,
        contactValue: String,
        expiryHours: Long = 24L * 7L,
        regenerate: Boolean = true,
    ): Result<GroupInvitation> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")

        if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            val remoteInvite = supabaseClient.regenerateInvite(
                groupId = groupId,
                adminToken = group.remoteAccessToken,
                expiryHours = expiryHours,
            ).getOrThrow()
            dao.deactivateInvitationsForGroup(groupId)
            val entity = GroupInvitationEntity(
                id = remoteInvite.id,
                groupId = remoteInvite.groupId,
                channel = channel.name,
                contactValue = contactValue.trim(),
                inviteCode = remoteInvite.inviteCode,
                isActive = remoteInvite.isActive,
                expiresAtMillis = remoteInvite.expiresAtMillis,
                createdByMemberId = actorMemberId,
                createdAt = remoteInvite.createdAtMillis,
                syncStatus = SyncStatus.SYNCED.name,
            )
            dao.upsertInvitation(entity)
            return@runCatching entity.toDomain()
        }

        if (regenerate) {
            dao.deactivateInvitationsForGroup(groupId)
        }
        val code = generateUniqueInviteCode()
        val now = System.currentTimeMillis()
        val entity = GroupInvitationEntity(
            id = UUID.randomUUID().toString(),
            groupId = group.id,
            channel = channel.name,
            contactValue = contactValue.trim(),
            inviteCode = code,
            isActive = true,
            expiresAtMillis = now + expiryHours * 60L * 60L * 1000L,
            createdByMemberId = actorMemberId,
            createdAt = now,
            syncStatus = SyncStatus.LOCAL_ONLY.name,
        )
        dao.upsertInvitation(entity)
        entity.toDomain()
    }

    suspend fun deactivateInvitation(
        groupId: String,
        actorMemberId: String,
        invitationId: String,
    ): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            supabaseClient.deactivateInvite(
                groupId = groupId,
                adminToken = group.remoteAccessToken,
                invitationId = invitationId,
            ).getOrThrow()
        }
        dao.deactivateInvitationById(invitationId)
    }

    suspend fun deactivateAllInvitations(
        groupId: String,
        actorMemberId: String,
    ): Result<Unit> = runCatching {
        requireAdminMember(groupId, actorMemberId)
        val group = dao.getGroupById(groupId) ?: error("Group not found.")
        if (group.isSyncedToCloud && supabaseClient.isConfigured) {
            val active = dao.getInvitationsForGroup(groupId).filter { it.isActive }
            active.forEach { inv ->
                supabaseClient.deactivateInvite(groupId, group.remoteAccessToken, inv.id).getOrThrow()
            }
        }
        dao.deactivateInvitationsForGroup(groupId)
    }

    suspend fun previewInvitation(rawCode: String, nowMillis: Long = System.currentTimeMillis()): InvitePreviewResult {
        val code = extractInviteCode(rawCode)
        if (code.isBlank()) return InvitePreviewResult.NotFound("")

        // 1. Check Supabase first when configured so cross-device invites work across phones
        if (supabaseClient.isConfigured) {
            val remoteRes = supabaseClient.getInvitePreview(code)
            if (remoteRes.isSuccess) {
                val preview = remoteRes.getOrThrow()
                if (preview !is InvitePreviewResult.NotFound) {
                    return preview
                }
            } else {
                // Only fall back to Room if this exact code already exists locally as a local-only group.
                val localOnly = dao.getInvitationByCode(code)?.let { inv ->
                    dao.getGroupById(inv.groupId)?.takeIf { !it.isSyncedToCloud }
                }
                if (localOnly == null) {
                    return InvitePreviewResult.ServiceError(
                        inviteCode = code,
                        message = remoteRes.exceptionOrNull()?.message
                            ?: "Could not reach Supabase to verify invitation code $code.",
                    )
                }
            }
        }

        // 2. Local Room lookup (preserves existing offline/local invitations)
        val invEntity = dao.getInvitationByCode(code) ?: return InvitePreviewResult.NotFound(code)
        val inv = invEntity.toDomain()
        val groupEntity = dao.getGroupById(inv.groupId) ?: return InvitePreviewResult.NotFound(code)
        val group = groupEntity.toDomain()
        val members = dao.getMembersForGroup(group.id)

        return when {
            !inv.isActive -> InvitePreviewResult.Deactivated(group.name, inv.inviteCode)
            inv.isExpired(nowMillis) -> InvitePreviewResult.Expired(group.name, inv.inviteCode, inv.expiresAtMillis)
            members.size >= group.maxMembers -> InvitePreviewResult.GroupFull(group.name, members.size, group.maxMembers)
            else -> {
                val adminName = members.firstOrNull { it.role == MemberRole.OWNER.name }?.displayName
                    ?: "Group Admin"
                InvitePreviewResult.Valid(
                    invitation = inv,
                    group = group,
                    adminName = adminName,
                    currentMemberCount = members.size,
                    availableSlots = (group.maxMembers - members.size).coerceAtLeast(0),
                    existingMemberNames = members.map { it.displayName },
                )
            }
        }
    }

    suspend fun joinGroupByInvitation(
        rawCode: String,
        memberName: String,
        email: String = "",
        phoneNumber: String = "",
        nowMillis: Long = System.currentTimeMillis(),
    ): JoinGroupResult {
        val cleanName = memberName.trim()
        if (cleanName.isBlank()) {
            return JoinGroupResult.Rejected("Please enter your full name to join the group.")
        }
        val code = extractInviteCode(rawCode)
        if (code.isBlank()) {
            return JoinGroupResult.Rejected("This invitation link is missing a valid invite code.")
        }

        // 1. Check if this invitation exists only locally (never touched cloud)
        val localInv = dao.getInvitationByCode(code)
        val localGroup = localInv?.let { dao.getGroupById(it.groupId) }
        val isLocalOnlyInvite = localGroup != null && !localGroup.isSyncedToCloud

        if (supabaseClient.isConfigured && !isLocalOnlyInvite) {
            val remoteJoin = supabaseClient.joinGroupByInvite(code, cleanName, email.trim(), phoneNumber.trim())
            if (remoteJoin.isFailure) {
                return JoinGroupResult.Rejected(
                    remoteJoin.exceptionOrNull()?.message
                        ?: "Could not reach Supabase to verify this invitation. Please try again."
                )
            }
            return when (val r = remoteJoin.getOrThrow()) {
                is RemoteJoinResult.Joined -> {
                    // Pull complete shared group snapshot into local Room DB
                    val pullRes = supabaseClient.pullGroupSnapshot(
                        groupId = r.groupId,
                        accessToken = r.memberToken,
                        isRemoteAdmin = false,
                        localSelfMemberId = r.memberId,
                    )
                    if (pullRes.isSuccess) {
                        persistRemoteSnapshot(pullRes.getOrThrow(), r.memberToken, isRemoteAdmin = false)
                    } else {
                        // Still create minimal local record so user isn't lost, marked pending sync
                        dao.upsertGroup(
                            ExpenseGroupEntity(
                                id = r.groupId,
                                name = r.groupName,
                                description = "",
                                type = GroupType.TRIP.name,
                                coverKey = "default",
                                isSampleData = false,
                                createdByUserId = "remote",
                                maxMembers = r.maxMembers,
                                tripDateLabel = "",
                                createdAt = System.currentTimeMillis(),
                                updatedAt = System.currentTimeMillis(),
                                syncStatus = SyncStatus.PENDING_SYNC.name,
                                remoteAccessToken = r.memberToken,
                                isRemoteAdmin = false,
                                isSyncedToCloud = true,
                            )
                        )
                    }
                    JoinGroupResult.Joined(
                        groupId = r.groupId,
                        memberId = r.memberId,
                        groupName = r.groupName,
                    )
                }
                is RemoteJoinResult.Duplicate -> JoinGroupResult.DuplicateMember(r.groupName, r.memberName)
                is RemoteJoinResult.Rejected -> JoinGroupResult.Rejected(r.reason)
            }
        }

        // 2. Local-only join path (no Supabase configured or local-only group)
        val preview = previewInvitation(rawCode, nowMillis)
        return when (preview) {
            is InvitePreviewResult.ServiceError ->
                JoinGroupResult.Rejected(preview.message)
            is InvitePreviewResult.NotFound ->
                JoinGroupResult.Rejected("Invitation code \"${preview.inviteCode}\" is invalid or not found.")
            is InvitePreviewResult.Deactivated ->
                JoinGroupResult.Rejected("This invitation for \"${preview.groupName}\" has been deactivated by the administrator.")
            is InvitePreviewResult.Expired ->
                JoinGroupResult.Rejected("This invitation for \"${preview.groupName}\" has expired. Ask the administrator for a new link.")
            is InvitePreviewResult.GroupFull ->
                JoinGroupResult.Rejected("\"${preview.groupName}\" is full (${preview.memberCount}/${preview.maxMembers} members).")
            is InvitePreviewResult.Valid -> {
                val existingMembers = dao.getMembersForGroup(preview.group.id)
                if (isDuplicateMember(existingMembers, cleanName, email, phoneNumber)) {
                    return JoinGroupResult.DuplicateMember(preview.group.name, cleanName)
                }
                val newMemberId = UUID.randomUUID().toString()
                dao.upsertMember(
                    MemberEntity(
                        id = newMemberId,
                        groupId = preview.group.id,
                        userId = null,
                        displayName = cleanName,
                        email = email.trim(),
                        phoneNumber = phoneNumber.trim(),
                        role = MemberRole.MEMBER.name,
                        isCurrentUser = false,
                        isSampleData = preview.group.isSampleData,
                        avatarColorHex = AvatarPalette[existingMembers.size % AvatarPalette.size],
                        syncStatus = SyncStatus.LOCAL_ONLY.name,
                    )
                )
                JoinGroupResult.Joined(
                    groupId = preview.group.id,
                    memberId = newMemberId,
                    groupName = preview.group.name,
                )
            }
        }
    }

    suspend fun saveExpense(
        existingExpenseId: String?,
        groupId: String,
        description: String,
        amountPaise: Long,
        payerMemberId: String,
        createdByMemberId: String,
        category: ExpenseCategory,
        splitMode: SplitMode,
        dateMillis: Long,
        notes: String,
        isSampleData: Boolean,
        splits: List<ExpenseSplit>,
    ) {
        val now = System.currentTimeMillis()
        val expId = existingExpenseId ?: UUID.randomUUID().toString()
        val groupEntity = dao.getGroupById(groupId)

        var syncStatus = SyncStatus.LOCAL_ONLY
        if (groupEntity != null && groupEntity.isSyncedToCloud && supabaseClient.isConfigured && !isSampleData) {
            val pushRes = supabaseClient.upsertExpense(
                groupId = groupId,
                accessToken = groupEntity.remoteAccessToken,
                expense = ExpenseItem(
                    id = expId,
                    groupId = groupId,
                    description = description.trim(),
                    amountPaise = amountPaise,
                    payerMemberId = payerMemberId,
                    createdByMemberId = createdByMemberId,
                    category = category,
                    splitMode = splitMode,
                    dateMillis = dateMillis,
                    notes = notes.trim(),
                    isSampleData = false,
                    createdAt = now,
                    updatedAt = now,
                    splits = splits.map { it.copy(expenseId = expId) },
                ),
            )
            syncStatus = if (pushRes.isSuccess) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        }

        val expenseEntity = ExpenseEntity(
            id = expId,
            groupId = groupId,
            description = description.trim(),
            amountPaise = amountPaise,
            payerMemberId = payerMemberId,
            createdByMemberId = createdByMemberId,
            category = category.name,
            splitMode = splitMode.name,
            dateMillis = dateMillis,
            notes = notes.trim(),
            isSampleData = isSampleData,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus.name,
        )
        val splitEntities = splits.map { split ->
            ExpenseSplitEntity(
                id = UUID.randomUUID().toString(),
                expenseId = expId,
                memberId = split.memberId,
                sharePaise = split.sharePaise,
                percentageBasisPoints = split.percentageBasisPoints,
            )
        }
        dao.saveExpenseWithSplits(expenseEntity, splitEntities)
    }

    suspend fun deleteExpense(expenseId: String) {
        val allGroups = dao.getSyncedGroups()
        for (g in allGroups) {
            val matches = dao.getExpensesForGroup(g.id).any { it.id == expenseId }
            if (matches && supabaseClient.isConfigured) {
                supabaseClient.deleteExpense(g.id, g.remoteAccessToken, expenseId)
                break
            }
        }
        dao.deleteExpenseById(expenseId)
    }

    suspend fun recordSettlement(
        groupId: String,
        fromMemberId: String,
        toMemberId: String,
        amountPaise: Long,
        paymentMethod: PaymentMethod,
        dateMillis: Long,
        note: String,
        isSampleData: Boolean,
    ) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val groupEntity = dao.getGroupById(groupId)

        var syncStatus = SyncStatus.LOCAL_ONLY
        if (groupEntity != null && groupEntity.isSyncedToCloud && supabaseClient.isConfigured && !isSampleData) {
            val pushRes = supabaseClient.recordSettlement(
                groupId = groupId,
                accessToken = groupEntity.remoteAccessToken,
                settlement = SettlementItem(
                    id = id,
                    groupId = groupId,
                    fromMemberId = fromMemberId,
                    toMemberId = toMemberId,
                    amountPaise = amountPaise,
                    paymentMethod = paymentMethod,
                    dateMillis = dateMillis,
                    note = note.trim(),
                    isSampleData = false,
                    createdAt = now,
                ),
            )
            syncStatus = if (pushRes.isSuccess) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        }

        dao.upsertSettlement(
            SettlementEntity(
                id = id,
                groupId = groupId,
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                amountPaise = amountPaise,
                paymentMethod = paymentMethod.name,
                dateMillis = dateMillis,
                note = note.trim(),
                isSampleData = isSampleData,
                createdAt = now,
                syncStatus = syncStatus.name,
            )
        )
    }

    suspend fun deleteSettlement(settlementId: String) {
        dao.deleteSettlementById(settlementId)
    }

    /**
     * Pushes any PENDING_SYNC offline expenses/settlements and pulls the latest shared
     * members, invitations, expenses, and settlements from Supabase for every synced group.
     */
    suspend fun syncAllCloudGroups(): Result<Int> = runCatching {
        if (!supabaseClient.isConfigured) {
            throw IllegalStateException("Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets.")
        }
        val syncedGroups = dao.getSyncedGroups()
        var refreshed = 0
        for (g in syncedGroups) {
            // 1. Push pending expenses
            dao.getExpensesForGroup(g.id)
                .filter { it.syncStatus == SyncStatus.PENDING_SYNC.name }
                .forEach { pending ->
                    val sp = dao.getSplitsForExpense(pending.id).map {
                        ExpenseSplit(it.id, it.expenseId, it.memberId, it.sharePaise, it.percentageBasisPoints)
                    }
                    val pushRes = supabaseClient.upsertExpense(
                        groupId = g.id,
                        accessToken = g.remoteAccessToken,
                        expense = ExpenseItem(
                            id = pending.id,
                            groupId = pending.groupId,
                            description = pending.description,
                            amountPaise = pending.amountPaise,
                            payerMemberId = pending.payerMemberId,
                            createdByMemberId = pending.createdByMemberId,
                            category = runCatching { ExpenseCategory.valueOf(pending.category) }
                                .getOrDefault(ExpenseCategory.OTHER),
                            splitMode = runCatching { SplitMode.valueOf(pending.splitMode) }
                                .getOrDefault(SplitMode.EQUAL),
                            dateMillis = pending.dateMillis,
                            notes = pending.notes,
                            isSampleData = false,
                            createdAt = pending.createdAt,
                            updatedAt = pending.updatedAt,
                            splits = sp,
                        ),
                    )
                    if (pushRes.isSuccess) {
                        dao.upsertExpense(pending.copy(syncStatus = SyncStatus.SYNCED.name))
                    }
                }

            // 2. Push pending settlements
            dao.getSettlementsForGroup(g.id)
                .filter { it.syncStatus == SyncStatus.PENDING_SYNC.name }
                .forEach { pending ->
                    val pushRes = supabaseClient.recordSettlement(
                        groupId = g.id,
                        accessToken = g.remoteAccessToken,
                        settlement = pending.toDomain(),
                    )
                    if (pushRes.isSuccess) {
                        dao.upsertSettlement(pending.copy(syncStatus = SyncStatus.SYNCED.name))
                    }
                }

            // 3. Pull latest authoritative snapshot
            val localSelfId = dao.getMembersForGroup(g.id).firstOrNull { it.isCurrentUser }?.id
            val pullRes = supabaseClient.pullGroupSnapshot(
                groupId = g.id,
                accessToken = g.remoteAccessToken,
                isRemoteAdmin = g.isRemoteAdmin,
                localSelfMemberId = localSelfId,
            )
            if (pullRes.isSuccess) {
                persistRemoteSnapshot(pullRes.getOrThrow(), g.remoteAccessToken, g.isRemoteAdmin)
                refreshed++
            }
        }
        refreshed
    }

    private suspend fun persistRemoteSnapshot(
        snapshot: RemoteGroupSnapshot,
        accessToken: String,
        isRemoteAdmin: Boolean,
    ) {
        val groupEntity = ExpenseGroupEntity(
            id = snapshot.group.id,
            name = snapshot.group.name,
            description = snapshot.group.description,
            type = snapshot.group.type.name,
            coverKey = snapshot.group.coverKey,
            isSampleData = false,
            createdByUserId = snapshot.group.createdByUserId,
            maxMembers = snapshot.group.maxMembers,
            tripDateLabel = snapshot.group.tripDateLabel,
            createdAt = snapshot.group.createdAt,
            updatedAt = snapshot.group.updatedAt,
            syncStatus = SyncStatus.SYNCED.name,
            remoteAccessToken = accessToken,
            isRemoteAdmin = isRemoteAdmin,
            isSyncedToCloud = true,
        )
        val memberEntities = snapshot.members.map { m ->
            MemberEntity(
                id = m.id,
                groupId = m.groupId,
                userId = m.userId,
                displayName = m.displayName,
                email = m.email,
                phoneNumber = m.phoneNumber,
                role = m.role.name,
                isCurrentUser = m.isCurrentUser,
                isSampleData = false,
                avatarColorHex = m.avatarColorHex,
                syncStatus = SyncStatus.SYNCED.name,
            )
        }
        val inviteEntities = snapshot.invitations.map { inv ->
            GroupInvitationEntity(
                id = inv.id,
                groupId = inv.groupId,
                channel = inv.channel.name,
                contactValue = inv.contactValue,
                inviteCode = inv.inviteCode,
                isActive = inv.isActive,
                expiresAtMillis = inv.expiresAtMillis,
                createdByMemberId = inv.createdByMemberId,
                createdAt = inv.createdAt,
                syncStatus = SyncStatus.SYNCED.name,
            )
        }
        val expenseEntities = snapshot.expenses.map { e ->
            ExpenseEntity(
                id = e.id,
                groupId = e.groupId,
                description = e.description,
                amountPaise = e.amountPaise,
                payerMemberId = e.payerMemberId,
                createdByMemberId = e.createdByMemberId,
                category = e.category.name,
                splitMode = e.splitMode.name,
                dateMillis = e.dateMillis,
                notes = e.notes,
                isSampleData = false,
                createdAt = e.createdAt,
                updatedAt = e.updatedAt,
                syncStatus = SyncStatus.SYNCED.name,
            )
        }
        val splitEntities = snapshot.expenses.flatMap { e ->
            e.splits.map { s ->
                ExpenseSplitEntity(
                    id = s.id,
                    expenseId = e.id,
                    memberId = s.memberId,
                    sharePaise = s.sharePaise,
                    percentageBasisPoints = s.percentageBasisPoints,
                )
            }
        }
        val settlementEntities = snapshot.settlements.map { st ->
            SettlementEntity(
                id = st.id,
                groupId = st.groupId,
                fromMemberId = st.fromMemberId,
                toMemberId = st.toMemberId,
                amountPaise = st.amountPaise,
                paymentMethod = st.paymentMethod.name,
                dateMillis = st.dateMillis,
                note = st.note,
                isSampleData = false,
                createdAt = st.createdAt,
                syncStatus = SyncStatus.SYNCED.name,
            )
        }
        dao.replaceRemoteGroupSnapshot(
            group = groupEntity,
            members = memberEntities,
            invitations = inviteEntities,
            expenses = expenseEntities,
            splits = splitEntities,
            settlements = settlementEntities,
        )
    }

    suspend fun removeSampleData() {
        dao.deleteAllSampleGroups()
    }

    suspend fun restoreSampleGujaratTrip() {
        SampleDataSeeder.seedSampleGujaratTrip(dao)
    }

    suspend fun tryCloudSync(): Result<Unit> = syncAllCloudGroups().map { Unit }

    private suspend fun generateUniqueInviteCode(): String {
        repeat(6) {
            val candidate = "TM-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
            if (dao.getInvitationByCode(candidate) == null) return candidate
        }
        return "TM-${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
    }

    private fun generateAccessToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun isDuplicateMember(
        existing: List<MemberEntity>,
        name: String,
        email: String,
        phone: String,
    ): Boolean {
        val normName = name.trim().lowercase()
        val normEmail = email.trim().lowercase()
        val normPhone = phone.replace(Regex("[^0-9+]"), "")
        return existing.any { m ->
            val nameMatch = m.displayName.trim().lowercase() == normName
            val emailMatch = normEmail.isNotEmpty() && m.email.trim().lowercase() == normEmail
            val phoneMatch = normPhone.length >= 8 && m.phoneNumber.replace(Regex("[^0-9+]"), "") == normPhone
            nameMatch || emailMatch || phoneMatch
        }
    }

    companion object {
        fun extractInviteCode(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""

            val withoutFragment = trimmed.substringBefore("#")
            val query = withoutFragment.substringAfter("?", missingDelimiterValue = "")
            if (query.isNotEmpty()) {
                val codeParam = query.split("&")
                    .firstOrNull { it.startsWith("code=", ignoreCase = true) }
                    ?.substringAfter("=")
                    ?.trim()
                if (!codeParam.isNullOrEmpty()) {
                    return codeParam.uppercase()
                }
            }

            val pathPart = withoutFragment.substringBefore("?").trimEnd('/')
            if (pathPart.isEmpty()) return ""

            val lastSegment = pathPart.substringAfterLast("/").trim()
            if (lastSegment.equals("join", ignoreCase = true)) return ""
            return lastSegment.uppercase()
        }
    }
}

private fun UserProfileEntity.toDomain() = UserProfile(
    id = id,
    displayName = displayName,
    email = email,
    phoneNumber = phoneNumber,
    isEmailVerified = isEmailVerified,
    isPhoneVerified = isPhoneVerified,
    authConnected = authConnected,
    updatedAt = updatedAt,
)

private fun ExpenseGroupEntity.toDomain() = ExpenseGroup(
    id = id,
    name = name,
    description = description,
    type = runCatching { GroupType.valueOf(type) }.getOrDefault(GroupType.OTHER),
    coverKey = coverKey,
    isSampleData = isSampleData,
    createdByUserId = createdByUserId,
    maxMembers = maxMembers.coerceIn(2, InviteLinkConfig.MAX_GROUP_MEMBERS),
    tripDateLabel = tripDateLabel,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.LOCAL_ONLY),
    isSyncedToCloud = isSyncedToCloud,
    isRemoteAdmin = isRemoteAdmin,
)

private fun MemberEntity.toDomain() = Member(
    id = id,
    groupId = groupId,
    userId = userId,
    displayName = displayName,
    email = email,
    phoneNumber = phoneNumber,
    role = runCatching { MemberRole.valueOf(role) }.getOrDefault(MemberRole.MEMBER),
    isCurrentUser = isCurrentUser,
    isSampleData = isSampleData,
    avatarColorHex = avatarColorHex,
    syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.LOCAL_ONLY),
)

private fun SettlementEntity.toDomain() = SettlementItem(
    id = id,
    groupId = groupId,
    fromMemberId = fromMemberId,
    toMemberId = toMemberId,
    amountPaise = amountPaise,
    paymentMethod = runCatching { PaymentMethod.valueOf(paymentMethod) }.getOrDefault(PaymentMethod.UPI),
    dateMillis = dateMillis,
    note = note,
    isSampleData = isSampleData,
    createdAt = createdAt,
    syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.LOCAL_ONLY),
)

private fun GroupInvitationEntity.toDomain() = GroupInvitation(
    id = id,
    groupId = groupId,
    channel = runCatching { InviteChannel.valueOf(channel) }.getOrDefault(InviteChannel.LINK),
    contactValue = contactValue,
    inviteCode = inviteCode,
    isActive = isActive,
    expiresAtMillis = if (expiresAtMillis > 0L) expiresAtMillis else createdAt + 7L * 24L * 60L * 60L * 1000L,
    createdByMemberId = createdByMemberId,
    createdAt = createdAt,
    syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.LOCAL_ONLY),
)
