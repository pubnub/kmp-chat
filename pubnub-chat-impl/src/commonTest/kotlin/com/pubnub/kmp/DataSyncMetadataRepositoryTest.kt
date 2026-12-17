package com.pubnub.kmp

import com.pubnub.api.PubNub
import com.pubnub.api.PubNubException
import com.pubnub.api.datasync.DataSync
import com.pubnub.api.endpoints.datasync.user.CreateUser
import com.pubnub.api.endpoints.datasync.user.GetUser
import com.pubnub.api.endpoints.datasync.user.GetUsers
import com.pubnub.api.endpoints.datasync.user.RemoveUser
import com.pubnub.api.endpoints.datasync.user.UpdateUser
import com.pubnub.api.models.consumer.datasync.PNDataSyncPage
import com.pubnub.api.models.consumer.datasync.PNDataSyncSortField
import com.pubnub.api.models.consumer.datasync.entity.PNJsonPatchOperation
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncCreateUserResult
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncGetUserResult
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncGetUsersResult
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncRemoveUserResult
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncUpdateUserResult
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncUser
import com.pubnub.api.models.consumer.objects.PNKey
import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.api.v2.callbacks.Consumer
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.chat.User
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.error.PubNubErrorMessage.PREVIOUS_PAGE_NOT_SUPPORTED
import com.pubnub.chat.internal.metadata.DATA_SYNC_USER_CLASS_VERSION
import com.pubnub.chat.internal.metadata.DataSyncMetadataRepository
import com.pubnub.test.await
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class DataSyncMetadataRepositoryTest {
    private val pubNub: PubNub = mock(MockMode.strict)
    private val dataSync: DataSync = mock(MockMode.strict)
    private val chat: ChatInternal = mock(MockMode.strict)
    private val repository = DataSyncMetadataRepository(pubNub)

    private val getUsersEndpoint: GetUsers = mock(MockMode.strict)
    private val createUserEndpoint: CreateUser = mock(MockMode.strict)
    private val removeUserEndpoint: RemoveUser = mock(MockMode.strict)

    private val invalidPath = PubNubException(statusCode = 400, errorMessage = "Invalid \"path\" property: /payload/name")
    private val notFound = PubNubException(statusCode = 404, errorMessage = "Not found")
    private val preconditionFailed = PubNubException(statusCode = 412, errorMessage = "Precondition failed")
    private val serverError = PubNubException(statusCode = 500, errorMessage = "Server error")

    @BeforeTest
    fun setUp() {
        every { pubNub.dataSync } returns dataSync
    }

    private fun dataSyncUser(
        id: String = "user1",
        payload: Map<String, Any?>? = mapOf("name" to "Name"),
        eTag: String = "currentEtag",
    ) = PNDataSyncUser(
        id = id,
        className = "User",
        classVersion = 1,
        createdAt = "2024-01-01",
        updatedAt = "2024-01-02",
        eTag = eTag,
        expiresAt = "2100-01-01",
        status = "active",
        payload = payload,
    )

    private fun storedUser(payload: Map<String, Any?>?) =
        Result.success(PNDataSyncGetUserResult(status = 200, data = dataSyncUser(payload = payload, eTag = "storedEtag")))

    private fun stubGetUser(userId: String, result: Result<PNDataSyncGetUserResult>) {
        val getUserEndpoint: GetUser = mock(MockMode.strict)
        every { dataSync.getUser(userId) } returns getUserEndpoint
        every { getUserEndpoint.async(any()) } calls { (callback: Consumer<Result<PNDataSyncGetUserResult>>) ->
            callback.accept(result)
        }
    }

    private fun stubGetUsers(
        result: Result<PNDataSyncGetUsersResult>,
        filterFast: String? = null,
        sort: List<PNDataSyncSortField> = emptyList(),
        limit: Int? = null,
        cursor: String? = null,
    ) {
        every {
            dataSync.getUsers(
                className = null,
                classVersion = null,
                classLevel = null,
                filterFast = filterFast,
                filter = null,
                sort = sort,
                limit = limit,
                cursor = cursor,
            )
        } returns getUsersEndpoint
        every { getUsersEndpoint.async(any()) } calls { (callback: Consumer<Result<PNDataSyncGetUsersResult>>) ->
            callback.accept(result)
        }
    }

    private fun stubCreateUser(
        userId: String,
        status: String?,
        payload: Map<String, Any>,
        result: Result<PNDataSyncCreateUserResult>,
    ) {
        every {
            dataSync.createUser(
                classVersion = DATA_SYNC_USER_CLASS_VERSION,
                userId = userId,
                className = null,
                classLevel = null,
                status = status,
                payload = payload,
            )
        } returns createUserEndpoint
        every { createUserEndpoint.async(any()) } calls { (callback: Consumer<Result<PNDataSyncCreateUserResult>>) ->
            callback.accept(result)
        }
    }

    private fun stubUpdateUser(
        userId: String,
        operations: List<PNJsonPatchOperation>,
        ifMatch: String?,
        result: Result<PNDataSyncUpdateUserResult>,
    ) {
        val updateUserEndpoint: UpdateUser = mock(MockMode.strict)
        every { dataSync.updateUser(userId, operations, ifMatch) } returns updateUserEndpoint
        every { updateUserEndpoint.async(any()) } calls { (callback: Consumer<Result<PNDataSyncUpdateUserResult>>) ->
            callback.accept(result)
        }
    }

    private fun stubRemoveUser(userId: String, result: Result<PNDataSyncRemoveUserResult>) {
        every { dataSync.removeUser(userId, null) } returns removeUserEndpoint
        every { removeUserEndpoint.async(any()) } calls { (callback: Consumer<Result<PNDataSyncRemoveUserResult>>) ->
            callback.accept(result)
        }
    }

    private fun usersPage(next: PNDataSyncPage) = Result.success(
        PNDataSyncGetUsersResult(status = 200, data = listOf(dataSyncUser("user1"), dataSyncUser("user2")), next = next)
    )

    private fun nameOperation(value: String) = PNJsonPatchOperation(op = "add", path = "/payload/name", value = value)

    private fun statusOperation(value: String) = PNJsonPatchOperation(op = "add", path = "/status", value = value)

    @Test
    fun getUserReturnsNullFor404() = runTest {
        stubGetUser("missing", Result.failure(notFound))

        assertNull(repository.getUser(chat, "missing").await())
    }

    @Test
    fun getUserPropagatesOtherErrors() = runTest {
        stubGetUser("user1", Result.failure(serverError))

        val exception = assertFailsWith<PubNubException> { repository.getUser(chat, "user1").await() }

        assertEquals(500, exception.statusCode)
    }

    @Test
    fun getUsersRejectsPreviousPageWithoutCallingDataSync() = runTest {
        val exception = assertFailsWith<PubNubException> {
            repository.getUsers(chat, filter = null, sort = emptyList(), limit = null, page = PNPage.PNPrev("prevHash")).await()
        }

        assertEquals(PREVIOUS_PAGE_NOT_SUPPORTED, exception.message)
    }

    @Test
    fun getUsersPassesFilterSortLimitAndCursor() = runTest {
        stubGetUsers(
            usersPage(PNDataSyncPage(cursor = null, hasNext = false)),
            filterFast = "name == 'x'",
            sort = listOf(PNDataSyncSortField("updatedAt", ascending = false), PNDataSyncSortField("name", ascending = true)),
            limit = 10,
            cursor = "cursor1",
        )

        val response = repository.getUsers(
            chat,
            filter = "name == 'x'",
            sort = listOf(PNSortKey.PNDesc(PNKey.UPDATED), PNSortKey.PNAsc(PNKey.NAME)),
            limit = 10,
            page = PNPage.PNNext("cursor1"),
        ).await()

        assertEquals(listOf("user1", "user2"), response.users.map { it.id })
    }

    @Test
    fun getUsersReturnsNextPageWhenThereAreMoreResults() = runTest {
        stubGetUsers(usersPage(PNDataSyncPage(cursor = "cursor2", hasNext = true)))

        val response = repository.getUsers(chat, filter = null, sort = emptyList(), limit = null, page = null).await()

        assertEquals("cursor2", response.next?.pageHash)
        assertNull(response.prev)
    }

    @Test
    fun getUsersReturnsNoNextPageWhenHasNextIsFalseEvenWithACursor() = runTest {
        stubGetUsers(usersPage(PNDataSyncPage(cursor = "cursor2", hasNext = false)))

        val response = repository.getUsers(chat, filter = null, sort = emptyList(), limit = null, page = null).await()

        assertNull(response.next)
        assertNull(response.prev)
    }

    @Test
    fun getUsersTotalIsZeroBecauseDataSyncReturnsNoCount() = runTest {
        stubGetUsers(usersPage(PNDataSyncPage(cursor = "cursor2", hasNext = true)))

        val response = repository.getUsers(chat, filter = null, sort = emptyList(), limit = null, page = null).await()

        assertEquals(2, response.users.size)
        assertEquals(0, response.total)
    }

    @Test
    fun createUserSendsClassVersionIdStatusAndPayload() = runTest {
        stubCreateUser(
            userId = "user1",
            status = "active",
            payload = mapOf("name" to "Name", "email" to "a@b.c"),
            result = Result.success(PNDataSyncCreateUserResult(status = 201, data = dataSyncUser())),
        )

        val user = repository.createUser(
            chat,
            id = "user1",
            name = "Name",
            externalId = null,
            profileUrl = null,
            email = "a@b.c",
            custom = null,
            type = null,
            status = "active",
        ).await()

        assertEquals("user1", user.id)
    }

    @Test
    fun updateUserSendsPatchOperationsWithIfMatch() = runTest {
        stubUpdateUser(
            userId = "user1",
            operations = listOf(
                nameOperation("New name"),
                PNJsonPatchOperation(op = "add", path = "/status", value = "inactive"),
            ),
            ifMatch = "etag1",
            result = Result.success(PNDataSyncUpdateUserResult(status = 200, data = dataSyncUser())),
        )

        val user = repository.updateUser(
            chat,
            "user1",
            User.UpdatableValues(name = "New name", status = "inactive"),
            ifMatchesEtag = "etag1",
        ).await()

        assertEquals("user1", user?.id)
    }

    @Test
    fun updateUserReturnsNullForMissingUser() = runTest {
        stubUpdateUser("missing", listOf(nameOperation("x")), ifMatch = null, result = Result.failure(notFound))

        assertNull(repository.updateUser(chat, "missing", User.UpdatableValues(name = "x"), ifMatchesEtag = null).await())
    }

    @Test
    fun updateUserPropagates412SoTheCallerCanRetry() = runTest {
        stubUpdateUser("user1", listOf(nameOperation("x")), ifMatch = "staleEtag", result = Result.failure(preconditionFailed))

        val exception = assertFailsWith<PubNubException> {
            repository.updateUser(chat, "user1", User.UpdatableValues(name = "x"), ifMatchesEtag = "staleEtag").await()
        }

        assertEquals(412, exception.statusCode)
    }

    @Test
    fun updateUserOnUserWithoutPayloadRetriesWithWholePayloadAndStoredEtag() = runTest {
        stubUpdateUser(
            "user1",
            listOf(nameOperation("New name"), statusOperation("inactive")),
            ifMatch = null,
            result = Result.failure(invalidPath)
        )
        stubGetUser("user1", storedUser(payload = null))
        stubUpdateUser(
            "user1",
            listOf(PNJsonPatchOperation(op = "add", path = "/payload", value = mapOf("name" to "New name")), statusOperation("inactive")),
            ifMatch = "storedEtag",
            result = Result.success(PNDataSyncUpdateUserResult(status = 200, data = dataSyncUser(payload = mapOf("name" to "New name")))),
        )

        val user = repository.updateUser(
            chat,
            "user1",
            User.UpdatableValues(name = "New name", status = "inactive"),
            ifMatchesEtag = null,
        ).await()

        assertEquals("New name", user?.name)
    }

    @Test
    fun updateUserOnUserWithoutPayloadRetriesWithCallerEtag() = runTest {
        stubUpdateUser("user1", listOf(nameOperation("x")), ifMatch = "callerEtag", result = Result.failure(invalidPath))
        stubGetUser("user1", storedUser(payload = null))
        stubUpdateUser(
            "user1",
            listOf(PNJsonPatchOperation(op = "add", path = "/payload", value = mapOf("name" to "x"))),
            ifMatch = "callerEtag",
            result = Result.success(PNDataSyncUpdateUserResult(status = 200, data = dataSyncUser(payload = mapOf("name" to "x")))),
        )

        val user = repository.updateUser(chat, "user1", User.UpdatableValues(name = "x"), ifMatchesEtag = "callerEtag").await()

        assertEquals("x", user?.name)
    }

    @Test
    fun updateUserReturnsOriginal400WhenStoredUserHasAPayload() = runTest {
        stubUpdateUser("user1", listOf(nameOperation("x")), ifMatch = null, result = Result.failure(invalidPath))
        stubGetUser("user1", storedUser(payload = mapOf("name" to "Old")))

        val exception = assertFailsWith<PubNubException> {
            repository.updateUser(chat, "user1", User.UpdatableValues(name = "x"), ifMatchesEtag = null).await()
        }

        assertSame(invalidPath, exception)
    }

    @Test
    fun updateUserReturns400WithoutReadingTheUserWhenOnlyStatusChanges() = runTest {
        stubUpdateUser("user1", listOf(statusOperation("inactive")), ifMatch = null, result = Result.failure(invalidPath))

        val exception = assertFailsWith<PubNubException> {
            repository.updateUser(chat, "user1", User.UpdatableValues(status = "inactive"), ifMatchesEtag = null).await()
        }

        assertSame(invalidPath, exception)
    }

    @Test
    fun updateUserReturnsNullWhenUserIsRemovedBeforeTheRetry() = runTest {
        stubUpdateUser("user1", listOf(nameOperation("x")), ifMatch = null, result = Result.failure(invalidPath))
        stubGetUser("user1", Result.failure(notFound))

        assertNull(repository.updateUser(chat, "user1", User.UpdatableValues(name = "x"), ifMatchesEtag = null).await())
    }

    @Test
    fun updateUserPropagates412FromTheRetry() = runTest {
        stubUpdateUser("user1", listOf(nameOperation("x")), ifMatch = null, result = Result.failure(invalidPath))
        stubGetUser("user1", storedUser(payload = null))
        stubUpdateUser(
            "user1",
            listOf(PNJsonPatchOperation(op = "add", path = "/payload", value = mapOf("name" to "x"))),
            ifMatch = "storedEtag",
            result = Result.failure(preconditionFailed),
        )

        val exception = assertFailsWith<PubNubException> {
            repository.updateUser(chat, "user1", User.UpdatableValues(name = "x"), ifMatchesEtag = null).await()
        }

        assertEquals(412, exception.statusCode)
    }

    @Test
    fun updateUserWithNoValuesReadsTheUserInsteadOfPatching() = runTest {
        // updateUser is not stubbed, so the test fails if an empty patch is sent.
        stubGetUser("user1", Result.success(PNDataSyncGetUserResult(status = 200, data = dataSyncUser())))

        val user = repository.updateUser(chat, "user1", User.UpdatableValues(), ifMatchesEtag = "staleEtag").await()

        assertEquals("user1", user?.id)
        assertEquals("Name", user?.name)
        assertEquals("currentEtag", user?.eTag)
    }

    @Test
    fun updateUserWithNoValuesReturnsNullForMissingUser() = runTest {
        stubGetUser("missing", Result.failure(notFound))

        val user = repository.updateUser(chat, "missing", User.UpdatableValues(), ifMatchesEtag = null).await()

        assertNull(user)
    }

    @Test
    fun removeUserSucceeds() = runTest {
        stubRemoveUser("user1", Result.success(PNDataSyncRemoveUserResult(status = 200)))

        repository.removeUser("user1").await()
    }

    @Test
    fun removeUserSucceedsForMissingUserLikeAppContext() = runTest {
        stubRemoveUser("missing", Result.failure(notFound))

        repository.removeUser("missing").await()
    }

    @Test
    fun removeUserPropagatesOtherErrors() = runTest {
        stubRemoveUser("user1", Result.failure(serverError))

        val exception = assertFailsWith<PubNubException> {
            repository.removeUser("user1").await()
        }

        assertEquals(500, exception.statusCode)
    }
}
