package com.pubnub.chat.internal.metadata

import com.pubnub.api.models.consumer.objects.PNKey
import com.pubnub.api.models.consumer.objects.PNMemberKey
import com.pubnub.api.models.consumer.objects.PNMembershipKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.chat.Channel
import com.pubnub.chat.Membership
import com.pubnub.chat.Message
import com.pubnub.chat.ThreadChannel
import com.pubnub.chat.User
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.membership.MembersResponse
import com.pubnub.chat.membership.MembershipsResponse
import com.pubnub.chat.restrictions.GetRestrictionsResponse
import com.pubnub.chat.types.ChannelType
import com.pubnub.chat.types.GetChannelsResponse
import com.pubnub.chat.user.GetUsersResponse
import com.pubnub.kmp.CustomObject
import com.pubnub.kmp.PNFuture

/**
 * [MetadataRepository] that keeps the metadata in DataSync.
 */
internal class DataSyncMetadataRepository : MetadataRepository {
    override fun getUser(chat: ChatInternal, userId: String): PNFuture<User?> {
        TODO("Not yet implemented")
    }

    override fun getUsers(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetUsersResponse> {
        TODO("Not yet implemented")
    }

    override fun setUser(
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
        TODO("Not yet implemented")
    }

    override fun updateUser(chat: ChatInternal, user: User, values: User.UpdatableValues): PNFuture<User> {
        TODO("Not yet implemented")
    }

    override fun removeUser(userId: String): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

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
        filter: String,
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

    override fun setRestriction(moderationChannelId: String, userId: String, custom: CustomObject): PNFuture<Unit> {
        TODO("Not yet implemented")
    }

    override fun removeRestriction(moderationChannelId: String, userId: String): PNFuture<Unit> {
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
