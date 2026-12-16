package com.pubnub.chat.internal.metadata

import com.pubnub.api.PubNub
import com.pubnub.api.PubNubException
import com.pubnub.api.enums.PNStatusCategory
import com.pubnub.api.models.consumer.PNStatus
import com.pubnub.api.models.consumer.objects.PNKey
import com.pubnub.api.models.consumer.objects.PNMemberKey
import com.pubnub.api.models.consumer.objects.PNMembershipKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.api.models.consumer.objects.member.MemberInclude
import com.pubnub.api.models.consumer.objects.member.PNMember
import com.pubnub.api.models.consumer.objects.member.PNMemberArrayResult
import com.pubnub.api.models.consumer.objects.membership.MembershipInclude
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembership
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembershipArrayResult
import com.pubnub.api.models.consumer.objects.uuid.PNUUIDMetadataArrayResult
import com.pubnub.api.models.consumer.objects.uuid.PNUUIDMetadataResult
import com.pubnub.api.models.consumer.pubsub.objects.PNDeleteChannelMetadataEventMessage
import com.pubnub.api.models.consumer.pubsub.objects.PNDeleteMembershipEventMessage
import com.pubnub.api.models.consumer.pubsub.objects.PNDeleteUUIDMetadataEventMessage
import com.pubnub.api.models.consumer.pubsub.objects.PNObjectEventResult
import com.pubnub.api.models.consumer.pubsub.objects.PNSetChannelMetadataEventMessage
import com.pubnub.api.models.consumer.pubsub.objects.PNSetMembershipEventMessage
import com.pubnub.api.models.consumer.pubsub.objects.PNSetUUIDMetadataEventMessage
import com.pubnub.api.utils.PatchValue
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.chat.Channel
import com.pubnub.chat.Membership
import com.pubnub.chat.Message
import com.pubnub.chat.ThreadChannel
import com.pubnub.chat.User
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.INTERNAL_MODERATION_PREFIX
import com.pubnub.chat.internal.MembershipImpl
import com.pubnub.chat.internal.TYPE_PUBNUB_PRIVATE
import com.pubnub.chat.internal.UserImpl
import com.pubnub.chat.internal.channel.ChannelImpl
import com.pubnub.chat.internal.channel.ThreadChannelImpl
import com.pubnub.chat.internal.error.PubNubErrorMessage.FAILED_TO_CREATE_UPDATE_CHANNEL_DATA
import com.pubnub.chat.internal.error.PubNubErrorMessage.FAILED_TO_CREATE_UPDATE_USER_DATA
import com.pubnub.chat.internal.restrictions.RestrictionImpl
import com.pubnub.chat.internal.util.appContextEqualsFilter
import com.pubnub.chat.internal.util.nullOn404
import com.pubnub.chat.membership.MembersResponse
import com.pubnub.chat.membership.MembershipsResponse
import com.pubnub.chat.restrictions.GetRestrictionsResponse
import com.pubnub.chat.types.ChannelType
import com.pubnub.chat.types.GetChannelsResponse
import com.pubnub.chat.user.GetUsersResponse
import com.pubnub.kmp.CustomObject
import com.pubnub.kmp.PNFuture
import com.pubnub.kmp.asFuture
import com.pubnub.kmp.catch
import com.pubnub.kmp.createCustomObject
import com.pubnub.kmp.createEventListener
import com.pubnub.kmp.createStatusListener
import com.pubnub.kmp.remember
import com.pubnub.kmp.then
import com.pubnub.kmp.thenAsync

/**
 * [MetadataRepository] that keeps the metadata in AppContext of the PubNub Core SDK.
 */
internal class AppContextMetadataRepository(private val pubNub: PubNub) : MetadataRepository {
    override fun getUser(chat: ChatInternal, userId: String): PNFuture<User?> {
        return pubNub.getUUIDMetadata(uuid = userId, includeCustom = true)
            .then { pnUUIDMetadataResult: PNUUIDMetadataResult ->
                UserImpl.fromDTO(chat, pnUUIDMetadataResult.data)
            }.nullOn404()
    }

