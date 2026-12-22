package com.pubnub.kmp

import com.pubnub.api.PubNub
import com.pubnub.api.UserId
import com.pubnub.api.endpoints.FetchMessages
import com.pubnub.api.endpoints.objects.channel.GetChannelMetadata
import com.pubnub.api.endpoints.objects.member.GetChannelMembers
import com.pubnub.api.endpoints.objects.member.ManageChannelMembers
import com.pubnub.api.endpoints.objects.membership.GetMemberships
import com.pubnub.api.endpoints.objects.membership.ManageMemberships
import com.pubnub.api.models.consumer.PNBoundedPage
import com.pubnub.api.models.consumer.history.PNFetchMessagesResult
import com.pubnub.api.models.consumer.objects.PNMemberKey
import com.pubnub.api.models.consumer.objects.PNMembershipKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadata
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadataResult
import com.pubnub.api.models.consumer.objects.member.MemberInclude
import com.pubnub.api.models.consumer.objects.member.MemberInput
import com.pubnub.api.models.consumer.objects.member.PNMemberArrayResult
import com.pubnub.api.models.consumer.objects.membership.ChannelMembershipInput
import com.pubnub.api.models.consumer.objects.membership.MembershipInclude
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembership
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembershipArrayResult
import com.pubnub.api.v2.callbacks.Consumer
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.api.v2.createPNConfiguration
import com.pubnub.chat.config.ChatConfiguration
import com.pubnub.chat.internal.ChatImpl
import com.pubnub.chat.internal.INTERNAL_MODERATION_PREFIX
import com.pubnub.chat.internal.MembershipImpl
import com.pubnub.chat.internal.UserImpl
import com.pubnub.chat.internal.channel.ChannelImpl
import com.pubnub.kmp.utils.BaseTest
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.SlotCapture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.mock
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Channel and user ids may legally contain a single quote. Every App Context filter built from an id has to escape it,
 * otherwise the id ends the quoted literal early: the server rejects the filter, or a crafted id injects a predicate.
 */
class AppContextFilterTest : BaseTest() {
    private val pubNub: PubNub = mock(MockMode.strict)
    private lateinit var chat: ChatImpl
    private lateinit var channel: ChannelImpl
    private lateinit var user: UserImpl

    private val getMembershipsFilter: SlotCapture<String?> = Capture.slot()
    private val setMembershipsFilter: SlotCapture<String?> = Capture.slot()
    private val getMembersFilter: SlotCapture<String?> = Capture.slot()
    private val setMembersFilter: SlotCapture<String?> = Capture.slot()

    private val channelId = "bob's-room"
    private val userId = "o'brien"
    private val channelFilter = "channel.id == 'bob\\'s-room'"
    private val userFilter = "uuid.id == 'o\\'brien'"
    private val notModerationFilter = "!(channel.id LIKE '$INTERNAL_MODERATION_PREFIX*')"

    @BeforeTest
    fun setUp() {
        every { pubNub.configuration } returns createPNConfiguration(UserId("me"), "demo", "demo", authToken = null)
        chat = ChatImpl(ChatConfiguration(), pubNub, timerManager = mock(MockMode.strict))
        channel = ChannelImpl(chat, id = channelId)
        user = UserImpl(chat, userId)

        stubGetMemberships(listOf(channelId))
        stubGetChannelMembers()
        stubSetMemberships()
    }

    @Test
    fun membershipUpdate_escapesChannelId() {
        val membership = MembershipImpl(chat, channel, user, null, null, null, null, null)

        membership.update(custom = createCustomObject(mapOf("role" to "admin"))).async {}

        assertEquals(channelFilter, getMembershipsFilter.get())
        assertEquals(channelFilter, setMembershipsFilter.get())
    }

    @Test
    fun membershipUpdate_keepsCraftedChannelIdInsideLiteral() {
        val craftedChannel = ChannelImpl(chat, id = "x'||channel.id=='secret")
        val membership = MembershipImpl(chat, craftedChannel, user, null, null, null, null, null)

        membership.update(custom = null).async {}

        assertEquals("channel.id == 'x\\'||channel.id==\\'secret'", getMembershipsFilter.get())
    }

    @Test
    fun channelHasMember_escapesBackslashBeforeSingleQuote() {
        // Unless the backslash is escaped too, it would neutralize the one added before the quote and end the literal.
        channel.hasMember("x\\' || uuid.id != '").async {}

        assertEquals("uuid.id == 'x\\\\\\' || uuid.id != \\''", getMembersFilter.get())
    }

    @Test
    fun userGetMemberships_ignoresBlankFilter() {
        listOf("", "  ").forEach { blankFilter ->
            user.getMemberships(filter = blankFilter).async {}

            assertEquals(notModerationFilter, getMembershipsFilter.get())
        }
    }

    @Test
    fun userIsMemberOf_escapesChannelId() {
        user.isMemberOf(channelId).async {}

        assertEquals("$notModerationFilter && ($channelFilter)", getMembershipsFilter.get())
    }

    @Test
    fun userGetMembership_escapesChannelId() {
        user.getMembership(channelId).async {}

        assertEquals("$notModerationFilter && ($channelFilter)", getMembershipsFilter.get())
    }

