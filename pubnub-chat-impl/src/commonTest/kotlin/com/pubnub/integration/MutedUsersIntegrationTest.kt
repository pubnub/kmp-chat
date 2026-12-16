package com.pubnub.integration

import com.pubnub.api.models.consumer.access_manager.v3.ChannelGrant
import com.pubnub.api.models.consumer.access_manager.v3.UUIDGrant
import com.pubnub.api.models.consumer.pubsub.PNEvent
import com.pubnub.chat.Event
import com.pubnub.chat.Message
import com.pubnub.chat.config.ChatConfiguration
import com.pubnub.chat.config.MetadataStorage
import com.pubnub.chat.internal.ChatImpl
import com.pubnub.chat.internal.PREFIX_PUBNUB_PRIVATE
import com.pubnub.chat.internal.SUFFIX_MUTE_1
import com.pubnub.chat.internal.metadata.AppContextMetadataRepository
import com.pubnub.chat.internal.mutelist.MutedUsersManagerImpl
import com.pubnub.chat.listenForEvents
import com.pubnub.chat.mutelist.MutedUsersManager
import com.pubnub.chat.types.EventContent
import com.pubnub.chat.types.GetEventsHistoryResult
import com.pubnub.internal.PLATFORM
import com.pubnub.test.await
import com.pubnub.test.randomString
import com.pubnub.test.test
import delayForHistory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MutedUsersIntegrationTest : BaseChatIntegrationTest() {
    private fun getMutedUsers(
        sync: Boolean = false
    ): MutedUsersManager =
        MutedUsersManagerImpl(pubnub.configuration.userId.value, sync, AppContextMetadataRepository(pubnub))

    @Test
    fun muteUser_adds_user_to_set() {
        val mutedUsers = getMutedUsers()

        mutedUsers.muteUser(someUser.id)

        assertContains(mutedUsers.mutedUsers, someUser.id)

        mutedUsers.muteUser(someUser02.id)

        assertContains(mutedUsers.mutedUsers, someUser.id)
        assertContains(mutedUsers.mutedUsers, someUser02.id)
    }

    @Test
    fun unmuteUser_removes_user_from_set() {
        val mutedUsers = getMutedUsers()
        mutedUsers.muteUser(someUser.id)
        mutedUsers.muteUser(someUser02.id)

        mutedUsers.unmuteUser(someUser.id)

        assertContains(mutedUsers.mutedUsers, someUser02.id)
        assertFalse { mutedUsers.mutedUsers.contains(someUser.id) }

        mutedUsers.unmuteUser(someUser02.id)

        assertTrue { mutedUsers.mutedUsers.isEmpty() }
    }

    @Test
    fun sync_updates_between_clients() = runTest {
        val mutedUsers1 = getMutedUsers(true)
        val mutedUsers2 = MutedUsersManagerImpl(
            pubnub.configuration.userId.value,
            true,
            AppContextMetadataRepository(pubnub02)
        )
        pubnub.test(backgroundScope) {
            pubnub.awaitSubscribe(listOf("aaa")) // just to kick off connection
            pubnub.awaitSubscribe(listOf("${PREFIX_PUBNUB_PRIVATE}${pubnub.configuration.userId.value}.$SUFFIX_MUTE_1")) {
                // custom subscription block empty, let mutedUsers subscribe for us
            }
            mutedUsers2.muteUser(someUser02.id).await()
            nextEvent<PNEvent>()
            assertContains(mutedUsers1.mutedUsers, someUser02.id)
        }
    }

    @Test
    fun sync_updates_between_clients_on_init() = runTest {
        val mutedUsers1 = getMutedUsers(true)
        mutedUsers1.muteUser(someUser02.id).await()
        val chat2 = ChatImpl(
            ChatConfiguration(syncMutedUsers = true, metadataStorage = MetadataStorage.APP_CONTEXT),
            pubnub
        ).initialize().await()
        assertContains(chat2.mutedUsersManager.mutedUsers, someUser02.id)
    }

    @Test
    fun sync_updates_between_clients_on_init_pam() = runTest {
        if (PLATFORM == "iOS") {
            return@runTest
        }

        val clientUserId = pubnubPamClient.configuration.userId.value

        val serverChat = ChatImpl(ChatConfiguration(metadataStorage = MetadataStorage.APP_CONTEXT), pubnubPamServer).initialize().await()
        val token = serverChat.pubNub.grantToken(
            ttl = 1,
            channels = listOf(
                ChannelGrant.name(get = true, name = "anyChannelForNow"),
                ChannelGrant.name(
                    name = "PN_PRV.$clientUserId.mute1",
                    read = true,
                )
            ),
            uuids = listOf(
                UUIDGrant.id(id = clientUserId, get = true, update = true),
                UUIDGrant.id(
                    id = "PN_PRV.$clientUserId.mute1",
                    update = true,
                    delete = true,
                    get = true,
                )
            ) // this is important
        ).await().token

        pubnubPamClient.setToken(token)

        ChatImpl(
            ChatConfiguration(syncMutedUsers = true, metadataStorage = MetadataStorage.APP_CONTEXT),
            pubnubPamClient
        ).initialize().await()
        // no exception
    }

    @Test
    fun connect_filters_muted_users() = runTest {
        val channel = chat.createChannel(randomString()).await()
        chat.mutedUsersManager.muteUser(chat.currentUser.id)
        val messageText = randomString()
        val message = CompletableDeferred<Message>()

        pubnub.test(backgroundScope, checkAllEvents = false) {
            var unsubscribe: AutoCloseable? = null
            pubnub.awaitSubscribe(listOf(channel.id)) {
                unsubscribe = channel.onMessageReceived {
                    message.complete(it)
                }
            }
            channel.sendText(messageText).await()
            chat02.getChannel(channel.id).await()?.sendText("text")?.await()
            assertEquals(chat02.currentUser.id, message.await().userId)
            unsubscribe?.close()
        }
    }

    @Test
    fun getHistory_filters_muted_users() = runTest {
        val channel = chat.createChannel(randomString()).await()
        chat.mutedUsersManager.muteUser(chat.currentUser.id)
        val messageText = randomString()
        val tt1 = channel.sendText(messageText).await()
        val tt2 = chat02.getChannel(channel.id).await()!!.sendText("text").await()
        delayForHistory()
        val historyResponse = channel.getHistory(tt2.timetoken + 1, tt1.timetoken).await()
        assertEquals(1, historyResponse.messages.size)
        assertEquals(chat02.currentUser.id, historyResponse.messages.first().userId)
    }

    @Test
    fun getEventsHistory_filters_muted_users() = runTest {
        // given
        val startTimetoken = pubnub.time().await().timetoken
        chat.mutedUsersManager.muteUser(chat02.currentUser.id)
        channel01Chat02.invite(chat.currentUser).await()
        channel01Chat02.sendText(
            text = "message01In${channel01.id}",
            usersToMention = listOf(chat.currentUser.id)
        ).await()

        // when
        delayForHistory()
        delayForHistory()
        val eventsForUser: GetEventsHistoryResult = chat.getEventsHistory(
            channelId = chat.currentUser.id,
            endTimetoken = startTimetoken
        ).await()

        // then
        assertTrue { eventsForUser.events.isEmpty() }
    }

    @Test
    fun listenForEvents_filters_muted_users() = runTest {
        // given
        chat.mutedUsersManager.muteUser(chat02.currentUser.id)
        val completableInvite = CompletableDeferred<Event<EventContent.Invite>>()
        chat.listenForEvents(chat.currentUser.id) { invite: Event<EventContent.Invite> ->
            completableInvite.complete(invite)
        }

        // when
        channel01Chat02.invite(chat.currentUser).await()
        delayForHistory()

        // then
        assertFalse { completableInvite.isCompleted }
    }
}
