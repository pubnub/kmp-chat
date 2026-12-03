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
 * The single boundary between Chat code and the storage of users, channels and memberships metadata.
 */
interface MetadataRepository {
    fun getUser(chat: ChatInternal, userId: String): PNFuture<User?>

    fun getUsers(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetUsersResponse>

    fun setUser(
        chat: ChatInternal,
        id: String,
        name: String?,
        externalId: String?,
        profileUrl: String?,
        email: String?,
        custom: CustomObject?,
        type: String?,
        status: String?,
    ): PNFuture<User>

    fun updateUser(chat: ChatInternal, user: User, values: User.UpdatableValues): PNFuture<User>

    fun removeUser(userId: String): PNFuture<Unit>

    fun getMutedUsers(mutedUsersStorageId: String): PNFuture<Set<String>>

    fun setMutedUsers(mutedUsersStorageId: String, ownerUserId: String, mutedUsers: Set<String>): PNFuture<Unit>

    /**
     * Streams changes of the mute list stored under [mutedUsersStorageId]. The returned [AutoCloseable] stops the stream.
     */
    fun streamMutedUsers(mutedUsersStorageId: String, callback: (Set<String>) -> Unit): AutoCloseable

    fun getChannel(chat: ChatInternal, channelId: String): PNFuture<Channel?>

    fun getChannels(
        chat: ChatInternal,
        filter: String?,
        sort: Collection<PNSortKey<PNKey>>,
        limit: Int?,
        page: PNPage?,
    ): PNFuture<GetChannelsResponse>

    fun setChannel(
        chat: ChatInternal,
        id: String,
        name: String?,
        description: String?,
        custom: CustomObject?,
        type: ChannelType?,
        status: String?,
    ): PNFuture<Channel>

    fun getThreadChannel(chat: ChatInternal, parentMessage: Message, threadChannelId: String): PNFuture<ThreadChannel>

    fun removeChannel(channelId: String): PNFuture<Unit>

    /**
     * Memberships of [user]. Memberships that only store restrictions are never returned.
     */
    fun getMemberships(
        chat: ChatInternal,
        user: User,
        limit: Int?,
        page: PNPage?,
        filter: String?,
        sort: Collection<PNSortKey<PNMembershipKey>>,
    ): PNFuture<MembershipsResponse>

    fun setMemberships(
        chat: ChatInternal,
        user: User,
        memberships: Collection<MembershipInput>,
        filter: String?,
    ): PNFuture<MembershipsResponse>

    fun membershipExists(userId: String, channelId: String): PNFuture<Boolean>

    fun removeMembership(userId: String, channelId: String): PNFuture<Unit>

    fun getMembers(
        chat: ChatInternal,
        channel: Channel,
        limit: Int?,
        page: PNPage?,
        filter: String?,
        sort: Collection<PNSortKey<PNMemberKey>>,
    ): PNFuture<MembersResponse>

    fun setMembers(
        chat: ChatInternal,
        channel: Channel,
        members: Collection<MemberInput>,
        filter: String,
    ): PNFuture<List<Membership>>

    /**
     * Restrictions of [userId] on [channelId], or on all channels when [channelId] is null.
     */
    fun getUserRestrictions(
        userId: String,
        channelId: String?,
        limit: Int?,
        page: PNPage?,
        sort: Collection<PNSortKey<PNMembershipKey>>,
    ): PNFuture<GetRestrictionsResponse>

    fun getChannelRestrictions(
        channelId: String,
        userId: String?,
        limit: Int?,
        page: PNPage?,
        sort: Collection<PNSortKey<PNMemberKey>>,
    ): PNFuture<GetRestrictionsResponse>

    // All restriction methods take the plain (unprefixed) channel ID; how restrictions are stored is up to the implementation.
    fun setRestriction(channelId: String, userId: String, custom: CustomObject): PNFuture<Unit>

    fun removeRestriction(channelId: String, userId: String): PNFuture<Unit>

    fun streamUserUpdates(chat: ChatInternal, users: Collection<User>, callback: (MetadataEvent) -> Unit): AutoCloseable

    fun streamChannelUpdates(
        chat: ChatInternal,
        channels: Collection<Channel>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable

    fun streamMembershipUpdates(
        chat: ChatInternal,
        memberships: Collection<Membership>,
        callback: (MetadataEvent) -> Unit,
    ): AutoCloseable
}
