package com.pubnub.kmp

import com.pubnub.api.PubNub
import com.pubnub.api.PubNubException
import com.pubnub.api.UserId
import com.pubnub.api.endpoints.FetchMessages
import com.pubnub.api.endpoints.files.GetFileUrl
import com.pubnub.api.endpoints.files.SendFile
import com.pubnub.api.endpoints.objects.channel.SetChannelMetadata
import com.pubnub.api.endpoints.objects.member.GetChannelMembers
import com.pubnub.api.endpoints.objects.membership.ManageMemberships
import com.pubnub.api.endpoints.pubsub.Publish
import com.pubnub.api.enums.PNPushEnvironment
import com.pubnub.api.enums.PNPushType
import com.pubnub.api.models.consumer.PNBoundedPage
import com.pubnub.api.models.consumer.PNPublishResult
import com.pubnub.api.models.consumer.files.PNBaseFile
import com.pubnub.api.models.consumer.files.PNFileUploadResult
import com.pubnub.api.models.consumer.files.PNFileUrlResult
import com.pubnub.api.models.consumer.history.PNFetchMessagesResult
import com.pubnub.api.models.consumer.objects.PNMemberKey
import com.pubnub.api.models.consumer.objects.PNMembershipKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadata
import com.pubnub.api.models.consumer.objects.channel.PNChannelMetadataResult
import com.pubnub.api.models.consumer.objects.member.MemberInclude
import com.pubnub.api.models.consumer.objects.membership.ChannelMembershipInput
import com.pubnub.api.models.consumer.objects.membership.MembershipInclude
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembership
import com.pubnub.api.models.consumer.objects.membership.PNChannelMembershipArrayResult
import com.pubnub.api.utils.Clock
import com.pubnub.api.utils.Instant
import com.pubnub.api.utils.PatchValue
import com.pubnub.api.v2.callbacks.Consumer
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.api.v2.createPNConfiguration
import com.pubnub.api.v2.subscriptions.Subscription
import com.pubnub.api.v2.subscriptions.SubscriptionOptions
import com.pubnub.chat.Channel
import com.pubnub.chat.Message
import com.pubnub.chat.config.ChatConfiguration
import com.pubnub.chat.config.PushNotificationsConfig
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.INTERNAL_MODERATION_PREFIX
import com.pubnub.chat.internal.MINIMAL_TYPING_INDICATOR_TIMEOUT
import com.pubnub.chat.internal.UserImpl
import com.pubnub.chat.internal.channel.BaseChannel
import com.pubnub.chat.internal.channel.ChannelImpl
import com.pubnub.chat.internal.message.MessageImpl
import com.pubnub.chat.internal.mutelist.MutedUsersManagerImpl
import com.pubnub.chat.internal.timer.createTimerManager
import com.pubnub.chat.types.ChannelType
import com.pubnub.chat.types.EventContent
import com.pubnub.chat.types.HistoryResponse
import com.pubnub.chat.types.InputFile
import com.pubnub.chat.types.MessageMentionedUser
import com.pubnub.chat.types.MessageReferencedChannel
import com.pubnub.integration.generateFileContent
import com.pubnub.internal.PLATFORM
import com.pubnub.kmp.utils.BaseTest
import com.pubnub.kmp.utils.get
import com.pubnub.test.await
import com.pubnub.test.randomString
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.SlotCapture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.matcher.matching
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ChannelTest : BaseTest() {
    private lateinit var objectUnderTest: ChannelImpl

    private val chat: ChatInternal = mock(MockMode.strict)
    private lateinit var chatConfig: ChatConfiguration
    private val channelId = "testId"
    private val name = "testName"
    private val customData = mapOf("testCustom" to "custom")
    private val custom = createCustomObject(customData)
    private val description = "testDescription"
    private val status = "testStatus"
    private val type = ChannelType.DIRECT
    private val updated = "testUpdated"
    private val typingTimeout = 1001.milliseconds
    private val pubNub: PubNub = mock(MockMode.strict)
    private val setChannelMetadataEndpoint: SetChannelMetadata = mock(MockMode.strict)

    @BeforeTest
    fun setUp() {
        chatConfig = ChatConfiguration(
            typingTimeout = this@ChannelTest.typingTimeout
        )

        every { chat.config } returns chatConfig
        every { chat.pubNub } returns pubNub
        every { chat.mutedUsersManager } returns MutedUsersManagerImpl(pubNub, "demo", false)
        val timerManager = createTimerManager()
        every { chat.timerManager } returns timerManager
        every { pubNub.configuration } returns createPNConfiguration(UserId("demo"), "demo", "demo", authToken = null)
        objectUnderTest = createChannel(type)
    }

    private fun createChannel(type: ChannelType, clock: Clock = Clock.System, custom: Map<String, Any?> = customData) =
        ChannelImpl(
            chat = chat,
            clock = clock,
            id = channelId,
            name = name,
            custom = custom,
            description = description,
            updated = updated,
            status = status,
            type = type
        )

    @Test
    fun canUpdateChannel() {
        every { chat.updateChannel(any(), any(), any(), any(), any(), any()) } returns objectUnderTest.asFuture()

        objectUnderTest.update(
            name = name,
            custom = custom,
            description = description,
            status = status,
            type = type,
        ).async {}

        verify { chat.updateChannel(channelId, name, custom, description, status, type) }
    }

    @Test
    fun canForwardMessage() {
        val message = createMessage()
        val publishResultMock: PNFuture<PNPublishResult> = mock(MockMode.strict)
        every { chat.forwardMessage(any(), any()) } returns publishResultMock

        val forwardMessage = objectUnderTest.forwardMessage(message)

        assertEquals(publishResultMock, forwardMessage)
        verify { chat.forwardMessage(message, channelId) }
    }

    @Test
    fun whenChannelIsPublicStartTypingShouldResultFailure() {
        objectUnderTest = createChannel(ChannelType.PUBLIC)

        objectUnderTest.startTyping().async { resutl ->
            assertTrue(resutl.isFailure)
            assertEquals("Typing indicators are not supported in Public chats.", resutl.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenTypingSentAlreadyStartTypingShouldImmediatelyResultSuccess() {
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(1.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent
        objectUnderTest.startTyping().async { result ->
            // then
            assertTrue(result.isSuccess)
            assertEquals(null, result.getOrNull())
        }

        verify(exactly(0)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun whenTypingSentAlreadyButTimeoutExpiredStartTypingShouldEmitStartTypingEvent() {
        every { chat.emitEvent(any(), any()) } returns PNPublishResult(1L).asFuture()
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis =
            typingSent.plus(typingTimeout).plus(MINIMAL_TYPING_INDICATOR_TIMEOUT).plus(1.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent
        objectUnderTest.startTyping().async { result ->
            // then
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
        }

        verify {
            chat.emitEvent(
                channelId = channelId,
                payload = matching { it is EventContent.Typing && it.value },
            )
        }
    }

    @Test
    fun whenTypingNotSendShouldEmitStartTypingEvent() {
        every { chat.emitEvent(any(), any()) } returns PNPublishResult(1L).asFuture()

        // when
        objectUnderTest.startTyping().async { result ->
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
        }

        // then
        verify {
            chat.emitEvent(
                channelId = channelId,
                payload = matching { it is EventContent.Typing && it.value },
            )
        }
    }

    @Test
    fun whenTypingTimoutSetToZeroShouldNotEmitSignalWithinFirstSecond() {
        every { chat.config } returns ChatConfiguration(typingTimeout = 0.milliseconds)
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(1.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent

        objectUnderTest.startTyping().async { result ->
            assertTrue(result.isSuccess)
            assertEquals(null, result.getOrNull())
        }

        verify(exactly(0)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun whenChannelIsPublicShouldResultFailure() {
        objectUnderTest = createChannel(ChannelType.PUBLIC)

        objectUnderTest.stopTyping().async { result ->
            assertTrue(result.isFailure)
            assertEquals("Typing indicators are not supported in Public chats.", result.exceptionOrNull()?.message)
        }
    }

    @Test
    fun whenStopTypingAlreadySentStopTypingShouldImmediatelyResultSuccess() {
        objectUnderTest.stopTyping().async { result ->
            assertTrue(result.isSuccess)
            assertEquals(null, result.getOrNull())
        }

        verify(exactly(0)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun whenTimeElapsedShouldNotSendSignalButReturnImmediately() {
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(2001.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent

        objectUnderTest.stopTyping().async { result ->
            assertTrue(result.isSuccess)
            assertEquals(null, result.getOrNull())
        }

        verify(exactly(0)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun whenTimeNotElapsedShouldSendSignal() {
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(1.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent
        every { chat.emitEvent(any(), any()) } returns PNPublishResult(1L).asFuture()

        // when
        objectUnderTest.stopTyping().async { result ->
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
        }

        // then
        verify {
            chat.emitEvent(
                channelId = channelId,
                payload = matching { it is EventContent.Typing && !it.value },
            )
        }
    }

    @Test
    fun whenTimeoutElapseShouldRemoveExpiredTypingIndicators() {
        val typingSent1: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val now = typingSent1.plus(2.seconds)
        val typingIndicatorsForTest = mutableMapOf<String, Instant>()
        val user1 = "user1"
        val user2 = "user2"
        typingIndicatorsForTest[user1] = typingSent1
        typingIndicatorsForTest[user2] = typingSent1.plus(2.milliseconds)
        BaseChannel.removeExpiredTypingIndicators(
            objectUnderTest.chat.config.typingTimeout,
            typingIndicatorsForTest,
            now
        )

        assertFalse(typingIndicatorsForTest.contains(user1))
        assertFalse(typingIndicatorsForTest.contains(user2))
    }

    @Test
    fun whenTimeoutNotElapseShouldNotRemoveExpiredTypingIndicators() {
        val typingSent1: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val now = typingSent1.plus(50.milliseconds)
        val typingIndicatorsForTest = mutableMapOf<String, Instant>()
        val user1 = "user1"
        val user2 = "user2"
        typingIndicatorsForTest[user1] = typingSent1
        typingIndicatorsForTest[user2] = typingSent1.plus(2.milliseconds)

        BaseChannel.removeExpiredTypingIndicators(
            objectUnderTest.chat.config.typingTimeout,
            typingIndicatorsForTest,
            now
        )

        assertTrue(typingIndicatorsForTest.contains(user1))
        assertTrue(typingIndicatorsForTest.contains(user2))
    }

    @Test
    fun whenUserIsTypingAndTypingIndicatorMapDoesNotContainEntryShouldAddIt() {
        val now: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val userId = "user1"
        val isTyping = true
        val typingIndicators = mutableMapOf<String, Instant>()

        BaseChannel.updateUserTypingStatus(userId, isTyping, now, typingIndicators)

        assertTrue(typingIndicators.contains(userId))
    }

    @Test
    fun whenUserIsNotTypingAndTypingIndicatorMapContainEntryShouldRemoveIt() {
        val typingSent1: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val now = typingSent1.plus(50.milliseconds)
        val userId = "user1"
        val isTyping = false
        val typingIndicators = mutableMapOf(userId to typingSent1)

        BaseChannel.updateUserTypingStatus(userId, isTyping, now, typingIndicators)

        assertFalse(typingIndicators.contains(userId))
    }

    @Test
    fun whenUserIsTypingAndTypingIndicatorMapContainEntryShouldUpdateTime() {
        val typingSent1: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val now = typingSent1.plus(50.milliseconds)
        val userId = "user1"
        val isTyping = true
        val typingIndicators = mutableMapOf(userId to typingSent1)

        BaseChannel.updateUserTypingStatus(userId, isTyping, now, typingIndicators)

        assertTrue(typingIndicators.contains(userId))
        assertEquals(now, typingIndicators[userId])
    }

    private fun createMessage(timetoken: Long = 123345, channelId: String = "channelIDnoster"): Message {
        return MessageImpl(
            chat = chat,
            timetoken = timetoken,
            content = EventContent.TextMessageContent(
                text = "justo",
                files = listOf()
            ),
            channelId = channelId,
            userId = "myUserId",
            actions = mapOf(),
            metaInternal = null
        )
    }

    @Test
    fun canCallIsPresent() {
        every { chat.isPresent(any(), any()) } returns true.asFuture()

        objectUnderTest.isPresent(userId = "user").async { result ->
            assertTrue(result.isSuccess)
            assertTrue(result.getOrNull()!!)
        }

        verify { chat.isPresent("user", channelId) }
    }

    @Test
    fun canCallWhoIsPresent() {
        every { chat.whoIsPresent(any(), any(), any()) } returns emptyList<String>().asFuture()

        objectUnderTest.whoIsPresent().async { result: Result<Collection<String>> ->
            assertTrue(result.isSuccess)
        }

        verify { chat.whoIsPresent(channelId, 1000, null) }
    }

    @Test
    fun onPresenceChangedClosesItsSubscriptionOnce() {
        val channel = mock<com.pubnub.api.v2.entities.Channel>()
        val subscription = mock<Subscription>(MockMode.autofill)
        every { chat.whoIsPresent(channelId, 1000, null) } returns listOf("user").asFuture()
        every { pubNub.channel(channelId) } returns channel
        every { channel.subscription(SubscriptionOptions.receivePresenceEvents()) } returns subscription

        val snapshots = mutableListOf<Collection<String>>()
        val listener = objectUnderTest.onPresenceChanged { snapshots.add(it) }
        assertEquals(listOf("user"), snapshots.single().toList())
        verify(exactly(1)) { subscription.subscribe(any()) }
        verify(exactly(0)) { subscription.close() }

        listener.close()
        listener.close()

        verify(exactly(1)) { subscription.close() }
    }

    @Test
    fun closingBeforeInitialPresenceSkipsCallbackAndSubscription() {
        lateinit var complete: Consumer<Result<Collection<String>>>
        val pending = PNFuture<Collection<String>> { complete = it }
        every { chat.whoIsPresent(channelId, 1000, null) } returns pending
        var notifications = 0

        val listener = objectUnderTest.onPresenceChanged { notifications++ }
        listener.close()
        listener.close()
        complete.accept(Result.success(listOf("user")))

        assertEquals(0, notifications)
        verify(exactly(0)) { pubNub.channel(channelId) }
    }

    @Test
    fun getHistoryReturnsMessages() {
        // given
        val startToken = 1L
        val endToken = 2000L
        val fetchMessages: FetchMessages = mock(MockMode.strict)

        every { chat.pubNub } returns pubNub
        every {
            pubNub.fetchMessages(
                any(),
                PNBoundedPage(startToken, endToken, 25),
                any(),
                any(),
                any(),
                any()
            )
        } returns fetchMessages

        val message1 = "message text"
        val message2 = "second message"
        val user1 = "myUser"
        val user2 = "myUser2"
        val timetoken1 = 10000L
        val timetoken2 = 10001L

        every { fetchMessages.async(any()) } calls { (callback1: Consumer<Result<PNFetchMessagesResult>>) ->
            callback1.accept(
                Result.success(
                    createPnFetchMessagesResult(channelId, user1, message1, timetoken1, user2, message2, timetoken2)
                )
            )
        }

        // when
        objectUnderTest.getHistory(startToken, endToken).async {
            // then
            it.onSuccess { result: HistoryResponse<Message> ->
                assertEquals(
                    listOf(
                        MessageImpl(
                            chat,
                            timetoken1,
                            EventContent.TextMessageContent(message1),
                            channelId,
                            user1,
                            null,
                            null
                        ),
                        MessageImpl(
                            chat,
                            timetoken2,
                            EventContent.TextMessageContent(message2),
                            channelId,
                            user2,
                            null,
                            null
                        ),
                    ),
                    result.messages
                )
            }.onFailure {
                throw it
            }
        }
    }

    @Test
    fun sendText_failure_when_quotedmessage_from_another_channel() = runTest(timeout = 10.seconds) {
        val exception = assertFailsWith<PubNubException> {
            objectUnderTest.sendText(
                "text",
                quotedMessage = MessageImpl(
                    chat,
                    1L,
                    EventContent.TextMessageContent("text"),
                    "other_channel",
                    "other_user"
                )
            ).await()
        }
        assertEquals("You cannot quote messages from other channels", exception.message)
    }

    @Test
    fun sendTextAllParametersArePassedToPublish() {
        val publish: Publish = mock(MockMode.autofill)
        val sendFile: SendFile = mock(MockMode.autofill)
        val getFileUrl: GetFileUrl = mock(MockMode.autofill)
        val fileName = "name.txt"
        val fileType = "text/plain"
        val fileSource = generateFileContent(fileName)
        every { pubNub.publish(any(), any(), any(), any(), any(), any(), any()) } returns publish
        every { pubNub.sendFile(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns sendFile
        every { sendFile.async(any()) } calls { (callback1: Consumer<Result<PNFileUploadResult>>) ->
            callback1.accept(
                Result.success(
                    PNFileUploadResult(
                        timetoken = 123,
                        status = 200,
                        file = PNBaseFile(id = id, name = fileName)
                    )
                )
            )
        }
        every { pubNub.getFileUrl(any(), any(), any()) } returns getFileUrl
        every { getFileUrl.async(any()) } calls { (callback1: Consumer<Result<PNFileUrlResult>>) ->
            callback1.accept(Result.success(PNFileUrlResult(url = "url134")))
        }
        val messageText = "someText"
        val message =
            MessageImpl(chat, 1000L, EventContent.TextMessageContent(messageText), channelId, "some user", null, null)
        val mentionedUser1 = "mention1"
        val ttl = 100

        objectUnderTest.sendText(
            text = messageText,
            meta = mapOf("custom_meta" to "custom"),
            shouldStore = true,
            usePost = false,
            ttl = ttl,
            quotedMessage = message,
            files = listOf(InputFile(fileName, fileType, fileSource)),
            usersToMention = listOf(mentionedUser1)
        ).async {}

        verify {
            pubNub.sendFile(
                channel = channelId,
                fileName = fileName,
                inputStream = fileSource,
                message = null,
                meta = null,
                ttl = null,
                shouldStore = false,
                cipherKey = null,
                customMessageType = null
            )
        }

        verify {
            pubNub.publish(
                channel = channelId,
                message = mapOf(
                    "type" to "text",
                    "text" to messageText,
                    "files" to listOf(
                        mapOf(
                            "name" to fileName,
                            "id" to id,
                            "url" to "url134",
                            "type" to fileType
                        )
                    )
                ),
                meta = mapOf(
                    "custom_meta" to "custom",
                    "quotedMessage" to mapOf(
                        "timetoken" to message.timetoken.toString(),
                        "text" to message.text,
                        "userId" to message.userId
                    ),
                ),
                shouldStore = true,
                usePost = false,
                replicate = true,
                ttl = ttl
            )
        }
    }

    @Test
    fun sendTextPushMessageIsIncludedInPublish() {
        chatConfig = ChatConfiguration(
            typingTimeout = this@ChannelTest.typingTimeout,
            pushNotifications = PushNotificationsConfig(
                sendPushes = true,
                apnsTopic = "aaa",
                deviceToken = "aaa",
                deviceGateway = PNPushType.APNS2
            )
        )

        every { chat.config } returns chatConfig
        every { chat.currentUser } returns UserImpl(chat, "abc", "abc")
        val publish: Publish = mock(MockMode.autofill)
        every { pubNub.publish(any(), any(), any(), any(), any(), any(), any()) } returns publish
        val messageText = "someText"
        val mentionedUser1 = "mention1"
        val ttl = 100

        objectUnderTest.sendText(
            text = messageText,
            meta = null,
            shouldStore = true,
            usePost = false,
            ttl = ttl,
            usersToMention = listOf(mentionedUser1),
            customPushData = mapOf("customProp" to "customVal")
        ).async {
            it.onFailure { ex -> ex.printStackTrace() }
        }
        // pn_apns" to mapOf("aps" to mapOf("alert" to mapOf("title" to "abc, "body" to "someText), "sound" to "default), "pn_push" to listOf(mapOf("targets" to listOf(mapOf("topic" to "aaa, "environment" to "development)])], "subtitle" to "testName, "customProp" to "customVal), "pn_fcm" to mapOf("data" to mapOf("subtitle" to "testName, "customProp" to "customVal), "notification" to mapOf("title" to "abc, "body" to "someText), "android" to mapOf("priority" to "NORMAL, "notification" to mapOf("title" to "abc, "body" to "someText, "sound" to "default, "sticky" to "false, "notification_priority" to "PRIORITY_DEFAULT), "direct_boot_ok" to "false)))

        verify {
            pubNub.publish(
                channel = channelId,
                message = mapOf(
                    "type" to "text",
                    "text" to messageText,
                    "files" to emptyList<String>(),
                    "pn_apns" to mapOf(
                        "aps" to mapOf(
                            "alert" to mapOf("title" to "abc", "body" to "someText"),
                            "sound" to "default"
                        ),
                        "pn_push" to listOf(
                            mapOf(
                                "targets" to listOf(
                                    mapOf(
                                        "topic" to "aaa",
                                        "environment" to "development"
                                    )
                                ),
                                "version" to "v2",
                                "auth_method" to "token"
                            )
                        ),
                        "subtitle" to "testName",
                        "customProp" to "customVal"
                    ),
                    "pn_fcm" to mapOf(
                        "data" to mapOf("subtitle" to "testName", "customProp" to "customVal"),
                        "notification" to mapOf("title" to "abc", "body" to "someText"),
                        "android" to mapOf(
                            "priority" to "NORMAL",
                            "notification" to mapOf(
                                "title" to "abc",
                                "body" to "someText",
                                "sound" to "default",
                                "sticky" to false,
                                "notification_priority" to "PRIORITY_DEFAULT"
                            ),
                            "direct_boot_ok" to false
                        )
                    )
                ),
                meta = emptyMap<String, Any>(),
                shouldStore = true,
                usePost = false,
                replicate = true,
                ttl = ttl
            )
        }
    }

    @Test
    fun sendTextAllParametersArePassedToPublishDeprecataed() {
        val publish: Publish = mock(MockMode.autofill)
        val sendFile: SendFile = mock(MockMode.autofill)
        val getFileUrl: GetFileUrl = mock(MockMode.autofill)
        val fileName = "name.txt"
        val fileType = "text/plain"
        val fileSource = generateFileContent(fileName)
        every { pubNub.publish(any(), any(), any(), any(), any(), any(), any()) } returns publish
        every { pubNub.sendFile(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns sendFile
        every { sendFile.async(any()) } calls { (callback1: Consumer<Result<PNFileUploadResult>>) ->
            callback1.accept(
                Result.success(
                    PNFileUploadResult(
                        timetoken = 123,
                        status = 200,
                        file = PNBaseFile(id = id, name = fileName)
                    )
                )
            )
        }
        every { pubNub.getFileUrl(any(), any(), any()) } returns getFileUrl
        every { getFileUrl.async(any()) } calls { (callback1: Consumer<Result<PNFileUrlResult>>) ->
            callback1.accept(Result.success(PNFileUrlResult(url = "url134")))
        }
        val messageText = "someText"
        val message =
            MessageImpl(chat, 1000L, EventContent.TextMessageContent(messageText), channelId, "some user", null, null)
        val mentionedUser1 = "mention1"
        val referencedChannel1 = "referenced1"
        val userName = "someName"
        val channelName = "someChannel"
        val link = "some link"
        val ttl = 100

        objectUnderTest.sendText(
            text = messageText,
            meta = mapOf("custom_meta" to "custom"),
            ttl = ttl,
            mentionedUsers = mapOf(0 to MessageMentionedUser(mentionedUser1, userName)),
            referencedChannels = mapOf(0 to MessageReferencedChannel(referencedChannel1, channelName)),
            textLinks = listOf(com.pubnub.chat.types.TextLink(1, 20, link)),
            quotedMessage = message,
            files = listOf(InputFile(fileName, fileType, fileSource))
        ).async {}

        verify {
            pubNub.sendFile(
                channel = channelId,
                fileName = fileName,
                inputStream = fileSource,
                message = null,
                meta = null,
                ttl = null,
                shouldStore = false,
                cipherKey = null,
                customMessageType = null
            )
        }

        verify {
            pubNub.publish(
                channel = channelId,
                message = mapOf(
                    "type" to "text",
                    "text" to messageText,
                    "files" to listOf(
                        mapOf(
                            "name" to fileName,
                            "id" to id,
                            "url" to "url134",
                            "type" to fileType
                        )
                    )
                ),
                meta = mapOf(
                    "custom_meta" to "custom",
                    "mentionedUsers" to mapOf(
                        "0" to mapOf("id" to mentionedUser1, "name" to userName)
                    ),
                    "referencedChannels" to mapOf(
                        "0" to mapOf("id" to referencedChannel1, "name" to channelName)
                    ),
                    "textLinks" to listOf(
                        mapOf(
                            "startIndex" to 1,
                            "endIndex" to 20,
                            "link" to link
                        )
                    ),
                    "quotedMessage" to mapOf(
                        "timetoken" to message.timetoken.toString(),
                        "text" to message.text,
                        "userId" to message.userId
                    )
                ),
                shouldStore = true,
                usePost = false,
                replicate = true,
                ttl = ttl
            )
        }
    }

    @Test
    fun canGetRestrictionsWithNullUser() {
        val limit = 1
        val page: PNPage? = PNPage.PNNext("nextPageHash")
        val sort = listOf(PNSortKey.PNAsc(PNMemberKey.UUID_ID))
        val fetChannelMembers: GetChannelMembers = mock(MockMode.strict)
        every { chat.pubNub } returns pubNub
        every {
            pubNub.getChannelMembers(
                any(),
                any(),
                any(),
                any(),
                any(),
                include = any(),
            )
        } returns fetChannelMembers

        objectUnderTest.getRestrictions(user = null, limit = limit, page = page, sort = sort)

        verify {
            pubNub.getChannelMembers(
                channel = "PUBNUB_INTERNAL_MODERATION_$channelId",
                limit = limit,
                page = page,
                filter = null,
                sort = sort,
                include = matching<MemberInclude> {
                    it.includeCustom && !it.includeStatus && !it.includeType && it.includeTotalCount &&
                        it.includeUser && it.includeUserCustom && it.includeUserType && !it.includeUserStatus
                },
            )
        }
    }

    @Test
    fun canGetRestrictionsByUser() {
        val user = UserImpl(chat = chat, id = "userId")
        val limit = 1
        val page: PNPage = PNPage.PNNext("nextPageHash")
        val sort = listOf(PNSortKey.PNAsc(PNMemberKey.UUID_ID))
        val getChannelMembers: GetChannelMembers = mock(MockMode.strict)
        every { chat.pubNub } returns pubNub
        every {
            pubNub.getChannelMembers(
                any(),
                any(),
                any(),
                any(),
                any(),
                include = any(),
            )
        } returns getChannelMembers

        objectUnderTest.getRestrictions(user = user, limit = limit, page = page, sort = sort)

        verify {
            pubNub.getChannelMembers(
                channel = "PUBNUB_INTERNAL_MODERATION_$channelId",
                limit = limit,
                page = page,
                filter = "uuid.id == 'userId'",
                sort = sort,
                include = matching<MemberInclude> {
                    it.includeCustom && !it.includeStatus && !it.includeType && it.includeTotalCount &&
                        it.includeUser && it.includeUserCustom && it.includeUserType && !it.includeUserStatus
                },
            )
        }
    }

    @Test
    fun shouldThrowExceptionWhenSecretKeyIsNotSet() {
        val user = UserImpl(chat = chat, id = "userId")

        objectUnderTest.setRestrictions(user).async { result: Result<Unit> ->
            assertTrue(result.isFailure)
            assertEquals(
                "Moderation restrictions can only be set by clients initialized with a Secret Key.",
                result.exceptionOrNull()?.message
            )
        }
    }

    @Test
    fun whenChannelIsPublicOnTypingChangedShouldResultFailure() {
        objectUnderTest = createChannel(ChannelType.PUBLIC)
        val e = assertFailsWith<PubNubException> {
            objectUnderTest.onTypingChanged {}
        }
        assertEquals("Typing indicators are not supported in Public chats.", e.message)
    }

    @Test
    fun shouldCreateTypingStatusWhenUserStartsTyping() {
        every { chat.emitEvent(any(), any()) } returns PNPublishResult(1L).asFuture()
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(1.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        assertNull(objectUnderTest.typingSent)

        objectUnderTest.startTyping().async { result ->
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
        }
        assertEquals(currentTimeStampInMillis, objectUnderTest.typingSent)
        verify(exactly(1)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun startTypingShouldNotEmitEventWhenTimeoutNotElapsed() {
        every { chat.emitEvent(any(), any()) } returns PNPublishResult(1L).asFuture()
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(1.milliseconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent
        assertNotNull(objectUnderTest.typingSent)

        objectUnderTest.startTyping().async { result ->
            assertTrue(result.isSuccess)
            assertEquals(null, result.getOrNull())
        }
        assertEquals(typingSent, objectUnderTest.typingSent)
        verify(exactly(0)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun starTypingShouldEmitEventWhenTimeoutElapsed() {
        every { chat.emitEvent(any(), any()) } returns PNPublishResult(1L).asFuture()
        val typingSent: Instant = Instant.fromEpochMilliseconds(1234567890000)
        val currentTimeStampInMillis = typingSent.plus(6.seconds)
        val customClock = object : Clock {
            override fun now(): Instant {
                return currentTimeStampInMillis
            }
        }
        objectUnderTest = createChannel(type, customClock)
        objectUnderTest.typingSent = typingSent
        assertNotNull(objectUnderTest.typingSent)

        objectUnderTest.startTyping().async { result ->
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
        }
        assertEquals(currentTimeStampInMillis, objectUnderTest.typingSent)
        verify(exactly(1)) { chat.emitEvent(any(), any()) }
    }

    @Test
    fun join_passes_status_type_custom_to_memberships_endpoint() = runTest {
        val userId = "user-id"
        val membershipStatus = "status-1"
        val membershipType = "type-1"
        val membershipCustom = createCustomObject(mapOf("role" to "admin"))
        val manageMemberships: ManageMemberships = mock(MockMode.strict)

        every { chat.currentUser } returns UserImpl(chat, userId)
        every {
            pubNub.setMemberships(
                channels = any<List<ChannelMembershipInput>>(),
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        } returns manageMemberships
        every { manageMemberships.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(Result.success(createMembershipArrayResult(channelId)))
        }

        objectUnderTest.join(
            status = membershipStatus,
            type = membershipType,
            custom = membershipCustom
        ).await()

        verify {
            pubNub.setMemberships(
                channels = matching<List<ChannelMembershipInput>> { channels ->
                    val partial = channels.single() as PNChannelMembership.Partial
                    partial.channelId == channelId &&
                        partial.status == membershipStatus &&
                        partial.type == membershipType &&
                        partial.custom == membershipCustom
                },
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = matching<MembershipInclude> {
                    it.includeCustom &&
                        it.includeStatus &&
                        it.includeType &&
                        it.includeChannel &&
                        it.includeChannelCustom &&
                        it.includeChannelType &&
                        it.includeChannelStatus
                }
            )
        }
    }

    @Test
    fun join_without_params_passes_empty_status_but_null_for_type_custom() = runTest {
        val userId = "user-id"
        val manageMemberships: ManageMemberships = mock(MockMode.strict)

        every { chat.currentUser } returns UserImpl(chat, userId)
        every {
            pubNub.setMemberships(
                channels = any<List<ChannelMembershipInput>>(),
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        } returns manageMemberships
        every { manageMemberships.async(any()) } calls { (callback: Consumer<Result<PNChannelMembershipArrayResult>>) ->
            callback.accept(Result.success(createMembershipArrayResult(channelId)))
        }

        objectUnderTest.join().await()

        verify {
            pubNub.setMemberships(
                channels = matching<List<ChannelMembershipInput>> { channels ->
                    val partial = channels.single() as PNChannelMembership.Partial
                    partial.channelId == channelId &&
                        partial.status == "" &&
                        partial.type == null &&
                        partial.custom == null
                },
                userId = any<String?>(),
                limit = any<Int?>(),
                page = any<PNPage?>(),
                filter = any<String?>(),
                sort = any<Collection<PNSortKey<PNMembershipKey>>>(),
                include = any<MembershipInclude>()
            )
        }
    }

    @Test
    fun getPushPayload_empty_when_sendPushes_is_false() {
        val config = PushNotificationsConfig(false, null, PNPushType.FCM, null, PNPushEnvironment.PRODUCTION)

        val result = BaseChannel.getPushPayload(createChannel(type), "some text", config)

        assertEquals(emptyMap(), result)
    }

    @Test
    fun getPushPayload_no_apns2_topic() {
        val userId = "some_user"
        val text = "some text"
        val config = PushNotificationsConfig(true, "abc", PNPushType.FCM, null, PNPushEnvironment.PRODUCTION)

        every { chat.currentUser } returns UserImpl(chat, userId)

        val result = BaseChannel.getPushPayload(createChannel(type), text, config)

        assertEquals(objectUnderTest.name, result["pn_fcm"]["data"]["subtitle"])
        assertEquals(userId, result["pn_fcm"]["notification"]["title"])
        assertEquals(text, result["pn_fcm"]["notification"]["body"])
        assertEquals(userId, result["pn_fcm"]["android"]["notification"]["title"])
        assertEquals(text, result["pn_fcm"]["android"]["notification"]["body"])
        assertEquals("default", result["pn_fcm"]["android"]["notification"]["sound"])
    }

    @Test
    fun getPushPayload_with_apns2_topic() {
        val userId = "some_user"
        val text = "some text"
        val topic = "apns_topic"
        val config = PushNotificationsConfig(true, "abc", PNPushType.FCM, topic, PNPushEnvironment.PRODUCTION)
        every { chat.currentUser } returns UserImpl(chat, userId)

        val result = BaseChannel.getPushPayload(createChannel(type), text, config)

        assertEquals(objectUnderTest.name, result["pn_fcm"]["data"]["subtitle"])

        assertEquals(userId, result["pn_fcm"]["notification"]["title"])
        assertEquals(text, result["pn_fcm"]["notification"]["body"])
        assertEquals(userId, result["pn_fcm"]["android"]["notification"]["title"])
        assertEquals(text, result["pn_fcm"]["android"]["notification"]["body"])
        assertEquals("default", result["pn_fcm"]["android"]["notification"]["sound"])

        assertEquals(userId, result["pn_apns"]["aps"]["alert"]["title"])
        assertEquals(text, result["pn_apns"]["aps"]["alert"]["body"])
        assertEquals("default", result["pn_apns"]["aps"]["sound"])

        assertEquals(topic, result["pn_apns"]["pn_push"][0]["targets"][0]["topic"])
        assertEquals(
            PNPushEnvironment.PRODUCTION.toParamString(),
            result["pn_apns"]["pn_push"][0]["targets"][0]["environment"]
        )
        assertEquals(objectUnderTest.name, result["pn_apns"]["subtitle"])
    }

    @Test
    fun registerForPush_calls_chat() {
        every { chat.registerPushChannels(any()) } returns mock()
        objectUnderTest.registerForPush()

        verify { chat.registerPushChannels(listOf(objectUnderTest.id)) }
    }

    @Test
    fun unregisterFromPush_calls_chat() {
        every { chat.unregisterPushChannels(any()) } returns mock()

        objectUnderTest.unregisterFromPush()

        verify { chat.unregisterPushChannels(listOf(objectUnderTest.id)) }
    }

    @Test
    fun update_calls_chat() {
        every { chat.updateChannel(any(), any(), any(), any(), any(), any()) } returns mock()

        objectUnderTest.update(name, custom, description, status, type)

        verify { chat.updateChannel(channelId, name, custom, description, status, type) }
    }

    @Test
    fun plus() {
        val channel = createChannel(ChannelType.PUBLIC)
        val expectedChannel = channel.copy(name = randomString(), description = randomString())

        val newChannel = channel + PNChannelMetadata(
            expectedChannel.id,
            name = PatchValue.of(expectedChannel.name),
            description = PatchValue.of(expectedChannel.description)
        )

        assertEquals(expectedChannel, newChannel)
    }

    @Test
    fun getMessageReportsHistory_should_pass_channelId_with_proper_prefix() {
        val channelIdSlot: SlotCapture<Any> = Capture.slot()
        every { chat.getEventsHistory(capture(channelIdSlot), any(), any(), any()) } returns mock()

        objectUnderTest.getMessageReportsHistory()

        val actualChannelId: String = channelIdSlot.get().toString()
        assertTrue(actualChannelId.contains(INTERNAL_MODERATION_PREFIX))
    }

    @Test
    fun pinMessage_shouldSetTwoCustomChannelMetadata() {
        if (PLATFORM == "iOS") {
            return
        }
        val timetoken = 9999999L
        val channelId = "adfjaldf"
        val message = createMessage(timetoken = timetoken, channelId = channelId)
        val customSlot = Capture.slot<CustomObject>()
        every {
            pubNub.setChannelMetadata(
                channel = any(),
                name = any(),
                description = any(),
                custom = capture(customSlot),
                includeCustom = any(),
                type = any(),
                status = any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult()))
        }

        objectUnderTest.pinMessage(message).async { result: Result<Channel> ->
            assertTrue(result.isSuccess)
        }

        val actualCustomMetadata = customSlot.get()
        val actualPinnedMessageTimtoken = actualCustomMetadata.get("pinnedMessageTimetoken")
        val actualPinnedMessageChannelId = actualCustomMetadata.get("pinnedMessageChannelID")
        assertEquals(timetoken.toString(), actualPinnedMessageTimtoken)
        assertEquals(channelId, actualPinnedMessageChannelId)
    }

    @Test
    fun unpinMessage_shouldRemoveTwoCustomChannelMetadata() {
        if (PLATFORM == "iOS") {
            return
        }
        val customData = mapOf(
            "testCustom" to "custom",
            "actualPinnedMessageTimtoken" to "9999999",
            "actualPinnedMessageChannelId" to "adfjaldf"
        )
        objectUnderTest = createChannel(type = type, custom = customData)
        val timetoken = 9999999L
        val channelId = "adfjaldf"
        val customSlot = Capture.slot<CustomObject>()
        every {
            pubNub.setChannelMetadata(
                channel = any(),
                name = any(),
                description = any(),
                custom = capture(customSlot),
                includeCustom = any(),
                type = any(),
                status = any()
            )
        } returns setChannelMetadataEndpoint
        every { setChannelMetadataEndpoint.async(any()) } calls { (callback1: Consumer<Result<PNChannelMetadataResult>>) ->
            callback1.accept(Result.success(getPNChannelMetadataResult()))
        }

        objectUnderTest.unpinMessage().async { result: Result<Channel> ->
            assertTrue(result.isSuccess)
        }

        val actualCustomMetadata = customSlot.get()
        assertNull(actualCustomMetadata.get("pinnedMessageTimetoken"))
        assertNull(actualCustomMetadata.get("pinnedMessageChannelID"))
    }

    @Test
    fun inviteMultiple_shouldReturnEmptyListWhenUsersCollectionIsEmpty() {
        // given
        val emptyUsers = emptyList<UserImpl>()

        // when
        objectUnderTest.inviteMultiple(emptyUsers).async { result ->
            // then
            assertTrue(result.isSuccess)
            assertEquals(emptyList(), result.getOrNull())
        }

        // verify no API calls were made
        verify(exactly(0)) { pubNub.setChannelMembers(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun getPinnedMessage_shouldReturnNullWhenNoPinnedMessageTimetoken() {
        // given - channel with no pinnedMessageTimetoken in custom
        val channelWithoutPinned = createChannel(type, custom = mapOf("someKey" to "someValue"))

        // when
        channelWithoutPinned.getPinnedMessage().async { result ->
            // then
            assertTrue(result.isSuccess)
            assertNull(result.getOrNull())
        }
    }

    @Test
    fun getPinnedMessage_shouldReturnNullWhenNoPinnedMessageChannelId() {
        // given - channel with timetoken but no channelId
        val channelWithPartialPinned = createChannel(type, custom = mapOf("pinnedMessageTimetoken" to "12345"))

        // when
        channelWithPartialPinned.getPinnedMessage().async { result ->
            // then
            assertTrue(result.isSuccess)
            assertNull(result.getOrNull())
        }
    }

    @Test
    fun getPinnedMessage_shouldReturnMessageFromSameChannel() {
        // given
        val pinnedTimetoken = 12345L
        val channelWithPinned = createChannel(
            type,
            custom = mapOf(
                "pinnedMessageTimetoken" to pinnedTimetoken.toString(),
                "pinnedMessageChannelID" to channelId
            )
        )

        val fetchMessages: FetchMessages = mock(MockMode.strict)
        every {
            pubNub.fetchMessages(
                channels = any(),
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
                    createPnFetchMessagesResult(
                        channelId,
                        "user1",
                        "Pinned message text",
                        pinnedTimetoken,
                        "user1",
                        "other",
                        pinnedTimetoken + 1
                    )
                )
            )
        }

        // when
        channelWithPinned.getPinnedMessage().async { result ->
            // then
            assertTrue(result.isSuccess)
            assertNotNull(result.getOrNull())
            assertEquals("Pinned message text", result.getOrNull()?.text)
        }
    }
}

private fun createMembershipArrayResult(channelId: String): PNChannelMembershipArrayResult {
    return PNChannelMembershipArrayResult(
        status = 200,
        data = listOf(
            PNChannelMembership(
                channel = PNChannelMetadata(id = channelId),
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
}

private operator fun Any?.get(s: String): Any? {
    return if (this is Map<*, *>) {
        this.get(s as Any?)
    } else {
        null
    }
}

private operator fun Any?.get(i: Int): Any? {
    return if (this is List<*>) {
        this.get(i)
    } else {
        null
    }
}