    override fun getUsers(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetUsersResponse> {
        return pubNub.getAllUUIDMetadata(
            limit = limit,
            page = page,
            filter = filter,
            sort = sort,
            includeCount = true,
            includeCustom = true
        ).then { pnUUIDMetadataArrayResult: PNUUIDMetadataArrayResult ->
            val users = pnUUIDMetadataArrayResult.data.map { pnUUIDMetadata ->
                UserImpl.fromDTO(chat, pnUUIDMetadata)
            }
            GetUsersResponse(
                users = users,
                next = pnUUIDMetadataArrayResult.next,
                prev = pnUUIDMetadataArrayResult.prev,
                total = pnUUIDMetadataArrayResult.totalCount ?: 0
            )
        }
    }

    override fun createUser(
        chat: ChatInternal,
        id: String,
        name: String?,
        externalId: String?,
        profileUrl: String?,
        email: String?,
        custom: CustomObject?,
        type: String?,
        status: String?,
    ): PNFuture<User> = setUser(chat, id, name, externalId, profileUrl, email, custom, type, status)

    override fun updateUser(
        chat: ChatInternal,
        id: String,
        values: User.UpdatableValues,
        ifMatchesEtag: String?,
    ): PNFuture<User?> {
        // setUUIDMetadata is an upsert, so an unconditional write must first check that the user exists.
        // A conditional write needs no pre-read: it cannot match the eTag of a user that does not exist.
        if (ifMatchesEtag != null) {
            return setUserValues(chat, id, values, ifMatchesEtag)
        }
        return getUser(chat, id).thenAsync { user ->
            if (user == null) {
                null.asFuture()
            } else {
                setUserValues(chat, id, values, ifMatchesEtag = null)
            }
        }
    }

    private fun setUserValues(
        chat: ChatInternal,
        id: String,
        values: User.UpdatableValues,
        ifMatchesEtag: String?,
    ): PNFuture<User?> {
        return pubNub.setUUIDMetadata(
            uuid = id,
            name = values.name,
            externalId = values.externalId,
            profileUrl = values.profileUrl,
            email = values.email,
            custom = values.custom,
            includeCustom = true,
            type = values.type,
            status = values.status,
            ifMatchesEtag = ifMatchesEtag
        ).then { pnUUIDMetadataResult ->
            UserImpl.fromDTO(chat, pnUUIDMetadataResult.data)
        }
    }

    private fun setUser(
        chat: ChatInternal,
        id: String,
        name: String?,
        externalId: String?,
        profileUrl: String?,
        email: String?,
        custom: CustomObject?,
        type: String?,
        status: String?,
    ): PNFuture<User> {
        return pubNub.setUUIDMetadata(
            uuid = id,
            name = name,
            externalId = externalId,
            profileUrl = profileUrl,
            email = email,
            custom = custom,
            includeCustom = true,
            type = type,
            status = status
        ).then { pnUUIDMetadataResult ->
            UserImpl.fromDTO(chat, pnUUIDMetadataResult.data)
        }
    }

    override fun removeUser(userId: String): PNFuture<Unit> =
        pubNub.removeUUIDMetadata(uuid = userId).then { }

    override fun getMutedUsers(mutedUsersStorageId: String): PNFuture<Set<String>> {
        return pubNub.getUUIDMetadata(
            mutedUsersStorageId,
            includeCustom = true
        ).nullOn404().then {
            customToMutedUsersSet(it?.data?.custom)
        }
    }

    override fun setMutedUsers(
        mutedUsersStorageId: String,
        ownerUserId: String,
        mutedUsers: Set<String>,
    ): PNFuture<Unit> {
        return pubNub.setUUIDMetadata(
            name = ownerUserId,
            uuid = mutedUsersStorageId,
            includeCustom = false,
            type = TYPE_PUBNUB_PRIVATE,
            custom = mutedUsersSetToCustom(mutedUsers)
        ).then { Unit }.remember()
    }

    override fun streamMutedUsers(mutedUsersStorageId: String, callback: (Set<String>) -> Unit): AutoCloseable {
        val eventListener = createEventListener(
            pubNub,
            onObjects = { _, objectEvent ->
                when (val message = objectEvent.extractedMessage) {
                    is PNSetUUIDMetadataEventMessage -> {
                        if (message.data.id == mutedUsersStorageId) {
                            callback(customToMutedUsersSet(message.data.custom))
                        }
                    }

                    is PNDeleteUUIDMetadataEventMessage -> {
                        if (message.uuid == mutedUsersStorageId) {
                            callback(emptySet())
                        }
                    }

                    else -> {}
                }
            }
        )
        val statusListener = createStatusListener(pubNub) { _, status: PNStatus ->
            if (status.category == PNStatusCategory.PNConnectedCategory || status.category == PNStatusCategory.PNSubscriptionChanged) {
                if (mutedUsersStorageId !in pubNub.getSubscribedChannels()) {
                    // The client might have been offline for a while and missed some updates so load the list first
                    getMutedUsers(mutedUsersStorageId).async { result -> result.onSuccess(callback) }
                    pubNub.subscribe(listOf(mutedUsersStorageId))
                }
            }
        }
        pubNub.addListener(eventListener)
        pubNub.addListener(statusListener)

        return AutoCloseable {
            pubNub.removeListener(statusListener)
            pubNub.removeListener(eventListener)
            pubNub.unsubscribe(listOf(mutedUsersStorageId))
        }
    }

    override fun getChannel(chat: ChatInternal, channelId: String): PNFuture<Channel?> {
        return pubNub.getChannelMetadata(channel = channelId, includeCustom = true)
            .then { pnChannelMetadataResult ->
                ChannelImpl.fromDTO(chat, pnChannelMetadataResult.data)
            }.nullOn404()
    }

    override fun getChannels(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetChannelsResponse> {
        return pubNub.getAllChannelMetadata(
            limit = limit,
            page = page,
            filter = filter,
            sort = sort,
            includeCount = true,
            includeCustom = true
        ).then { pnChannelMetadataArrayResult ->
            val channels = pnChannelMetadataArrayResult.data.map { pnChannelMetadata ->
                ChannelImpl.fromDTO(chat, pnChannelMetadata)
            }
            GetChannelsResponse(
                channels = channels,
                next = pnChannelMetadataArrayResult.next,
                prev = pnChannelMetadataArrayResult.prev,
                total = pnChannelMetadataArrayResult.totalCount ?: 0
            )
        }
    }

    override fun setChannel(
        chat: ChatInternal,
        id: String,
        name: String?,
        description: String?,
        custom: CustomObject?,
        type: ChannelType?,
        status: String?,
    ): PNFuture<Channel> {
        return pubNub.setChannelMetadata(
            channel = id,
            name = name,
            description = description,
            custom = custom,
            includeCustom = true,
            type = type?.stringValue,
            status = status
        ).then { pnChannelMetadataResult ->
            ChannelImpl.fromDTO(chat, pnChannelMetadataResult.data)
        }
    }

    override fun getThreadChannel(
        chat: ChatInternal,
        parentMessage: Message,
        threadChannelId: String,
    ): PNFuture<ThreadChannel> {
        return pubNub.getChannelMetadata(channel = threadChannelId, includeCustom = true).then {
            ThreadChannelImpl.fromDTO(chat, parentMessage, it.data)
        }
    }

    override fun removeChannel(channelId: String): PNFuture<Unit> =
        pubNub.removeChannelMetadata(channel = channelId).then { }

    override fun getMemberships(
        chat: ChatInternal,
        user: User,
        limit: Int?,
        page: PNPage?,
        filter: String?,
        sort: Collection<PNSortKey<PNMembershipKey>>,
    ): PNFuture<MembershipsResponse> {
        // Restrictions are stored as memberships of moderation channels, hide them
        val internalModerationFilter = "!(channel.id LIKE '$INTERNAL_MODERATION_PREFIX*')"
        val effectiveFilter = filter?.let { "$internalModerationFilter && ($filter)" } ?: internalModerationFilter
        return pubNub.getMemberships(
            userId = user.id,
            limit = limit,
            page = page,
            filter = effectiveFilter,
            sort = sort,
            include = MembershipInclude(
                includeCustom = true,
                includeStatus = true,
                includeType = true,
                includeTotalCount = true,
                includeChannel = true,
                includeChannelCustom = true,
                includeChannelType = true,
                includeChannelStatus = true
            )
        ).then { pnChannelMembershipArrayResult ->
            pnChannelMembershipArrayResult.toMembershipsResponse(chat, user)
        }
    }

    override fun setMemberships(
        chat: ChatInternal,
        user: User,
        memberships: Collection<MembershipInput>,
        filter: String?,
    ): PNFuture<MembershipsResponse> {
        return pubNub.setMemberships(
            channels = memberships.map { it.toPartial() },
            userId = user.id,
            filter = filter,
            include = MembershipInclude(
                includeCustom = true,
                includeStatus = true,
                includeType = true,
                includeTotalCount = true,
                includeChannel = true,
                includeChannelCustom = true,
                includeChannelType = true,
                includeChannelStatus = true
            )
        ).then { it.toMembershipsResponse(chat, user) }
    }

    override fun membershipExists(userId: String, channelId: String): PNFuture<Boolean> {
        return pubNub.getMemberships(userId = userId, filter = appContextEqualsFilter("channel.id", channelId)).then {
            it.data.isNotEmpty()
        }
    }

    override fun removeMembership(userId: String, channelId: String): PNFuture<Unit> {
        return pubNub.removeMemberships(
            userId = userId,
            channels = listOf(channelId)
        ).then { Unit }
    }

    override fun getMembers(
        chat: ChatInternal,
        channel: Channel,
        limit: Int?,
        page: PNPage?,
        filter: String?,
        sort: Collection<PNSortKey<PNMemberKey>>,
    ): PNFuture<MembersResponse> {
        return pubNub.getChannelMembers(
            channel = channel.id,
            limit = limit,
            page = page,
            filter = filter,
            sort = sort,
            include = MemberInclude(
                includeCustom = true,
                includeStatus = true,
                includeType = true,
                includeTotalCount = true,
                includeUser = true,
                includeUserCustom = true,
                includeUserType = true,
                includeUserStatus = false
            ),
        ).then { result: PNMemberArrayResult ->
            MembersResponse(
                result.next,
                result.prev,
                result.totalCount!!,
                result.status,
                result.data.map { member ->
                    MembershipImpl.fromChannelMemberDTO(chat, member, channel)
                }
            )
        }
    }

    override fun setMembers(
        chat: ChatInternal,
        channel: Channel,
        members: Collection<MemberInput>,
        filter: String,
    ): PNFuture<List<Membership>> {
        return pubNub.setChannelMembers(
            channel.id,
            members.map { PNMember.Partial(uuidId = it.userId, status = it.status) },
            include = MemberInclude(
                includeCustom = true,
                includeStatus = true,
                includeType = false,
                includeTotalCount = true,
                includeUser = true,
                includeUserCustom = true,
                includeUserType = true,
                includeUserStatus = false
            ),
            filter = filter
        ).then { memberArrayResult: PNMemberArrayResult ->
            memberArrayResult.data.map { MembershipImpl.fromChannelMemberDTO(chat, it, channel) }
        }
    }

    override fun getUserRestrictions(
        userId: String,
        channelId: String?,
        limit: Int?,
        page: PNPage?,
        sort: Collection<PNSortKey<PNMembershipKey>>,
    ): PNFuture<GetRestrictionsResponse> {
        val filter = if (channelId != null) {
            appContextEqualsFilter("channel.id", moderationChannelId(channelId))
        } else {
            "channel.id LIKE '$INTERNAL_MODERATION_PREFIX*'"
        }
        return pubNub.getMemberships(
            userId = userId,
            limit = limit,
            page = page,
            filter = filter,
            sort = sort,
            include = MembershipInclude(
                includeCustom = true,
                includeStatus = true,
                includeType = true,
                includeTotalCount = true,
                includeChannel = true,
                includeChannelCustom = true,
                includeChannelType = true,
                includeChannelStatus = true
            )
        ).then { pnChannelMembershipArrayResult: PNChannelMembershipArrayResult ->
            GetRestrictionsResponse(
                restrictions = pnChannelMembershipArrayResult.data.map { pnChannelMembership ->
                    RestrictionImpl.fromChannelMembershipDTO(userId, pnChannelMembership)
                },
                next = pnChannelMembershipArrayResult.next,
                prev = pnChannelMembershipArrayResult.prev,
                total = pnChannelMembershipArrayResult.totalCount ?: 0,
                status = pnChannelMembershipArrayResult.status
            )
        }
    }

    override fun getChannelRestrictions(
        channelId: String,
        userId: String?,
        limit: Int?,
        page: PNPage?,
        sort: Collection<PNSortKey<PNMemberKey>>,
    ): PNFuture<GetRestrictionsResponse> {
        return pubNub.getChannelMembers(
            channel = moderationChannelId(channelId),
            limit = limit,
            page = page,
            filter = userId?.let { appContextEqualsFilter("uuid.id", userId) },
            sort = sort,
            include = MemberInclude(
                includeCustom = true,
                includeStatus = false,
                includeType = false,
                includeTotalCount = true,
                includeUser = true,
                includeUserCustom = true,
                includeUserType = true,
                includeUserStatus = false
            ),
        ).then { pnMemberArrayResult: PNMemberArrayResult ->
            GetRestrictionsResponse(
                restrictions = pnMemberArrayResult.data.map { pnMember ->
                    RestrictionImpl.fromMemberDTO(channelId, pnMember)
                },
                next = pnMemberArrayResult.next,
                prev = pnMemberArrayResult.prev,
                total = pnMemberArrayResult.totalCount ?: 0,
                status = pnMemberArrayResult.status
            )
        }
    }

    override fun setRestriction(channelId: String, userId: String, custom: CustomObject): PNFuture<Unit> {
        val moderationChannelId = moderationChannelId(channelId)
        val members = listOf(PNMember.Partial(uuidId = userId, custom = custom, null))

        return ensureModerationChannelExists(moderationChannelId)
            .thenAsync { ensureUserExists(userId) }
            .thenAsync { pubNub.setChannelMembers(channel = moderationChannelId, users = members) }
            .then { }
    }

    override fun removeRestriction(channelId: String, userId: String): PNFuture<Unit> {
        val moderationChannelId = moderationChannelId(channelId)
        return ensureModerationChannelExists(moderationChannelId)
            .thenAsync { pubNub.removeChannelMembers(channel = moderationChannelId, uuids = listOf(userId)) }
            .then { }
    }

    private fun moderationChannelId(channelId: String) = "$INTERNAL_MODERATION_PREFIX$channelId"

    // If "Enforce referential integrity for memberships" is enabled the moderation channel must exist in AppContext
    private fun ensureModerationChannelExists(moderationChannelId: String): PNFuture<Unit> {
        return pubNub.getChannelMetadata(channel = moderationChannelId, includeCustom = true).nullOn404().thenAsync { existing ->
            if (existing != null) {
                Unit.asFuture()
            } else {
                pubNub.setChannelMetadata(
                    channel = moderationChannelId,
                    includeCustom = true,
                    type = ChannelType.PUBNUB_PRIVATE.stringValue
                ).then { }.catch { exception ->
                    Result.failure(PubNubException(FAILED_TO_CREATE_UPDATE_CHANNEL_DATA, exception))
                }
            }
        }
    }

    // If "Enforce referential integrity for memberships" is enabled the restricted user must exist in AppContext
    private fun ensureUserExists(userId: String): PNFuture<Unit> {
        return pubNub.getUUIDMetadata(uuid = userId, includeCustom = true).nullOn404().thenAsync { existing ->
            if (existing != null) {
                Unit.asFuture()
            } else {
                pubNub.setUUIDMetadata(uuid = userId, includeCustom = true).then { }.catch { exception ->
                    Result.failure(PubNubException(FAILED_TO_CREATE_UPDATE_USER_DATA, exception))
                }
            }
        }
    }

    override fun streamUserUpdates(
        chat: ChatInternal,
        users: Collection<User>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable {
        val tracker = UserEventTracker(chat, users)
        return subscribe(users.map { it.id }.toSet()) { event ->
            val metadataEvent = when (val message = event.extractedMessage) {
                is PNSetUUIDMetadataEventMessage -> tracker.updated(message.data)
                is PNDeleteUUIDMetadataEventMessage -> tracker.deleted(message.uuid)
                else -> null
            }
            metadataEvent?.let(callback)
        }
    }

    override fun streamChannelUpdates(
        chat: ChatInternal,
        channels: Collection<Channel>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable {
        val tracker = ChannelEventTracker(chat, channels)
        return subscribe(channels.map { it.id }.toSet()) { event ->
            val metadataEvent = when (val message = event.extractedMessage) {
                is PNSetChannelMetadataEventMessage -> tracker.updated(message.data)
                is PNDeleteChannelMetadataEventMessage -> tracker.deleted(message.channel)
                else -> null
            }
            metadataEvent?.let(callback)
        }
    }

    override fun streamMembershipUpdates(
        chat: ChatInternal,
        memberships: Collection<Membership>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable {
        val tracker = MembershipEventTracker(chat, memberships)
        return subscribe(memberships.map { it.channel.id }.toSet()) { event ->
            val metadataEvent = when (val message = event.extractedMessage) {
                is PNSetMembershipEventMessage -> tracker.updated(event.channel, message.data)
                is PNDeleteMembershipEventMessage -> tracker.deleted(event.channel, message.data.uuid)
                else -> null
            }
            metadataEvent?.let(callback)
        }
    }

    private fun subscribe(channelIds: Set<String>, onObjects: (PNObjectEventResult) -> Unit): AutoCloseable {
        val listener = createEventListener(pubNub, onObjects = { _, event -> onObjects(event) })
        val subscriptionSet = pubNub.subscriptionSetOf(channelIds)
        subscriptionSet.addListener(listener)
        subscriptionSet.subscribe()
        return subscriptionSet
    }

    private fun MembershipInput.toPartial() = PNChannelMembership.Partial(
        channelId = channelId,
        custom = custom,
        status = status,
        type = type
    )

    private fun PNChannelMembershipArrayResult.toMembershipsResponse(chat: ChatInternal, user: User) =
        MembershipsResponse(
            next = next,
            prev = prev,
            total = totalCount ?: 0,
            status = status,
            memberships = data.map { MembershipImpl.fromMembershipDTO(chat, it, user) }
        )

    private fun customToMutedUsersSet(custom: PatchValue<Map<String, Any?>?>?): Set<String> {
        val mutedUsersList = custom?.value?.getOrElse("m") { "" } as? String
        return mutedUsersList?.split(",")?.filterNot { it.isEmpty() }?.toSet() ?: emptySet()
    }

    private fun mutedUsersSetToCustom(set: Set<String>): CustomObject {
        return createCustomObject(mapOf("m" to set.joinToString(",")))
    }
}
