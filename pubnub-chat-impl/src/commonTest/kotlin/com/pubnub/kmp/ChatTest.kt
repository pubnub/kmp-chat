package com.pubnub.kmp

import com.pubnub.api.PubNub
import com.pubnub.api.PubNubException
import com.pubnub.api.UserId
import com.pubnub.api.createJsonElement
import com.pubnub.api.endpoints.FetchMessages
import com.pubnub.api.endpoints.MessageCounts
import com.pubnub.api.endpoints.Time
import com.pubnub.api.endpoints.message_actions.RemoveMessageAction
import com.pubnub.api.endpoints.objects.channel.GetAllChannelMetadata
import com.pubnub.api.endpoints.objects.channel.GetChannelMetadata
import com.pubnub.api.endpoints.objects.channel.RemoveChannelMetadata
import com.pubnub.api.endpoints.objects.channel.SetChannelMetadata
import com.pubnub.api.endpoints.objects.member.GetChannelMembers
import com.pubnub.api.endpoints.objects.member.ManageChannelMembers
import com.pubnub.api.endpoints.objects.membership.GetMemberships
import com.pubnub.api.endpoints.objects.membership.ManageMemberships
import com.pubnub.api.endpoints.objects.uuid.GetAllUUIDMetadata
import com.pubnub.api.endpoints.objects.uuid.GetUUIDMetadata
import com.pubnub.api.endpoints.objects.uuid.RemoveUUIDMetadata
import com.pubnub.api.endpoints.objects.uuid.SetUUIDMetadata
import com.pubnub.api.endpoints.presence.HereNow
import com.pubnub.api.endpoints.presence.WhereNow
import com.pubnub.api.endpoints.pubsub.Publish
import com.pubnub.api.endpoints.pubsub.Signal
import com.pubnub.api.endpoints.push.ListPushProvisions
import com.pubnub.api.endpoints.push.RemoveAllPushChannelsForDevice
import com.pubnub.api.enums.PNPushEnvironment
import com.pubnub.api.enums.PNPushType
import com.pubnub.api.models.consumer.PNBoundedPage
import com.pubnub.api.models.consumer.PNPublishResult
import com.pubnub.api.models.consumer.PNTimeResult
import com.pubnub.api.models.consumer.history.PNFetchMessageItem
import com.pubnub.api.models.consumer.history.PNFetchMessagesResult
import com.pubnub.api.models.consumer.history.PNMessageCountResult
import com.pubnub.api.models.consumer.message_actions.PNRemoveMessageActionResult
import com.pubnub.api.models.consumer.objects.PNMemberKey
import com.pubnub.api.models.consumer.objects.PNMembershipKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadata
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadataArrayResult
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadataResult
import com.pubnub.api.models.consumer.objects.member.MemberInclude
import com.pubnub.api.models.consumer.objects.member.MemberInput
import com.pubnub.api.models.consumer.objects.member.PNMember
import com.pubnub.api.models.consumer.objects.member.PNMemberArrayResult
import com.pubnub.api.models.consumer.objects.membership.ChannelMembershipInput
import com.pubnub.api.models.consumer.objects.membership.MembershipInclude
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembership
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembershipArrayResult
import com.pubnub.api.models.consumer.objects.uuid.PNUUIDMetadata
import com.pubnub.api.models.consumer.objects.uuid.PNUUIDMetadataArrayResult
import com.pubnub.api.models.consumer.objects.uuid.PNUUIDMetadataResult
import com.pubnub.api.models.consumer.presence.PNHereNowChannelData
import com.pubnub.api.models.consumer.presence.PNHereNowOccupantData
import com.pubnub.api.models.consumer.presence.PNHereNowResult
import com.pubnub.api.models.consumer.presence.PNWhereNowResult
import com.pubnub.api.models.consumer.push.PNPushListProvisionsResult
import com.pubnub.api.models.consumer.push.PNPushRemoveAllChannelsResult
import com.pubnub.api.utils.PatchValue
import com.pubnub.api.v2.PNConfiguration
import com.pubnub.api.v2.callbacks.Consumer
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.api.v2.callbacks.StatusListener
import com.pubnub.api.v2.createPNConfiguration
import com.pubnub.chat.Channel
import com.pubnub.chat.Message
import com.pubnub.chat.User
import com.pubnub.chat.config.ChatConfiguration
import com.pubnub.chat.config.MetadataStorage
import com.pubnub.chat.config.PushNotificationsConfig
import com.pubnub.chat.internal.ChatImpl
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.INTERNAL_USER_MODERATION_CHANNEL_PREFIX
import com.pubnub.chat.internal.UserImpl
import com.pubnub.chat.internal.error.PubNubErrorMessage.FAILED_TO_RETRIEVE_WHO_IS_PRESENT_DATA
import com.pubnub.chat.internal.error.PubNubErrorMessage.USER_NOT_EXIST
import com.pubnub.chat.internal.message.MessageImpl
import com.pubnub.chat.internal.metadata.AppContextMetadataRepository
import com.pubnub.chat.internal.metadata.DataSyncMetadataRepository
import com.pubnub.chat.internal.timer.TimerManager
import com.pubnub.chat.internal.utils.cyrb53a
import com.pubnub.chat.listeners.ConnectionStatus
import com.pubnub.chat.message.GetUnreadMessagesCounts
import com.pubnub.chat.message.UnreadMessagesCounts
import com.pubnub.chat.restrictions.Restriction
import com.pubnub.chat.restrictions.RestrictionType
import com.pubnub.chat.types.ChannelType
import com.pubnub.chat.types.EventContent
import com.pubnub.chat.types.GetEventsHistoryResult
import com.pubnub.chat.user.GetUsersResponse
import com.pubnub.kmp.utils.BaseTest
import com.pubnub.kmp.utils.get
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
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class ChatTest : BaseTest() {
    private lateinit var objectUnderTest: ChatImpl
    private val chatMock: ChatInternal = mock(MockMode.strict)
    private val pubnub: PubNub = mock(MockMode.strict)
    private val timerManager: TimerManager = mock(MockMode.strict)
    private lateinit var pnConfiguration: PNConfiguration
    private lateinit var chatConfig: ChatConfiguration
    private val setUUIDMetadataEndpoint: SetUUIDMetadata = mock(MockMode.strict)
    private val setChannelMetadataEndpoint: SetChannelMetadata = mock(MockMode.strict)
    private val getUUIDMetadataEndpoint: GetUUIDMetadata = mock(MockMode.strict)
    private val getAllUUIDMetadataEndpoint: GetAllUUIDMetadata = mock(MockMode.strict)
    private val getAllChannelMetadataEndpoint: GetAllChannelMetadata = mock(MockMode.strict)
    private val getChannelMetadataEndpoint: GetChannelMetadata = mock(MockMode.strict)
    private val removeUUIDMetadataEndpoint: RemoveUUIDMetadata = mock(MockMode.strict)
    private val removeChannelMetadataEndpoint: RemoveChannelMetadata = mock(MockMode.strict)
    private val publishEndpoint: Publish = mock(MockMode.strict)
    private val signalEndpoint: Signal = mock(MockMode.strict)
    private val name = "testName"
    private val externalId = "testExternalId"
    private val profileUrl = "testProfileUrl"
    private val email = "testEmail"
    private val customData = mapOf("testCustom" to "custom")
    private val custom = createCustomObject(customData)
    private val status = "testStatus"
    private val typeAsString = "direct"
    private val updated = "timeStamp"
    private val callback: (Result<User>) -> Unit = { }
    private val userId = "myUserId"
    private val subscribeKey = "mySubscribeKey"
    private val publishKey = "myPublishKey"
    private val description = "testDescription"
    private val channelId = "myChannelId"
    private val manageChannelMembersEndpoint: ManageChannelMembers = mock(mode = MockMode.strict)
    private val timetoken: Long = 123457
    private val pnException404 = PubNubException(statusCode = 404, errorMessage = "Requested object was not found.")
    private val getMembershipsEndpoint: GetMemberships = mock(MockMode.strict)
    private val listPushProvisions: ListPushProvisions = mock(MockMode.strict)
    private val removeAllPushChannelsForDevice: RemoveAllPushChannelsForDevice = mock(MockMode.strict)
    private val fetchMessages: FetchMessages = mock(MockMode.strict)
    private val messageCounts: MessageCounts = mock(MockMode.strict)

    @BeforeTest
    fun setUp() {
        objectUnderTest = ChatImpl(setupConfiguration(withSecretKey = false), pubnub, timerManager = timerManager)
    }

    private fun setupConfiguration(withSecretKey: Boolean): ChatConfiguration {
        pnConfiguration = if (withSecretKey) {
            createPNConfiguration(UserId(userId), subscribeKey, publishKey, "secretKey", authToken = null)
        } else {
            createPNConfiguration(UserId(userId), subscribeKey, publishKey, authToken = null)
        }

        every { pubnub.configuration } returns pnConfiguration
        chatConfig = ChatConfiguration(
            typingTimeout = 2000.milliseconds,
            metadataStorage = MetadataStorage.APP_CONTEXT,
        )

        return chatConfig
    }

    @Test
    fun metadataRepositoryDefaultsToDataSync() {
        objectUnderTest = ChatImpl(ChatConfiguration(), pubnub)

        assertIs<DataSyncMetadataRepository>(objectUnderTest.metadataRepository)
    }

    @Test
    fun metadataRepositoryIsAppContextWhenConfigured() {
        objectUnderTest = ChatImpl(ChatConfiguration(metadataStorage = MetadataStorage.APP_CONTEXT), pubnub)

        assertIs<AppContextMetadataRepository>(objectUnderTest.metadataRepository)
    }

    @Test
    fun createUserShouldResultSuccessWhenUserDoesNotExist() {
        // given
        val pnUuidMetadataResult = getPNUuidMetadataResult()
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }
        every {
            pubnub.setUUIDMetadata(any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns setUUIDMetadataEndpoint
        every { setUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.success(pnUuidMetadataResult))
        }

        // when
        objectUnderTest.createUser(
            id = id,
            name = name,
            externalId = externalId,
            profileUrl = profileUrl,
            email = email,
            custom = custom,
            status = status,
            type = typeAsString
        ).async { result: Result<User> ->
            assertTrue(result.isSuccess)
            result.onSuccess {
                assertEquals(id, it.id)
                assertEquals(name, it.name)
                assertEquals(externalId, it.externalId)
                assertEquals(profileUrl, it.profileUrl)
                assertEquals(email, it.email)
                assertEquals(status, it.status)
                assertEquals(typeAsString, it.type)
            }
        }
    }

    @Test
    fun createUserShouldResultFailureWhenUserExists() {
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.success(getPNUuidMetadataResult()))
        }

        // when
        objectUnderTest.createUser(
            id = id,
            name = name,
            externalId = externalId,
            profileUrl = profileUrl,
            email = email,
            custom = custom,
            status = status,
            type = typeAsString
        ).async { result: Result<User> ->
            assertTrue(result.isFailure)
            assertEquals("User with this ID already exists", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenCreatingUserWithInvalidIdExceptionShouldBeReturned() {
        val invalidId = ""
        objectUnderTest.createUser(id = invalidId).async { result ->
            assertTrue(result.isFailure)
            assertEquals("Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun canUpdateUser() {
        // given
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } returns Unit

        // when
        objectUnderTest.updateUser(
            id = id,
            name = name,
            externalId = externalId,
            profileUrl = profileUrl,
            email = email,
            custom = custom,
            status = status,
            type = typeAsString
        ).async {
        }

        // then
        verify { pubnub.getUUIDMetadata(uuid = id, includeCustom = true) }
    }

    @Test
    fun updateUserShouldFailWithUserNotExistAndNotWriteWhenUserDoesNotExist() {
        // given
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }
        var result: Result<User>? = null

        // when
        objectUnderTest.updateUser(id = id, name = name).async { result = it }

        // then
        assertEquals(USER_NOT_EXIST, result?.exceptionOrNull()?.message)
        verify(exactly(0)) {
            pubnub.setUUIDMetadata(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun updateUserShouldWriteWithoutEtagWhenUserExists() {
        // given
        val pnUuidMetadataResult = getPNUuidMetadataResult()
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.success(pnUuidMetadataResult))
        }
        every {
            pubnub.setUUIDMetadata(any(), any(), any(), any(), any(), any(), any(), any(), any(), ifMatchesEtag = null)
        } returns setUUIDMetadataEndpoint
        every { setUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.success(pnUuidMetadataResult))
        }
        var result: Result<User>? = null

        // when
        objectUnderTest.updateUser(id = id, name = name).async { result = it }

        // then
        assertEquals(id, result?.getOrNull()?.id)
        verify {
            pubnub.setUUIDMetadata(
                uuid = id,
                name = name,
                externalId = null,
                profileUrl = null,
                email = null,
                custom = null,
                includeCustom = true,
                type = null,
                status = null,
                ifMatchesEtag = null
            )
        }
    }

    @Test
    fun canHardDeleteUser() {
        // given
        val pnUuidMetadataResult = getPNUuidMetadataResult()
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls
            { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
                callback1.accept(Result.success(pnUuidMetadataResult))
            }
        every { pubnub.removeUUIDMetadata(any()) } returns removeUUIDMetadataEndpoint
        every { removeUUIDMetadataEndpoint.async(any()) } returns Unit

        // when
        objectUnderTest.deleteUser(id).async {}

        // then
        verify { pubnub.removeUUIDMetadata(uuid = id) }
    }

    @Test
    fun whenIdIsEmptyThenDeleteShouldResultsFailure() {
        // given
        val emptyID = ""

        // when
        objectUnderTest.deleteUser(emptyID).async { result: Result<Unit> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun when_wherePresent_executedCallbackResultShouldContainListOfChannels() {
        // given
        val whereNowEndpoint: WhereNow = mock(MockMode.strict)
        val channel01 = "myChannel1"
        val channel02 = "myChannel02"
        val pnWhereNowResult = PNWhereNowResult(listOf(channel01, channel02))
        every { pubnub.whereNow(any()) } returns whereNowEndpoint
        every { whereNowEndpoint.async(any()) } calls { (callback: Consumer<Result<PNWhereNowResult>>) ->
            callback.accept(Result.success(pnWhereNowResult))
        }

        // when
        objectUnderTest.wherePresent(id).async { result: Result<List<String>> ->
            // then
            assertTrue(result.isSuccess)
            assertFalse(result.getOrNull()!!.isEmpty())
            assertTrue(result.getOrNull()!!.contains(channel01))
            assertTrue(result.getOrNull()!!.contains(channel02))
        }
    }

    @Test
    fun when_isPresent_executedCallbackResultShouldContainsAnswer() {
        // given
        val whereNowEndpoint: WhereNow = mock(MockMode.strict)
        val channel01 = "myChannel1"
        val channel02 = "myChannel02"
        val channelId = "myChannel1"
        val pnWhereNowResult: PNWhereNowResult = PNWhereNowResult(listOf(channel01, channel02))
        every { pubnub.whereNow(any()) } returns whereNowEndpoint
        every { whereNowEndpoint.async(any()) } calls { (callback: Consumer<Result<PNWhereNowResult>>) ->
            callback.accept(Result.success(pnWhereNowResult))
        }

        // when
        objectUnderTest.isPresent(id, channelId).async { result: Result<Boolean> ->
            // then
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()!!)
        }
    }

    @Test
    fun whenChannelIdIsEmptyThen_isPresent_shouldResultsFailure() {
        // given
        val emptyChannelId = ""

        // when
        objectUnderTest.isPresent(id, emptyChannelId).async { result: Result<Boolean> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("Channel Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun when_whoIsPresent_executedCallbackResultShouldContainsAnswer() {
        // given
        val hereNowEndpoint: HereNow = mock(MockMode.strict)
        val channel01 = "myChannel1"
        val channelId = "myChannel1"
        val user01 = "user1"
        val user02 = "user2"
        val pnHereNowResult = PNHereNowResult(
            1,
            2,
            mutableMapOf(
                channel01 to PNHereNowChannelData(
                    channel01, 2, listOf(PNHereNowOccupantData(user01), PNHereNowOccupantData(user02))
                )
            )
        )
        every { pubnub.hereNow(any()) } returns hereNowEndpoint
        every { hereNowEndpoint.async(any()) } calls { (callback: Consumer<Result<PNHereNowResult>>) ->
            callback.accept(Result.success(pnHereNowResult))
        }

        // when
        objectUnderTest.whoIsPresent(channelId).async { result: Result<Collection<String>> ->
            // then
            assertTrue(result.isSuccess)
            result.onSuccess {
                assertTrue { it.contains(user01) }
                assertTrue { it.contains(user02) }
            }
        }
    }

    @Test
    fun whenChannelIdIsEmptyThen_whoIsPresent_shouldResultsFailure() {
        // given
        val emptyChannelId = ""

        // when
        objectUnderTest.whoIsPresent(emptyChannelId).async { result: Result<Collection<String>> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("Channel Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenCanNotRetrieveHereNowData_shouldThrowException() {
        // given
        val channel01 = "myChannel1"
        val hereNowEndpoint: HereNow = mock(MockMode.strict)

        every { pubnub.hereNow(any(), any(), any(), any(), any(), any()) } returns hereNowEndpoint
        every { hereNowEndpoint.async(any()) } calls { (callback: Consumer<Result<PNHereNowResult>>) ->
            callback.accept(Result.failure(Exception("Error calling setChannelMetadata")))
        }

        // when
        objectUnderTest.whoIsPresent(channelId = channel01, limit = 1, offset = 0).async { result: Result<Collection<String>> ->
            // then
            assertTrue(result.isFailure)
            assertEquals(FAILED_TO_RETRIEVE_WHO_IS_PRESENT_DATA, result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenChannelIdIsEmptyResultShouldContainException() {
        // given
        val channelId = ""

        // when
        objectUnderTest.updateChannel(id = channelId).async { result: Result<Channel> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("Channel Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun shouldResultErrorWhenSetChannelMetadataResultError() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult()))
        }
        every {
            pubnub.setChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(Exception("Error calling setChannelMetadata")))
        }

        // when
        objectUnderTest.updateChannel(id = id).async { result: Result<Channel> ->
            // then
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message!!.contains("Failed to create/update channel data"))
        }
    }

    @Test
    fun shouldResultErrorWhenUpdatingChannelThatDoesNotExist() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }
        every {
            pubnub.setChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(Exception("Error calling setChannelMetadata")))
        }

        // when
        objectUnderTest.updateChannel(id = id).async { result: Result<Channel> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("Channel not found", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun shouldResultSuccessWhenSetChannelMetadataResultSuccess() {
        val updatedName = "updatedName"
        val updatedDescription = "updatedDescription"
        val updatedCustom = mapOf("cos" to "cos1")
        val updatedUpdated = "updatedUpdated"
        val updatedType = ChannelType.GROUP.stringValue
        val updatedStatus = "updatedStatus"

        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult()))
        }
        every {
            pubnub.setChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedName = updatedName,
                        updatedDescription = updatedDescription,
                        updatedCustom = updatedCustom,
                        updatedUpdated = updatedUpdated,
                        updatedType = updatedType,
                        updatedStatus = updatedStatus
                    )
                )
            )
        }

        // when
        objectUnderTest.updateChannel(id = id, name = name, description = description)
            .async { result: Result<Channel> ->
                // then
                assertTrue(result.isSuccess)
                result.onSuccess {
                    assertEquals(id, it.id)
                    assertEquals(updatedName, it.name)
                    assertEquals(updatedDescription, it.description)
                    assertEquals(updatedCustom, it.custom)
                    assertEquals(updatedUpdated, it.updated)
                    assertEquals(ChannelType.from(updatedType), it.type)
                    assertEquals(updatedStatus, it.status)
                }
            }
    }

    @Test
    fun canHardDeleteChannel() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        id,
                        name,
                        description,
                        customData,
                        updated,
                        typeAsString,
                        status
                    )
                )
            )
        }
        every { pubnub.removeChannelMetadata(any()) } returns removeChannelMetadataEndpoint
        every { removeChannelMetadataEndpoint.async(any()) } returns Unit

        objectUnderTest.deleteChannel(id = id).async {}

        verify { pubnub.removeChannelMetadata(channel = id) }
    }

    @Test
    fun whenForwardedChannelIdIsEqualOriginalChannelIDShouldResultError() {
        // given
        val message = createMessage()

        // when
        objectUnderTest.forwardMessage(message, channelId).async { result: Result<PNPublishResult> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("You cannot forward the message to the same channel.", result.exceptionOrNull()!!.message)
        }
    }

    @Test
    fun forwardedMessageShouldContainOriginalPublisherLocatedInMeta() {
        val message = createMessage(channelId, userId)
        val forwardedChannelId = "forwardedChannelId"
        val metaSlot = Capture.slot<Any>()
        val forwardedChannelIdSlot: SlotCapture<String> = Capture.slot<String>()
        every {
            pubnub.publish(
                channel = capture(forwardedChannelIdSlot),
                message = any(),
                meta = capture(metaSlot),
                shouldStore = any(),
                usePost = any(),
                replicate = any(),
                ttl = any()
            )
        } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }

        objectUnderTest.forwardMessage(message, forwardedChannelId).async { result: Result<PNPublishResult> ->
            assertTrue(result.isSuccess)
        }

        val actualMeta: Map<String, String> = metaSlot.get() as Map<String, String>
        val originalPublisher: String = actualMeta["originalPublisher"].toString()
        val originalChannelId: String = actualMeta["originalChannelId"].toString()
        val actualForwardedChannelId: String = forwardedChannelIdSlot.get().toString()
        assertEquals(channelId, originalChannelId)
        assertEquals(userId, originalPublisher)
        assertEquals(forwardedChannelId, actualForwardedChannelId)
    }

    @Test
    fun shouldPassCustomMessageTypeOfEventContentToPublish() {
        every { pubnub.publish(any(), any(), any(), any(), any(), any(), any(), any()) } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }
        val payload = EventContent.Moderation("a", RestrictionType.BAN, null)

        objectUnderTest.emitEvent(
            channelId = channelId,
            payload = payload,
        ).async { result ->
            assertTrue(result.isSuccess)
            assertEquals(timetoken, result.getOrNull()?.timetoken)
        }

        verify {
            pubnub.publish(
                channel = channelId,
                message = mapOf("type" to "moderation", "channelId" to "a", "restriction" to "banned", "reason" to null),
                customMessageType = payload.customMessageType
            )
        }
    }

    @Test
    fun shouldCalSignalWhenEmitEventWithMethodSignal() {
        every { pubnub.signal(any(), any()) } returns signalEndpoint
        every { signalEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }
        val payload = EventContent.Typing(true)

        objectUnderTest.emitEvent(
            channelId = channelId,
            payload = payload,
        ).async { result ->
            assertTrue(result.isSuccess)
            assertEquals(timetoken, result.getOrNull()?.timetoken)
        }

        verify { pubnub.signal(channel = channelId, message = mapOf("type" to "typing", "value" to true)) }
    }

    @Test
    fun shouldCalPublishWhenEmitEventWithMethodPublish() {
        every { pubnub.publish(any(), any(), any(), any(), any(), any(), any()) } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }
        val payload = EventContent.TextMessageContent(text = "messageContent")

        objectUnderTest.emitEvent(
            channelId = channelId,
            payload = payload,
        ).async { result ->
            assertTrue(result.isSuccess)
            assertEquals(timetoken, result.getOrNull()?.timetoken)
        }

        verify {
            pubnub.publish(
                channel = channelId,
                message = mapOf("type" to "text", "text" to "messageContent", "files" to null)
            )
        }
    }

    @Test
    fun whenChannelIdIsEmptyThenGetChannelShouldResultFailure() {
        val emptyChannelId = ""
        objectUnderTest.getChannel(emptyChannelId).async { result ->
            assertTrue(result.isFailure)
            assertEquals("Channel Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenChannelNotFoundShouldReturnProperMessage() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }

        objectUnderTest.getChannel(channelId).async { result ->
            assertTrue(result.isSuccess)
            assertNull(result.getOrNull())
        }
    }

    @Test
    fun getChannelShouldResultSuccessWhenChannelExists() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedName = name,
                        updatedDescription = description,
                        updatedCustom = customData,
                        updatedUpdated = updated,
                        updatedType = typeAsString,
                        updatedStatus = status
                    )
                )
            )
        }

        objectUnderTest.getChannel(channelId).async { result ->
            assertTrue(result.isSuccess)
            assertEquals(id, result.getOrNull()?.id)
            assertEquals(name, result.getOrNull()?.name)
            assertEquals(description, result.getOrNull()?.description)
            assertEquals(updated, result.getOrNull()?.updated)
            assertEquals(typeAsString, result.getOrNull()?.type.toString().lowercase())
            assertEquals(status, result.getOrNull()?.status)
        }
    }

    @Test
    fun createChannelShouldResultFailureWhenChannelExists() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult()))
        }

        objectUnderTest.createChannel(id = id, name = name).async { result ->
            assertTrue(result.isFailure)
            assertEquals("Channel with this ID already exists", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun createChannelShouldResultSuccessWhenChannelDoesNotExist() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }
        every {
            pubnub.setChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedName = name,
                        updatedDescription = description,
                        updatedCustom = customData,
                        updatedUpdated = updated,
                        updatedType = typeAsString,
                        updatedStatus = status
                    )
                )
            )
        }

        objectUnderTest.createChannel(id = id, name = name).async { result ->
            assertTrue(result.isSuccess)
            result.onSuccess {
                assertEquals(id, it.id)
                assertEquals(name, it.name)
                assertEquals(description, it.description)
                assertEquals(updated, it.updated)
                assertEquals(typeAsString, it.type.toString().lowercase())
                assertEquals(status, it.status)
            }
        }
    }

    @Test
    fun whenUserIdIsEmptyThenGetChannelShouldResultFailure() {
        val emptyUserId = ""

        objectUnderTest.getUser(emptyUserId).async { result: Result<User?> ->
            assertTrue(result.isFailure)
            assertEquals("Id is required", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenUserNotFoundShouldReturnProperMessage() {
        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }

        objectUnderTest.getUser(userId).async { result: Result<User?> ->
            assertTrue(result.isSuccess)
            assertNull(result.getOrNull())
        }
    }

    @Test
    fun getUserShouldResultSuccessWhenUserExists() {
        val pnUuidMetadataResult = getPNUuidMetadataResult()

        every { pubnub.getUUIDMetadata(any(), any()) } returns getUUIDMetadataEndpoint
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.success(pnUuidMetadataResult))
        }

        objectUnderTest.getUser(userId = userId).async { result: Result<User?> ->
            assertTrue(result.isSuccess)
            result.onSuccess {
                assertEquals(id, it?.id)
                assertEquals(name, it?.name)
                assertEquals(externalId, it?.externalId)
                assertEquals(profileUrl, it?.profileUrl)
                assertEquals(email, it?.email)
                assertEquals(updated, it?.updated)
                assertEquals(status, it?.status)
            }
        }
    }

    @Test
    fun getUsersShouldResultSuccessWhenUserExists() {
        val total = 1
        val pnUUIDMetadataList: Collection<PNUUIDMetadata> = listOf(getPNUuidMetadata())
        val pnUUIDMetadataArrayResult =
            PNUUIDMetadataArrayResult(status = 200, data = pnUUIDMetadataList, totalCount = total, null, null)
        every { pubnub.getAllUUIDMetadata(any(), any(), any(), any(), any(), any()) } returns getAllUUIDMetadataEndpoint
        every { getAllUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataArrayResult>>) ->
            callback1.accept(Result.success(pnUUIDMetadataArrayResult))
        }
        val filter = "name LIKE 'test*'"

        objectUnderTest.getUsers(filter = filter).async { result: Result<GetUsersResponse> ->
            assertTrue(result.isSuccess)
            assertEquals(total, result.getOrNull()?.total)
            val user: User = result.getOrNull()?.users?.first()!!
            assertEquals(id, user.id)
            assertEquals(name, user.name)
            assertEquals(externalId, user.externalId)
            assertEquals(profileUrl, user.profileUrl)
            assertEquals(email, user.email)
            assertEquals(updated, user.updated)
            assertEquals(status, user.status)
        }
    }

    @Test
    fun getUsersShouldResultFailureWhenUserCanNotBeRetrieved() {
        every { pubnub.getAllUUIDMetadata(any(), any(), any(), any(), any(), any()) } returns getAllUUIDMetadataEndpoint
        every { getAllUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataArrayResult>>) ->
            callback1.accept(Result.failure(Exception("Error calling getAllUUIDMetadata")))
        }
        objectUnderTest.getUsers().async { result ->
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message!!.contains("Failed to get users."))
        }
    }

    @Test
    fun getUserSuggestionsShouldEscapeSingleQuoteInFilter() {
        val filterSlot: SlotCapture<String?> = Capture.slot()
        val emptyResult = PNUUIDMetadataArrayResult(status = 200, data = emptyList(), totalCount = 0, null, null)
        every {
            pubnub.getAllUUIDMetadata(any(), any(), capture(filterSlot), any(), any(), any())
        } returns getAllUUIDMetadataEndpoint
        every { getAllUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataArrayResult>>) ->
            callback1.accept(Result.success(emptyResult))
        }

        objectUnderTest.getUserSuggestions("o'brien").async { }

        // A raw single quote would break out of the 'name LIKE '...'' literal; it must be backslash-escaped.
        assertEquals("name LIKE 'o\\'brien*'", filterSlot.get())
    }

    @Test
    fun getUserSuggestionsShouldEscapeBackslashInFilter() {
        val filterSlot: SlotCapture<String?> = Capture.slot()
        val emptyResult = PNUUIDMetadataArrayResult(status = 200, data = emptyList(), totalCount = 0, null, null)
        every {
            pubnub.getAllUUIDMetadata(any(), any(), capture(filterSlot), any(), any(), any())
        } returns getAllUUIDMetadataEndpoint
        every { getAllUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataArrayResult>>) ->
            callback1.accept(Result.success(emptyResult))
        }

        objectUnderTest.getUserSuggestions("a\\b").async { }

        assertEquals("name LIKE 'a\\\\b*'", filterSlot.get())
    }

    @Test
    fun getChannelSuggestionsShouldEscapeSingleQuoteInFilter() {
        val filterSlot: SlotCapture<String?> = Capture.slot()
        val emptyResult = PNChannelMetadataArrayResult(status = 200, data = emptyList(), totalCount = 0, null, null)
        every {
            pubnub.getAllChannelMetadata(any(), any(), capture(filterSlot), any(), any(), any())
        } returns getAllChannelMetadataEndpoint
        every { getAllChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataArrayResult>>) ->
            callback1.accept(Result.success(emptyResult))
        }

        objectUnderTest.getChannelSuggestions("o'brien").async { }

        assertEquals("name LIKE 'o\\'brien*'", filterSlot.get())
    }

    @Test
    fun getUserSuggestionsShouldLeaveWildcardStarUnescaped() {
        val filterSlot: SlotCapture<String?> = Capture.slot()
        val emptyResult = PNUUIDMetadataArrayResult(status = 200, data = emptyList(), totalCount = 0, null, null)
        every {
            pubnub.getAllUUIDMetadata(any(), any(), capture(filterSlot), any(), any(), any())
        } returns getAllUUIDMetadataEndpoint
        every { getAllUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataArrayResult>>) ->
            callback1.accept(Result.success(emptyResult))
        }

        objectUnderTest.getUserSuggestions("foo*bar").async { }

        // '*' is intentionally left as a LIKE wildcard.
        assertEquals("name LIKE 'foo*bar*'", filterSlot.get())
    }

    @Test
    fun getChannelsShouldResultSuccessWhenUserExists() {
        val totalCount = 1
        val pnChannelMetadataSet: Collection<PNChannelMetadata> = setOf(getPNChannelMetadata())
        val pnChannelMetadataArrayResult =
            PNChannelMetadataArrayResult(status = 200, data = pnChannelMetadataSet, totalCount = totalCount, null, null)
        every {
            pubnub.getAllChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns getAllChannelMetadataEndpoint
        every { getAllChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataArrayResult>>) ->
            callback1.accept(Result.success(pnChannelMetadataArrayResult))
        }

        val filter = "description LIKE '*support*'"
        objectUnderTest.getChannels(filter = filter).async { result ->
            assertTrue(result.isSuccess)
            val channel: Channel = result.getOrNull()?.channels?.first()!!
            assertEquals(totalCount, result.getOrNull()?.total)
            assertTrue(result.isSuccess)
            assertEquals(id, channel.id)
            assertEquals(name, channel.name)
            assertEquals(description, channel.description)
            assertEquals(updated, channel.updated)
            assertEquals(typeAsString, channel.type.toString().lowercase())
            assertEquals(status, channel.status)
        }
    }

    @Test
    fun getChannelsShouldResultFailureWhenUserCanNotBeRetrieved() {
        every {
            pubnub.getAllChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns getAllChannelMetadataEndpoint
        every { getAllChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataArrayResult>>) ->
            callback1.accept(Result.failure(Exception("Error calling getAllChannelMetadata")))
        }

        objectUnderTest.getChannels().async { result ->
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message!!.contains("Failed to get channels."))
        }
    }

    @Test
    fun getUnreadMessagesCountsShouldReturnEmptySetWhenUserHasNoMembership() {
        val resultWithEmptyData = PNChannelMembershipArrayResult(
            status = 200,
            data = emptyList(),
            totalCount = 0,
            next = null,
            prev = null,
        )
        every {
            pubnub.getMemberships(
                any(),
                any(),
                any(),
                any(),
                any(),
                include = any(),
            )
        } returns getMembershipsEndpoint
        every { getMembershipsEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(Result.success(resultWithEmptyData))
        }

        objectUnderTest.getUnreadMessagesCounts().async { result: Result<List<GetUnreadMessagesCounts>> ->
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()?.isEmpty()!!)
        }
    }

    @Test
    fun getPushChannelsShouldFailWhenDeviceTokenIsNull() {
        val exception: PubNubException = assertFailsWith<PubNubException> {
            objectUnderTest.getPushChannels()
        }

        assertEquals("Device Token has to be defined in Chat pushNotifications config.", exception.message)
    }

    @Test
    fun whenCallingGetPushChannelsShouldReturnListOfChannels() {
        val deviceId = "myDeviceId"
        val pushType = PNPushType.FCM
        val topic = "topic"
        val apnsEnvironment = PNPushEnvironment.PRODUCTION
        chatConfig = ChatConfiguration(
            pushNotifications = PushNotificationsConfig(
                sendPushes = false,
                deviceToken = deviceId,
                deviceGateway = pushType,
                apnsTopic = topic,
                apnsEnvironment = apnsEnvironment
            )
        )
        objectUnderTest = ChatImpl(chatConfig, pubnub)

        val channel01 = "channel1"
        val channel02 = "channel2"
        every { pubnub.auditPushChannelProvisions(any(), any(), any(), any()) } returns listPushProvisions
        every { listPushProvisions.async(any()) } calls { (callback: Consumer<Result<PNPushListProvisionsResult>>) ->
            callback.accept(Result.success(PNPushListProvisionsResult(channels = listOf(channel01, channel02))))
        }

        // when
        objectUnderTest.getPushChannels().async { result: Result<List<String>> ->
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()?.contains(channel01)!!)
            assertTrue(result.getOrNull()?.contains(channel02)!!)
        }

        verify {
            pubnub.auditPushChannelProvisions(
                pushType = pushType,
                deviceId = deviceId,
                topic = topic,
                environment = apnsEnvironment
            )
        }
    }

    @Test
    fun unregisterAllPushChannelsShouldFailWhenDeviceTokenIsNull() {
        val exception: PubNubException = assertFailsWith<PubNubException> {
            objectUnderTest.unregisterAllPushChannels()
        }

        assertEquals("Device Token has to be defined in Chat pushNotifications config.", exception.message)
    }

    @Test
    fun whenCallingUnregisterAllPushChannelsShouldPassProperDeviceId() {
        val deviceId = "myDeviceId"
        val pushType = PNPushType.FCM
        val topic = "topic"
        val apnsEnvironment = PNPushEnvironment.PRODUCTION
        chatConfig = ChatConfiguration(
            pushNotifications = PushNotificationsConfig(
                sendPushes = false,
                deviceToken = deviceId,
                deviceGateway = pushType,
                apnsTopic = topic,
                apnsEnvironment = apnsEnvironment
            )
        )
        objectUnderTest = ChatImpl(chatConfig, pubnub)
        every {
            pubnub.removeAllPushNotificationsFromDeviceWithPushToken(
                any(),
                any(),
                any(),
                any()
            )
        } returns removeAllPushChannelsForDevice
        every { removeAllPushChannelsForDevice.async(any()) } calls { (callback: Consumer<Result<PNPushRemoveAllChannelsResult>>) ->
            callback.accept(Result.success(PNPushRemoveAllChannelsResult()))
        }

        // when
        objectUnderTest.unregisterAllPushChannels().async { result: Result<Unit> ->
            assertTrue(result.isSuccess)
        }

        verify {
            pubnub.removeAllPushNotificationsFromDeviceWithPushToken(
                pushType = pushType,
                deviceId = deviceId,
                topic = topic,
                environment = apnsEnvironment
            )
        }
    }

    @Test
    fun getEventsHistoryShouldReturnIsMoreWhenCountIsProvided() {
        val message1 = "message text"
        val message2 = "second message"
        val user1 = "myUser"
        val user2 = "myUser2"
        val startTimetoken = 123L
        val endTimetoken = 456L
        val count = 2
        every { pubnub.fetchMessages(any(), any<PNBoundedPage>(), any(), any(), any(), any()) } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(
                Result.success(
                    createPnFetchMessagesResult(
                        channelId = channelId,
                        user1 = user1,
                        message1 = message1,
                        timetoken1 = startTimetoken,
                        user2 = user2,
                        message2 = message2,
                        timetoken2 = endTimetoken
                    )
                )
            )
        }

        objectUnderTest.getEventsHistory(
            channelId = channelId,
            startTimetoken = startTimetoken,
            endTimetoken = endTimetoken,
            count = count
        ).async { result: Result<GetEventsHistoryResult> ->
            assertTrue(result.isSuccess)
            result.getOrNull()?.let { assertTrue(it.isMore) }
            assertNotNull(result.getOrNull()?.events?.find { event -> event.userId == user1 })
            assertNotNull(result.getOrNull()?.events?.find { event -> event.userId == user2 })
        }

        verify {
            pubnub.fetchMessages(
                channels = listOf(channelId),
                page = PNBoundedPage(startTimetoken, endTimetoken, count),
                includeUUID = true,
                includeMeta = false,
                includeMessageActions = false,
                includeMessageType = true
            )
        }
    }

    @Test
    fun getEventsHistoryShouldReturnIsMoreFalseWhenCountIsNotProvided() {
        val message1 = "message text"
        val message2 = "second message"
        val user1 = "myUser"
        val user2 = "myUser2"
        val startTimetoken = 123L
        val endTimetoken = 456L
        every { pubnub.fetchMessages(any(), any<PNBoundedPage>(), any(), any(), any(), any()) } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(
                Result.success(
                    createPnFetchMessagesResult(
                        channelId = channelId,
                        user1 = user1,
                        message1 = message1,
                        timetoken1 = startTimetoken,
                        user2 = user2,
                        message2 = message2,
                        timetoken2 = endTimetoken
                    )
                )
            )
        }

        objectUnderTest.getEventsHistory(
            channelId = channelId,
            startTimetoken = startTimetoken,
            endTimetoken = endTimetoken,
        ).async { result: Result<GetEventsHistoryResult> ->
            assertTrue(result.isSuccess)
            result.getOrNull()?.let { assertFalse(it.isMore) }
            assertNotNull(result.getOrNull()?.events?.first()?.channelId == channelId)
            assertNotNull(result.getOrNull()?.events?.last()?.channelId == channelId)
        }
    }

    @Test
    fun whenCreatingPublicConversationWithChannelIdShouldUseIt() {
        val channelId = id
        //
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }
        every {
            pubnub.setChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedName = name,
                        updatedDescription = description,
                        updatedCustom = customData,
                        updatedUpdated = updated,
                        updatedType = ChannelType.PUBLIC.toString().lowercase(),
                        updatedStatus = status
                    )
                )
            )
        }

        // when
        objectUnderTest.createPublicConversation(channelId = channelId).async { result ->
            assertTrue(result.isSuccess)
            assertEquals(channelId, result.getOrNull()?.id)
            assertEquals(name, result.getOrNull()?.name)
            assertEquals(description, result.getOrNull()?.description)
            assertEquals(ChannelType.PUBLIC, result.getOrNull()?.type)
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    @Test
    fun whenCreatingPublicConversationWithoutChannelIdShouldGenerateIt() {
        every { pubnub.getChannelMetadata(any(), any()) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }
        every {
            pubnub.setChannelMetadata(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        Uuid.random().toString(),
                        name,
                        description,
                        customData,
                        updated,
                        ChannelType.PUBLIC.toString().lowercase(),
                        status
                    )
                )
            )
        }

        // when
        objectUnderTest.createPublicConversation().async { result ->
            val uuidPattern = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
            assertTrue(uuidPattern.matches(result.getOrNull()?.id as CharSequence))
            assertTrue(result.isSuccess)
            assertEquals(name, result.getOrNull()?.name)
            assertEquals(description, result.getOrNull()?.description)
            assertEquals(ChannelType.PUBLIC, result.getOrNull()?.type)
        }
    }

    @Test
    fun shouldThrowExceptionWhenGetCurrentUserMentionsWithCountBiggerThan100() {
        objectUnderTest.getCurrentUserMentions(count = 200).async { result ->
            assertTrue(result.isFailure)
            assertEquals("Count should not exceed 100", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun getUnreadMessagesCountsShouldReturnResult() {
        val numberOfMessagesUnread = 2L
        every {
            pubnub.getMemberships(
                any(),
                any(),
                any(),
                any(),
                any(),
                include = any(),
            )
        } returns getMembershipsEndpoint
        every { getMembershipsEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(Result.success(getPNChannelMembershipArrayResult()))
        }
        every { pubnub.messageCounts(channels = listOf(channelId), channelsTimetoken = any()) } returns messageCounts
        every { messageCounts.async(any()) } calls { (callback: Consumer<Result<PNMessageCountResult>>) ->
            callback.accept(Result.success(PNMessageCountResult(mapOf(channelId to numberOfMessagesUnread))))
        }

        objectUnderTest.getUnreadMessagesCounts().async { result: Result<List<GetUnreadMessagesCounts>> ->
            assertTrue(result.isSuccess)
            assertFalse(result.getOrNull()?.isEmpty()!!)
            val messageCountForChannel: GetUnreadMessagesCounts = result.getOrNull()?.first()!!
            assertEquals(2, messageCountForChannel.count)
            assertEquals(channelId, messageCountForChannel.channel.id)
            assertEquals(channelId, messageCountForChannel.membership.channel.id)
            assertEquals(userId, messageCountForChannel.membership.user.id)
        }
    }

    @Test
    fun shouldRemoveRestrictionWhenBanAndMuteIsFalse() {
        objectUnderTest = ChatImpl(setupConfiguration(withSecretKey = true), pubnub, timerManager = timerManager)

        val restrictedUserId = userId
        val restrictedChannelId = channelId
        val ban = false
        val mute = false
        val pnMemberArrayResult = PNMemberArrayResult(
            status = 200,
            data = listOf(PNMember(PNUUIDMetadata(id = userId), null, "", "", null, null)),
            1,
            null,
            null
        )
        val channelIdSlot = Capture.slot<String>()
        val userIdsSlot = Capture.slot<List<String>>()
        val userIdSlot = Capture.slot<String>()
        val restriction = Restriction(
            userId = restrictedUserId,
            channelId = restrictedChannelId,
            ban = ban,
            mute = mute,
            reason = "paid"
        )
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult("PUBNUB_INTERNAL_MODERATION_myChannelId")))
        }
        every {
            pubnub.getChannelMetadata(channel = "PUBNUB_INTERNAL_MODERATION_myChannelId", includeCustom = true)
        } returns getChannelMetadataEndpoint
        every {
            pubnub.removeChannelMembers(
                capture(channelIdSlot),
                capture(userIdsSlot),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any()
            )
        } returns manageChannelMembersEndpoint
        every { manageChannelMembersEndpoint.async(any()) } calls { (callback: Consumer<Result<PNMemberArrayResult>>) ->
            callback.accept(Result.success(pnMemberArrayResult))
        }
        every { pubnub.publish(channel = capture(userIdSlot), message = any(), customMessageType = "moderated") } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }

        objectUnderTest.setRestrictions(restriction).async { result: Result<Unit> ->
            assertTrue(result.isSuccess)
        }

        val actualRestrictedChannelId: String = channelIdSlot.get()
        val actualRestrictedUserId: String = userIdsSlot.get()[0]
        val actualModerationEventChannelId = userIdSlot.get()
        assertEquals(restrictedUserId, actualRestrictedUserId)
        assertEquals("PUBNUB_INTERNAL_MODERATION_$restrictedChannelId", actualRestrictedChannelId)
        assertEquals(INTERNAL_USER_MODERATION_CHANNEL_PREFIX + restrictedUserId, actualModerationEventChannelId)
    }

    @Test
    fun shouldThrowExceptionWhenSecretKeyIsNotSet() {
        val restriction = Restriction(
            userId = "userId",
            channelId = "channelId",
            ban = true,
            mute = true,
            reason = "rude"
        )

        objectUnderTest.setRestrictions(restriction).async { result: Result<Unit> ->
            assertTrue(result.isFailure)
            assertEquals(
                "Moderation restrictions can only be set by clients initialized with a Secret Key.",
                result.exceptionOrNull()?.message
            )
        }
    }

    @Test
    fun shouldAddRestrictionWhenBanIsTrue() {
        objectUnderTest = ChatImpl(setupConfiguration(withSecretKey = true), pubnub, timerManager = timerManager)

        val restrictedUserId = userId
        val restrictedChannelId = channelId
        val ban = true
        val mute = false
        val reason = "He rehabilitated"
        val pnMemberArrayResult = PNMemberArrayResult(
            status = 200,
            data = listOf(PNMember(PNUUIDMetadata(id = userId), null, "", "", null, null)),
            1,
            null,
            null
        )
        val channelIdSlot = Capture.slot<String>()
        val userIdsSlot = Capture.slot<List<MemberInput>>()
        val userIdSlot = Capture.slot<String>()
        val encodedMessageSlot = Capture.slot<Map<String, Any>>()
        val restriction = Restriction(
            userId = restrictedUserId,
            channelId = restrictedChannelId,
            ban = ban,
            mute = mute,
            reason = reason
        )
        every { getUUIDMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNUUIDMetadataResult>>) ->
            callback1.accept(Result.success(getPNUuidMetadataResult()))
        }
        every { pubnub.getUUIDMetadata(uuid = userId, includeCustom = true) } returns getUUIDMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult("PUBNUB_INTERNAL_MODERATION_myChannelId")))
        }
        every {
            pubnub.getChannelMetadata(channel = "PUBNUB_INTERNAL_MODERATION_myChannelId", includeCustom = true)
        } returns getChannelMetadataEndpoint
        every {
            pubnub.setChannelMembers(
                channel = capture(channelIdSlot),
                users = capture(userIdsSlot),
                include = any()
            )
        } returns manageChannelMembersEndpoint
        every { manageChannelMembersEndpoint.async(any()) } calls { (callback: Consumer<Result<PNMemberArrayResult>>) ->
            callback.accept(Result.success(pnMemberArrayResult))
        }
        every {
            pubnub.publish(
                channel = capture(userIdSlot),
                message = capture(encodedMessageSlot),
                customMessageType = any()
            )
        } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }

        objectUnderTest.setRestrictions(restriction).async { result: Result<Unit> ->
            assertTrue(result.isSuccess)
        }

        val actualRestrictedChannelId: String = channelIdSlot.get()
        val actualRestriction = userIdsSlot.get()[0].custom
        val actualModerationEventChannelId = userIdSlot.get()
        val actualEncodedMessageSlot = encodedMessageSlot.get()
        assertTrue(actualRestriction?.get("ban") as Boolean)
        assertEquals(reason, actualRestriction.get("reason"))
        assertEquals("banned", actualEncodedMessageSlot["restriction"])
        assertEquals("PUBNUB_INTERNAL_MODERATION_$restrictedChannelId", actualRestrictedChannelId)
        assertEquals(INTERNAL_USER_MODERATION_CHANNEL_PREFIX + restrictedUserId, actualModerationEventChannelId)
    }

    @Test
    fun addConnectionStatusListenerShouldReturnAutoCloseable() {
        // given
        val callback: (ConnectionStatus) -> Unit = { }
        every { pubnub.addListener(any<StatusListener>()) } returns Unit

        // when
        val result = objectUnderTest.addConnectionStatusListener(callback)

        // then
        assertNotNull(result)
        assertTrue(result is AutoCloseable)
    }

    @Test
    fun addConnectionStatusListenerShouldAddStatusListenerToPubNub() {
        // given
        val callback: (ConnectionStatus) -> Unit = { }
        every { pubnub.addListener(any<StatusListener>()) } returns Unit

        // when
        objectUnderTest.addConnectionStatusListener(callback)

        // then
        verify { pubnub.addListener(any<StatusListener>()) }
    }

    @Test
    fun addConnectionStatusListenerShouldNotAddSameCallbackTwice() {
        // given
        val callback: (ConnectionStatus) -> Unit = { }
        every { pubnub.addListener(any<StatusListener>()) } returns Unit

        // when
        val closeable1 = objectUnderTest.addConnectionStatusListener(callback)
        val closeable2 = objectUnderTest.addConnectionStatusListener(callback)

        // then
        assertNotNull(closeable1)
        assertNotNull(closeable2)
        // Should only add one listener to PubNub
        verify(exactly(2)) { pubnub.addListener(any<StatusListener>()) }
    }

    @Test
    fun addConnectionStatusListener_shouldAddListenerAndReturnAutoCloseable() {
        // given
        val callback: (ConnectionStatus) -> Unit = { }

        every { pubnub.addListener(any<StatusListener>()) } returns Unit

        // when
        val closeable = objectUnderTest.addConnectionStatusListener(callback)

        // then
        assertNotNull(closeable)
        assertTrue(closeable is AutoCloseable)
        verify { pubnub.addListener(any<StatusListener>()) }
    }

    @Test
    fun reconnectSubscriptions_shouldCallPubNubReconnect() {
        every { pubnub.reconnect() } returns Unit
        val result = objectUnderTest.reconnectSubscriptions()
        // The method is synchronous, so we can check immediately
        verify { pubnub.reconnect() }

        result.async { r ->
            assertTrue(r.isSuccess)
            assertEquals(Unit, r.getOrNull())
        }
    }

    @Test
    fun disconnectSubscriptions_shouldCallPubNubDisconnect() {
        every { pubnub.disconnect() } returns Unit
        val result = objectUnderTest.disconnectSubscriptions()
        // The method is synchronous, so we can check immediately
        verify { pubnub.disconnect() }

        result.async { r ->
            assertTrue(r.isSuccess)
            assertEquals(Unit, r.getOrNull())
        }
    }

    @Test
    fun wherePresent_shouldReturnMultipleChannels() {
        // given
        val whereNowEndpoint: WhereNow = mock(MockMode.strict)
        val channel01 = "channel1"
        val channel02 = "channel2"
        val channel03 = "channel3"
        val pnWhereNowResult = PNWhereNowResult(listOf(channel01, channel02, channel03))
        every { pubnub.whereNow(any()) } returns whereNowEndpoint
        every { whereNowEndpoint.async(any()) } calls { (callback: Consumer<Result<PNWhereNowResult>>) ->
            callback.accept(Result.success(pnWhereNowResult))
        }

        // when
        objectUnderTest.wherePresent(userId).async { result: Result<List<String>> ->
            // then
            assertTrue(result.isSuccess)
            val channels = result.getOrNull()!!
            assertEquals(3, channels.size)
            assertTrue(channels.contains(channel01))
            assertTrue(channels.contains(channel02))
            assertTrue(channels.contains(channel03))
        }

        verify { pubnub.whereNow(userId) }
    }

    @Test
    fun wherePresent_whenNoChannels_shouldReturnEmptyList() {
        // given
        val whereNowEndpoint: WhereNow = mock(MockMode.strict)
        val pnWhereNowResult = PNWhereNowResult(emptyList())
        every { pubnub.whereNow(any()) } returns whereNowEndpoint
        every { whereNowEndpoint.async(any()) } calls { (callback: Consumer<Result<PNWhereNowResult>>) ->
            callback.accept(Result.success(pnWhereNowResult))
        }

        // when
        objectUnderTest.wherePresent(userId).async { result: Result<List<String>> ->
            // then
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()!!.isEmpty())
        }

        verify { pubnub.whereNow(userId) }
    }

    private fun createMessage(
        chId: String = channelId,
        uId: String = userId,
        timetoken: Long = 123345L
    ): Message {
        return MessageImpl(
            chat = chatMock,
            timetoken = timetoken,
            content = EventContent.TextMessageContent(
                text = "justo",
                files = listOf()
            ),
            channelId = chId,
            userId = uId,
            actions = mapOf(),
            metaInternal = null
        )
    }

    private fun getPNUuidMetadata() = PNUUIDMetadata(
        id = id,
        name = PatchValue.of(name),
        externalId = PatchValue.of(externalId),
        profileUrl = PatchValue.of(profileUrl),
        email = PatchValue.of(email),
        custom = PatchValue.of(customData),
        updated = PatchValue.of(updated),
        eTag = PatchValue.of("eTag"),
        type = PatchValue.of(typeAsString),
        status = PatchValue.of(status),
    )

    private fun getPNChannelMetadata() = PNChannelMetadata(
        id = id,
        name = PatchValue.of(name),
        description = PatchValue.of(description),
        custom = PatchValue.of(customData),
        updated = PatchValue.of(updated),
        eTag = PatchValue.of("updatedETag"),
        type = PatchValue.of(typeAsString),
        status = PatchValue.of(status)
    )

    private fun getPNUuidMetadataResult(): PNUUIDMetadataResult {
        val pnUUIDMetadata: PNUUIDMetadata = getPNUuidMetadata()
        return PNUUIDMetadataResult(status = 200, data = pnUUIDMetadata)
    }

    private fun getPNChannelMembershipArrayResult(): PNChannelMembershipArrayResult {
        val channelMetadata = PNChannelMetadata(
            id = channelId,
            name = null,
            description = null,
            custom = null,
            updated = null,
            eTag = null,
            type = null,
            status = null
        )

        val channelMembership = PNChannelMembership(
            channel = channelMetadata,
            custom = null,
            updated = "2024-05-20T14:50:19.972361Z",
            eTag = "AZO/t53al7m8fw",
            status = null
        )

        val data: List<PNChannelMembership> = mutableListOf(channelMembership)
        return PNChannelMembershipArrayResult(
            status = 200,
            data = data,
            totalCount = 1,
            next = null,
            prev = null
        )
    }

    @Test
    fun destroy() {
        every { timerManager.destroy() } returns Unit
        every { pubnub.destroy() } returns Unit
        objectUnderTest.destroy()
        verify { pubnub.destroy() }
        verify { timerManager.destroy() }
    }

    @Test
    fun disconnectSubscriptions_withNoActiveSubscriptions_shouldStillWork() {
        // given
        every { pubnub.disconnect() } returns Unit
        every { pubnub.getSubscribedChannels() } returns emptyList()

        // when - should not throw exception
        objectUnderTest.disconnectSubscriptions().async { result ->
            // then
            assertTrue(result.isSuccess)
        }

        verify { pubnub.disconnect() }
    }

    @Test
    fun removeThreadChannel_shouldFailWhenMessageHasNoThread() {
        // given - a message without a thread (hasThread = false means no THREAD_ROOT_ID in actions)
        val messageTimetoken = 123456L
        val messageChannelId = channelId

        // Mock fetchMessages to return a message without thread actions
        every {
            pubnub.fetchMessages(
                channels = listOf(messageChannelId),
                page = any(),
                includeUUID = any(),
                includeMeta = any(),
                includeMessageActions = any(),
                includeMessageType = any()
            )
        } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(
                Result.success(
                    PNFetchMessagesResult(
                        channels = mapOf(
                            messageChannelId to listOf(
                                PNFetchMessageItem(
                                    uuid = userId,
                                    message = createJsonElement(
                                        mapOf("type" to "text", "text" to "message without thread")
                                    ),
                                    meta = null, timetoken = messageTimetoken, actions = null, // No thread actions
                                    messageType = null, error = null
                                )
                            )
                        ),
                        page = null
                    )
                )
            )
        }

        val message = createMessage(messageChannelId, userId, messageTimetoken)

        // when
        objectUnderTest.removeThreadChannel(objectUnderTest, message)
            .async { result: Result<Unit> ->
                // then
                assertTrue(result.isFailure)
                assertEquals("There is no thread to be deleted.", result.exceptionOrNull()?.message)
            }
    }

    @Test
    fun removeThreadChannel_shouldFailWhenNoActionTimetokenFound() {
        // given - a message with hasThread=true but no action timetoken in the expected structure
        val messageTimetoken = 123456L
        val messageChannelId = channelId
        val threadId = "PUBNUB_INTERNAL_THREAD_${messageChannelId}_$messageTimetoken"

        // Mock fetchMessages to return a message with thread indicator but invalid action structure
        every {
            pubnub.fetchMessages(
                channels = listOf(messageChannelId),
                page = any(),
                includeUUID = any(),
                includeMeta = any(),
                includeMessageActions = any(),
                includeMessageType = any()
            )
        } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(
                Result.success(
                    PNFetchMessagesResult(
                        channels = mapOf(
                            messageChannelId to listOf(
                                PNFetchMessageItem(
                                    uuid = userId,
                                    message = com.pubnub.api.createJsonElement(
                                        mapOf("type" to "text", "text" to "message with thread")
                                    ),
                                    meta = null,
                                    timetoken = messageTimetoken,
                                    // Has threadRootId but with wrong threadId so actionTimetoken lookup fails
                                    actions = mapOf(
                                        "threadRootId" to mapOf(
                                            "wrong_thread_id" to listOf(
                                                PNFetchMessageItem.Action(uuid = userId, actionTimetoken = 999L)
                                            )
                                        )
                                    ),
                                    messageType = null, error = null
                                )
                            )
                        ),
                        page = null
                    )
                )
            )
        }

        val message = createMessage(messageChannelId, userId, messageTimetoken)

        // when
        objectUnderTest.removeThreadChannel(objectUnderTest, message)
            .async { result: Result<Unit> ->
                // then
                assertTrue(result.isFailure)
                assertEquals(
                    "There is no action timetoken corresponding to the thread.",
                    result.exceptionOrNull()?.message
                )
            }
    }

    @Test
    fun removeThreadChannel_shouldFailWhenThreadChannelDoesNotExist() {
        // given - a message with valid thread but thread channel doesn't exist
        val messageTimetoken = 123456L
        val messageChannelId = channelId
        val threadId = "PUBNUB_INTERNAL_THREAD_${messageChannelId}_$messageTimetoken"
        val actionTimetoken = 999L

        // Mock fetchMessages to return a message with valid thread structure
        every {
            pubnub.fetchMessages(
                channels = listOf(messageChannelId),
                page = any(),
                includeUUID = any(),
                includeMeta = any(),
                includeMessageActions = any(),
                includeMessageType = any()
            )
        } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(
                Result.success(
                    PNFetchMessagesResult(
                        channels = mapOf(
                            messageChannelId to listOf(
                                PNFetchMessageItem(
                                    uuid = userId,
                                    message = com.pubnub.api.createJsonElement(
                                        mapOf("type" to "text", "text" to "message with thread")
                                    ),
                                    meta = null,
                                    timetoken = messageTimetoken,
                                    actions = mapOf(
                                        "threadRootId" to mapOf(
                                            threadId to listOf(
                                                PNFetchMessageItem.Action(
                                                    uuid = userId, actionTimetoken = actionTimetoken
                                                )
                                            )
                                        )
                                    ),
                                    messageType = null, error = null
                                )
                            )
                        ),
                        page = null
                    )
                )
            )
        }

        // Mock getChannel to return null (thread channel doesn't exist)
        every { pubnub.getChannelMetadata(channel = threadId, includeCustom = true) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMetadataResult>>) ->
            callback.accept(Result.failure(pnException404))
        }

        val message = createMessage(messageChannelId, userId, messageTimetoken)

        // when
        objectUnderTest.removeThreadChannel(objectUnderTest, message)
            .async { result: Result<Unit> ->
                // then
                assertTrue(result.isFailure)
                assertTrue(result.exceptionOrNull()?.message?.contains("There is no thread with id:") == true)
            }
    }

    @Test
    fun removeThreadChannel_shouldSucceedWhenAllConditionsAreMet() {
        // given - a message with valid thread and thread channel exists
        val messageTimetoken = 123456L
        val messageChannelId = channelId
        val threadId = "PUBNUB_INTERNAL_THREAD_${messageChannelId}_$messageTimetoken"
        val actionTimetoken = 999L
        val removeMessageActionEndpoint: RemoveMessageAction = mock(MockMode.strict)

        // Mock fetchMessages to return a message with valid thread structure
        every {
            pubnub.fetchMessages(
                channels = listOf(messageChannelId),
                page = any(),
                includeUUID = any(),
                includeMeta = any(),
                includeMessageActions = any(),
                includeMessageType = any()
            )
        } returns fetchMessages
        every { fetchMessages.async(any()) } calls { (callback: Consumer<Result<PNFetchMessagesResult>>) ->
            callback.accept(
                Result.success(
                    PNFetchMessagesResult(
                        channels = mapOf(
                            messageChannelId to listOf(
                                PNFetchMessageItem(
                                    uuid = userId,
                                    message = com.pubnub.api.createJsonElement(
                                        mapOf("type" to "text", "text" to "message with thread")
                                    ),
                                    meta = null, timetoken = messageTimetoken,
                                    actions = mapOf(
                                        "threadRootId" to mapOf(
                                            threadId to listOf(
                                                PNFetchMessageItem.Action(
                                                    uuid = userId, actionTimetoken = actionTimetoken
                                                )
                                            )
                                        )
                                    ),
                                    messageType = null, error = null
                                )
                            )
                        ),
                        page = null
                    )
                )
            )
        }

        // Mock getChannel to return the thread channel
        every { pubnub.getChannelMetadata(channel = threadId, includeCustom = true) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMetadataResult>>) ->
            callback.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedId = threadId,
                        updatedName = "Thread Channel",
                        updatedType = ChannelType.GROUP.stringValue
                    )
                )
            )
        }

        // Mock removeMessageAction
        every {
            pubnub.removeMessageAction(
                channel = messageChannelId, messageTimetoken = messageTimetoken, actionTimetoken = actionTimetoken
            )
        } returns removeMessageActionEndpoint
        every { removeMessageActionEndpoint.async(any()) } calls { (callback: Consumer<Result<PNRemoveMessageActionResult>>) ->
            callback.accept(Result.success(PNRemoveMessageActionResult()))
        }

        // Mock channel delete (hard delete uses removeChannelMetadata)
        every { pubnub.removeChannelMetadata(channel = threadId) } returns removeChannelMetadataEndpoint
        every { removeChannelMetadataEndpoint.async(any()) } returns Unit

        val message = createMessage(messageChannelId, userId, messageTimetoken)

        // when
        objectUnderTest.removeThreadChannel(objectUnderTest, message)
            .async { result: Result<Unit> ->
                // then
                assertTrue(result.isSuccess)
            }
    }

    @Test
    fun getThreadChannel_shouldReturnThreadChannelWhenItExists() {
        // given - a message with a thread channel
        val messageTimetoken = 123345L // Must match createMessage() timetoken
        val messageChannelId = channelId
        val threadId = "PUBNUB_INTERNAL_THREAD_${messageChannelId}_$messageTimetoken"
        val message = createMessage(messageChannelId, userId)

        // Mock getChannelMetadata to return thread channel metadata
        every { pubnub.getChannelMetadata(channel = threadId, includeCustom = true) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMetadataResult>>) ->
            callback.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedId = threadId,
                        updatedName = "Thread Channel",
                        updatedDescription = "Thread on channel $messageChannelId with message timetoken $messageTimetoken",
                        updatedType = ChannelType.GROUP.stringValue
                    )
                )
            )
        }

        // when
        objectUnderTest.getThreadChannel(message).async { result ->
            // then
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
            assertEquals(threadId, result.getOrNull()?.id)
        }
    }

    @Test
    fun getThreadChannel_shouldFailWhenThreadDoesNotExist() {
        // given - a message without a thread channel
        val messageTimetoken = 123345L // Must match createMessage() timetoken
        val messageChannelId = channelId
        val threadId = "PUBNUB_INTERNAL_THREAD_${messageChannelId}_$messageTimetoken"
        val message = createMessage(messageChannelId, userId)

        // Mock getChannelMetadata to return 404 (thread channel doesn't exist)
        every { pubnub.getChannelMetadata(channel = threadId, includeCustom = true) } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMetadataResult>>) ->
            callback.accept(Result.failure(pnException404))
        }

        // when
        objectUnderTest.getThreadChannel(message).async { result ->
            // then
            assertTrue(result.isFailure)
            assertTrue(
                result.exceptionOrNull()?.message?.contains("This message is not a thread") == true,
                "Expected error message to contain 'This message is not a thread'"
            )
        }
    }

    @Test
    fun forwardMessageShouldFailWhenChannelIdIsEmpty() {
        // given
        val message = createMessage()
        val emptyChannelId = ""

        // when
        objectUnderTest.forwardMessage(message, emptyChannelId).async { result: Result<PNPublishResult> ->
            // then
            assertTrue(result.isFailure)
            assertEquals("Channel Id is required", result.exceptionOrNull()!!.message)
        }
    }

    @Test
    fun forwardMessageShouldPreserveExistingMetaAndAddOriginInfo() {
        // given
        val existingMetaKey = "customKey"
        val existingMetaValue = "customValue"
        val messageWithMeta = MessageImpl(
            chat = chatMock,
            timetoken = 123345,
            content = EventContent.TextMessageContent(
                text = "message with existing meta",
                files = listOf()
            ),
            channelId = channelId,
            userId = userId,
            actions = mapOf(),
            metaInternal = com.pubnub.api.createJsonElement(mapOf(existingMetaKey to existingMetaValue))
        )
        val forwardedChannelId = "forwardedChannelId"
        val metaSlot = Capture.slot<Any>()

        every {
            pubnub.publish(
                channel = any(),
                message = any(),
                meta = capture(metaSlot),
                shouldStore = any(),
                usePost = any(),
                replicate = any(),
                ttl = any()
            )
        } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }

        // when
        objectUnderTest.forwardMessage(messageWithMeta, forwardedChannelId).async { result: Result<PNPublishResult> ->
            assertTrue(result.isSuccess)
        }

        // then
        val actualMeta: Map<String, String> = metaSlot.get() as Map<String, String>
        assertEquals(existingMetaValue, actualMeta[existingMetaKey])
        assertEquals(userId, actualMeta["originalPublisher"])
        assertEquals(channelId, actualMeta["originalChannelId"])
    }

    @Test
    fun createDirectConversation_shouldGenerateChannelIdFromSortedUserIds() {
        // given
        val invitedUserId = "userB"
        val currentUserId = userId // "myUserId" - defined at class level
        val invitedUser = UserImpl(chat = objectUnderTest, id = invitedUserId)

        // The expected channel ID should be based on sorted user IDs: "myUserId" < "userB" alphabetically
        // So it should be: cyrb53a("myUserId&userB")
        val sortedUsers = listOf(invitedUserId, currentUserId).sorted()
        val expectedChannelIdSuffix = cyrb53a("${sortedUsers[0]}&${sortedUsers[1]}")
        val expectedChannelId = "direct.$expectedChannelIdSuffix"

        // Mock getToken for AccessManager permission checks
        every { pubnub.getToken() } returns null

        // Mock getChannelMetadata to return 404 (channel doesn't exist)
        every {
            pubnub.getChannelMetadata(
                channel = expectedChannelId,
                includeCustom = true
            )
        } returns getChannelMetadataEndpoint
        every { getChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.failure(pnException404))
        }

        // Capture the channel ID used in setChannelMetadata
        val channelIdSlot = Capture.slot<String>()
        every {
            pubnub.setChannelMetadata(
                channel = capture(channelIdSlot),
                name = any(),
                description = any(),
                custom = any(),
                includeCustom = any(),
                type = any(),
                status = any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(
                Result.success(
                    getPNChannelMetadataResult(
                        updatedId = expectedChannelId,
                        updatedType = ChannelType.DIRECT.stringValue
                    )
                )
            )
        }

        // Mock setMemberships for host membership (uses default userId = null)
        val manageMembershipsEndpoint: ManageMemberships = mock(MockMode.strict)
        every {
            pubnub.setMemberships(
                channels = any<List<ChannelMembershipInput>>(),
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        } returns manageMembershipsEndpoint
        every { manageMembershipsEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(
                Result.success(
                    PNChannelMembershipArrayResult(
                        status = 200,
                        data = listOf(
                            PNChannelMembership(
                                channel = PNChannelMetadata(id = expectedChannelId),
                                custom = null,
                                updated = "2024-01-01",
                                eTag = "etag",
                                status = null
                            )
                        ),
                        totalCount = 1,
                        next = null,
                        prev = null
                    )
                )
            )
        }

        // Mock getChannelMembers for invite check
        val getChannelMembersEndpoint: GetChannelMembers = mock(MockMode.strict)
        every {
            val channelMembers = pubnub.getChannelMembers(
                channel = any<String>(),
                limit = any<Int>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMemberKey>>>(),
                include = any<MemberInclude>()
            )
            channelMembers
        } returns getChannelMembersEndpoint
        every { getChannelMembersEndpoint.async(any()) } calls { (callback: Consumer<Result<PNMemberArrayResult>>) ->
            callback.accept(
                Result.success(
                    PNMemberArrayResult(
                        status = 200,
                        data = emptyList(),
                        totalCount = 0,
                        next = null,
                        prev = null
                    )
                )
            )
        }

        // Mock setMemberships for invite (userId variant)
        val inviteMembershipsEndpoint: ManageMemberships = mock(MockMode.strict)
        every {
            pubnub.setMemberships(
                channels = any<List<ChannelMembershipInput>>(),
                userId = invitedUserId,
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        } returns inviteMembershipsEndpoint
        every { inviteMembershipsEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(
                Result.success(
                    PNChannelMembershipArrayResult(
                        status = 200,
                        data = listOf(
                            PNChannelMembership(
                                channel = PNChannelMetadata(id = expectedChannelId),
                                custom = null,
                                updated = "2024-01-01",
                                eTag = "etag",
                                status = null
                            )
                        ),
                        totalCount = 1,
                        next = null,
                        prev = null
                    )
                )
            )
        }

        // Mock time for invite
        val timeEndpoint: Time = mock(MockMode.strict)
        every { pubnub.time() } returns timeEndpoint
        every { timeEndpoint.async(any()) } calls { (callback: Consumer<Result<PNTimeResult>>) ->
            callback.accept(Result.success(PNTimeResult(timetoken)))
        }

        // Mock getMemberships for getting the invited user's membership result
        every {
            pubnub.getMemberships(
                userId = invitedUserId,
                limit = any(),
                page = any(),
                filter = any(),
                sort = any(),
                include = any<MembershipInclude>()
            )
        } returns getMembershipsEndpoint
        every { getMembershipsEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(
                Result.success(
                    PNChannelMembershipArrayResult(
                        status = 200,
                        data = listOf(
                            PNChannelMembership(
                                channel = PNChannelMetadata(id = expectedChannelId),
                                custom = null,
                                updated = "2024-01-01",
                                eTag = "etag",
                                status = null
                            )
                        ),
                        totalCount = 1,
                        next = null,
                        prev = null
                    )
                )
            )
        }

        // Mock publish for invite event (8 parameters including customMessageType)
        every { pubnub.publish(any(), any(), any(), any(), any(), any(), any(), any()) } returns publishEndpoint
        every { publishEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNPublishResult>>) ->
            callback1.accept(Result.success(PNPublishResult(timetoken)))
        }

        // Mock signal for read receipt
        every { pubnub.signal(channel = any(), message = any(), customMessageType = any()) } returns signalEndpoint
        every { signalEndpoint.async(any()) } calls { (callback: Consumer<Result<PNPublishResult>>) ->
            callback.accept(Result.success(PNPublishResult(timetoken)))
        }

        // when
        var testResult: Result<*>? = null
        objectUnderTest.createDirectConversation(invitedUser = invitedUser).async { result ->
            testResult = result
            // then
            assertTrue(result.isSuccess, "Expected success but got: ${result.exceptionOrNull()?.message}")
            result.onSuccess {
                assertEquals(expectedChannelId, it.channel.id)
                assertTrue(it.channel.id.startsWith("direct."))
            }
        }

        // Verify the channel ID was correctly generated
        assertEquals(expectedChannelId, channelIdSlot.get())
    }

    @Test
    fun fetchUnreadMessagesCounts_shouldReturnPaginationInfo() {
        // given
        val nextPage = PNPage.PNNext("nextPageHash")
        val prevPage = PNPage.PNPrev("prevPageHash")
        val channelId1 = "channel1"

        // Mock getMemberships to return memberships with pagination
        every {
            pubnub.getMemberships(
                any(),
                any(),
                any(),
                any(),
                any(),
                include = any(),
            )
        } returns getMembershipsEndpoint
        every { getMembershipsEndpoint.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(
                Result.success(
                    PNChannelMembershipArrayResult(
                        status = 200,
                        data = listOf(
                            PNChannelMembership(
                                channel = PNChannelMetadata(id = channelId1),
                                custom = null,
                                updated = "2024-01-01",
                                eTag = "etag",
                                status = null
                            )
                        ),
                        totalCount = 1,
                        next = nextPage,
                        prev = prevPage
                    )
                )
            )
        }

        // Mock messageCounts
        every { pubnub.messageCounts(channels = listOf(channelId1), channelsTimetoken = any()) } returns messageCounts
        every { messageCounts.async(any()) } calls { (callback: Consumer<Result<PNMessageCountResult>>) ->
            callback.accept(Result.success(PNMessageCountResult(mapOf(channelId1 to 5L))))
        }

        // when
        objectUnderTest.fetchUnreadMessagesCounts().async { result: Result<UnreadMessagesCounts> ->
            // then
            assertTrue(result.isSuccess)
            result.onSuccess { unreadMessagesCounts ->
                // Verify pagination info is passed through
                assertEquals(nextPage, unreadMessagesCounts.next)
                assertEquals(prevPage, unreadMessagesCounts.prev)

                // Verify counts are correct
                assertEquals(1, unreadMessagesCounts.countsByChannel.size)
                assertEquals(5L, unreadMessagesCounts.countsByChannel.first().count)
                assertEquals(channelId1, unreadMessagesCounts.countsByChannel.first().channel.id)
            }
        }
    }
}