    @Test
    fun userGetRestrictions_escapesChannelId() {
        user.getRestrictions(channel)

        assertEquals("channel.id == '${INTERNAL_MODERATION_PREFIX}bob\\'s-room'", getMembershipsFilter.get())
    }

    @Test
    fun channelHasMember_escapesUserId() {
        channel.hasMember(userId).async {}

        assertEquals(userFilter, getMembersFilter.get())
    }

    @Test
    fun channelGetMember_escapesUserId() {
        channel.getMember(userId).async {}

        assertEquals(userFilter, getMembersFilter.get())
    }

    @Test
    fun channelGetRestrictions_escapesUserId() {
        channel.getRestrictions(user)

        assertEquals(userFilter, getMembersFilter.get())
    }

    @Test
    fun channelJoin_escapesChannelId() {
        channel.join().async {}

        assertEquals(channelFilter, setMembershipsFilter.get())
    }

    @Test
    fun channelInvite_escapesUserIdAndChannelId() {
        channel.invite(user).async {}

        assertEquals(userFilter, getMembersFilter.get())
        assertEquals(channelFilter, setMembershipsFilter.get())
    }

    @Test
    fun channelInviteMultiple_escapesEveryUserId() {
        val endpoint: ManageChannelMembers = mock(MockMode.strict)
        every {
            pubNub.setChannelMembers(
                channel = any<String>(),
                users = any<List<MemberInput>>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = capture(setMembersFilter),
                sort = any<Collection<PNSortKey<PNMemberKey>>>(),
                include = any<MemberInclude>()
            )
        } returns endpoint
        every { endpoint.async(any()) } returns Unit

        channel.inviteMultiple(listOf(user, UserImpl(chat, "d'arcy"))).async {}

        assertEquals("$userFilter || uuid.id == 'd\\'arcy'", setMembersFilter.get())
    }

    @Test
    fun createDirectConversation_escapesChannelId() {
        stubGetChannelMetadata()
        // invite() must not get as far as its own setMemberships call, which would overwrite the captured filter
        stubGetChannelMembers(respond = false)

        chat.createDirectConversation(user, channelId = channelId).async {}

        assertEquals(channelFilter, setMembershipsFilter.get())
    }

    @Test
    fun createGroupConversation_escapesChannelId() {
        stubGetChannelMetadata()

        chat.createGroupConversation(emptyList(), channelId = channelId).async {}

        assertEquals(channelFilter, setMembershipsFilter.get())
    }

    @Test
    fun markAllMessagesAsRead_escapesEveryChannelId() {
        stubGetMemberships(listOf(channelId, "plain"))
        val fetchMessages: FetchMessages = mock(MockMode.strict)
        every { pubNub.fetchMessages(any(), any<PNBoundedPage>(), any(), any(), any(), any()) } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(Result.success(PNFetchMessagesResult(emptyMap(), null)))
        }

        chat.markAllMessagesAsRead().async {}

        assertEquals("$channelFilter || channel.id == 'plain'", setMembershipsFilter.get())
    }

    private fun stubGetMemberships(channelIds: List<String>) {
        val endpoint: GetMemberships = mock(MockMode.strict)
        every {
            pubNub.getMemberships(
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = capture(getMembershipsFilter),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        } returns endpoint
        every { endpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            val memberships = channelIds.map {
                PNChannelMembership(
                    channel = PNChannelMetadata(id = it),
                    custom = null,
                    updated = "2024-01-01",
                    eTag = "etag",
                    status = null
                )
            }
            callback.accept(
                Result.success(PNChannelMembershipArrayResult(200, memberships, memberships.size, null, null))
            )
        }
    }

    // The tests only inspect the filter, so the endpoint never responds and the flow stops there.
    private fun stubSetMemberships() {
        val endpoint: ManageMemberships = mock(MockMode.strict)
        every {
            pubNub.setMemberships(
                channels = any<List<ChannelMembershipInput>>(),
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = capture(setMembershipsFilter),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        } returns endpoint
        every { endpoint.async(any()) } returns Unit
    }

    private fun stubGetChannelMembers(respond: Boolean = true) {
        val endpoint: GetChannelMembers = mock(MockMode.strict)
        every {
            pubNub.getChannelMembers(
                channel = any<String>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = capture(getMembersFilter),
                sort = any<Collection<PNSortKey<PNMemberKey>>>(),
                include = any<MemberInclude>()
            )
        } returns endpoint
        every { endpoint.async(any()) } calls { (callback: Consumer<Result<PNMemberArrayResult>>) ->
            if (respond) {
                callback.accept(Result.success(PNMemberArrayResult(200, emptyList(), 0, null, null)))
            }
        }
    }

    private fun stubGetChannelMetadata() {
        val endpoint: GetChannelMetadata = mock(MockMode.strict)
        every { pubNub.getChannelMetadata(any(), any()) } returns endpoint
        every { endpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMetadataResult>>) ->
            callback.accept(Result.success(getPNChannelMetadataResult(updatedId = channelId)))
        }
    }
}
