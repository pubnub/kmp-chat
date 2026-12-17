package com.pubnub.chat.internal.metadata

import com.pubnub.api.PubNub
import com.pubnub.api.PubNubException
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncUser
import com.pubnub.api.models.consumer.objects.PNKey
import com.pubnub.api.models.consumer.objects.PNMemberKey
import com.pubnub.api.models.consumer.objects.PNMembershipKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.chat.Channel
import com.pubnub.chat.Membership
import com.pubnub.chat.Message
import com.pubnub.chat.ThreadChannel
import com.pubnub.chat.User
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.HTTP_ERROR_400
import com.pubnub.chat.internal.error.PubNubErrorMessage.PREVIOUS_PAGE_NOT_SUPPORTED
import com.pubnub.chat.internal.util.catchAsync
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
import com.pubnub.kmp.then
import com.pubnub.kmp.thenAsync

/**
 * [MetadataRepository] that keeps the metadata in DataSync.
 */
internal class DataSyncMetadataRepository(private val pubNub: PubNub) : MetadataRepository {
    override fun getUser(chat: ChatInternal, userId: String): PNFuture<User?> {
        return pubNub.dataSync.getUser(userId)
            .then { result -> result.data.toUser(chat) }
            .nullOn404()
    }

    override fun getUsers(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetUsersResponse> {
        if (page is PNPage.PNPrev) {
            return PubNubException(PREVIOUS_PAGE_NOT_SUPPORTED).asFuture()
        }
        return pubNub.dataSync.getUsers(
            filterFast = filter,
            sort = sort.map { it.toDataSyncSortField() },
            limit = limit,
            cursor = page?.pageHash,
        ).then { result ->
            val users = result.data.map {
                it.toUser(chat)
            }
            GetUsersResponse(
                users = users,
                next = result.next.cursor?.takeIf { result.next.hasNext }?.let { PNPage.PNNext(it) },
                prev = null,
                // DataSync does not return a total count; see GetUsersResponse.total.
                total = 0,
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
    ): PNFuture<User> {
        val fields = DataSyncUserFields(
            name,
            externalId,
            profileUrl,
            email,
            custom,
            type,
            status
        )
        return pubNub.dataSync.createUser(
            classVersion = DATA_SYNC_USER_CLASS_VERSION,
            userId = id,
            status = fields.status,
            payload = fields.toPayload(),
        ).then { result -> result.data.toUser(chat) }
    }

    override fun updateUser(
        chat: ChatInternal,
        id: String,
        values: User.UpdatableValues,
        ifMatchesEtag: String?,
    ): PNFuture<User?> {
        val fields = values.toDataSyncUserFields()
        val operations = fields.toPatchOperations()

        if (operations.isEmpty()) {
            return getUser(chat, id)
        }

        return pubNub.dataSync.updateUser(userId = id, operations = operations, ifMatch = ifMatchesEtag)
            .then { result -> result.data }
            .catchAsync { error ->
                if (error is PubNubException && error.statusCode == HTTP_ERROR_400 && fields.hasPayloadFields) {
                    addPayloadIfMissing(id, fields, ifMatchesEtag, error)
                } else {
                    Result.failure<PNDataSyncUser>(error).asFuture()
                }
            }
            .then<_, User?> { user -> user.toUser(chat) }
            .nullOn404()
    }

    private fun addPayloadIfMissing(
        id: String,
        fields: DataSyncUserFields,
        ifMatchesEtag: String?,
        patchError: PubNubException,
    ): PNFuture<PNDataSyncUser> =
        pubNub.dataSync.getUser(id).thenAsync { result ->
            val stored = result.data
            if (stored.payload != null) {
                patchError.asFuture()
            } else {
                pubNub.dataSync.updateUser(
                    userId = id,
                    operations = fields.toWholePayloadPatchOperations(),
                    ifMatch = ifMatchesEtag ?: stored.eTag,
                ).then { it.data }
            }
        }

    override fun removeUser(userId: String): PNFuture<Unit> =
        pubNub.dataSync.removeUser(userId)
            .then { }.nullOn404()
            .then { }

    override fun getMutedUsers(mutedUsersStorageId: String): PNFuture<Set<String>> {
        TODO("Not yet implemented")
    }

    override fun setMutedUsers(
        mutedUsersStorageId: String,
        ownerUserId: String,
        mutedUsers: Set<String>,
    ): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

    override fun streamMutedUsers(mutedUsersStorageId: String, callback: (Set<String>) -> Unit): AutoCloseable {
        TODO("Not yet implemented")
    }

    override fun getChannel(chat: ChatInternal, channelId: String): PNFuture<Channel?> {
        TODO("Not yet implemented")
    }

    override fun getChannels(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetChannelsResponse> {
        TODO("Not yet implemented")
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
        TODO("Not yet implemented")
    }

    override fun getThreadChannel(
        chat: ChatInternal,
        parentMessage: Message,
        threadChannelId: String,
    ): PNFuture<ThreadChannel> {
        TODO("Not yet implemented")
    }

    override fun removeChannel(channelId: String): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

    override fun getMemberships(
        chat: ChatInternal,
        user: User,
        limit: Int?,
        page: PNPage?,
        filter: String?,
        sort: Collection<PNSortKey<PNMembershipKey>>,
    ): PNFuture<MembershipsResponse> {
        TODO("Not yet implemented")
    }

    override fun setMemberships(
        chat: ChatInternal,
        user: User,
        memberships: Collection<MembershipInput>,
        filter: String?,
    ): PNFuture<MembershipsResponse> {
        TODO("Not yet implemented")
    }

    override fun membershipExists(userId: String, channelId: String): PNFuture<Boolean> {
        TODO("Not yet implemented")
    }

    override fun removeMembership(userId: String, channelId: String): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

    override fun getMembers(
        chat: ChatInternal,
        channel: Channel,
        limit: Int?,
        page: PNPage?,
        filter: String?,
        sort: Collection<PNSortKey<PNMemberKey>>,
    ): PNFuture<MembersResponse> {
        TODO("Not yet implemented")
    }

    override fun setMembers(
        chat: ChatInternal,
        channel: Channel,
        members: Collection<MemberInput>,
        filter: String,
    ): PNFuture<List<Membership>> {
        TODO("Not yet implemented")
    }

    override fun getUserRestrictions(
        userId: String,
        channelId: String?,
        limit: Int?,
        page: PNPage?,
        sort: Collection<PNSortKey<PNMembershipKey>>,
    ): PNFuture<GetRestrictionsResponse> {
        TODO("Not yet implemented")
    }

    override fun getChannelRestrictions(
        channelId: String,
        userId: String?,
        limit: Int?,
        page: PNPage?,
        sort: Collection<PNSortKey<PNMemberKey>>,
    ): PNFuture<GetRestrictionsResponse> {
        TODO("Not yet implemented")
    }

    override fun setRestriction(channelId: String, userId: String, custom: CustomObject): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

    override fun removeRestriction(channelId: String, userId: String): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

    override fun streamUserUpdates(
        chat: ChatInternal,
        users: Collection<User>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable {
        TODO("Not yet implemented")
    }

    override fun streamChannelUpdates(
        chat: ChatInternal,
        channels: Collection<Channel>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable {
        TODO("Not yet implemented")
    }

    override fun streamMembershipUpdates(
        chat: ChatInternal,
        memberships: Collection<Membership>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable {
        TODO("Not yet implemented")
    }
}
