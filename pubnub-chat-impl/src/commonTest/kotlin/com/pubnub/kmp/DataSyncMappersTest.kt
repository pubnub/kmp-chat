package com.pubnub.kmp

import com.pubnub.api.models.consumer.datasync.PNDataSyncSortField
import com.pubnub.api.models.consumer.datasync.entity.PNJsonPatchOperation
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncUser
import com.pubnub.api.models.consumer.objects.PNKey
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.chat.User
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.LAST_ACTIVE_TIMESTAMP
import com.pubnub.chat.internal.metadata.DataSyncUserFields
import com.pubnub.chat.internal.metadata.toDataSyncSortField
import com.pubnub.chat.internal.metadata.toDataSyncUserFields
import com.pubnub.chat.internal.metadata.toUser
import dev.mokkery.MockMode
import dev.mokkery.mock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataSyncMappersTest {
    private val chat: ChatInternal = mock(MockMode.strict)
    private val custom = createCustomObject(mapOf("k" to "v"))

    private fun allFields() = DataSyncUserFields(
        name = "Name",
        externalId = "ext",
        profileUrl = "http://profile",
        email = "a@b.c",
        custom = custom,
        type = "someType",
        status = "active",
    )

    private fun noFields() = DataSyncUserFields(
        name = null,
        externalId = null,
        profileUrl = null,
        email = null,
        custom = null,
        type = null,
        status = null,
    )

    private fun dataSyncUser(payload: Map<String, Any?>?) = PNDataSyncUser(
        id = "user1",
        className = "User",
        classVersion = 1,
        createdAt = "2024-01-01",
        updatedAt = "2024-01-02",
        eTag = "etag",
        expiresAt = "2100-01-01",
        status = "active",
        payload = payload,
    )

    @Test
    fun toPayloadContainsAllPayloadFieldsButNotStatus() {
        assertEquals(
            mapOf(
                "name" to "Name",
                "externalId" to "ext",
                "profileUrl" to "http://profile",
                "email" to "a@b.c",
                "custom" to custom,
                "type" to "someType",
            ),
            allFields().toPayload()
        )
    }

    @Test
    fun toPayloadLeavesOutNullFields() {
        val fields = DataSyncUserFields(
            name = "Name",
            externalId = null,
            profileUrl = null,
            email = null,
            custom = null,
            type = "someType",
            status = "active",
        )

        assertEquals(mapOf("name" to "Name", "type" to "someType"), fields.toPayload())
    }

    @Test
    fun toPayloadWithNoFieldsIsAnEmptyMap() {
        assertEquals(emptyMap(), noFields().toPayload())
    }

    @Test
    fun toPatchOperationsAddsPayloadFieldsAndStatusAtTheRoot() {
        assertEquals(
            listOf(
                PNJsonPatchOperation(op = "add", path = "/payload/name", value = "Name"),
                PNJsonPatchOperation(op = "add", path = "/payload/externalId", value = "ext"),
                PNJsonPatchOperation(op = "add", path = "/payload/profileUrl", value = "http://profile"),
                PNJsonPatchOperation(op = "add", path = "/payload/email", value = "a@b.c"),
                PNJsonPatchOperation(op = "add", path = "/payload/custom", value = custom),
                PNJsonPatchOperation(op = "add", path = "/payload/type", value = "someType"),
                PNJsonPatchOperation(op = "add", path = "/status", value = "active"),
            ),
            allFields().toPatchOperations()
        )
    }

    @Test
    fun toPatchOperationsWithNoFieldsIsEmpty() {
        assertTrue(noFields().toPatchOperations().isEmpty())
    }

    @Test
    fun toWholePayloadPatchOperationsAddsThePayloadObjectAndStatus() {
        assertEquals(
            listOf(
                PNJsonPatchOperation(
                    op = "add",
                    path = "/payload",
                    value = mapOf(
                        "name" to "Name",
                        "externalId" to "ext",
                        "profileUrl" to "http://profile",
                        "email" to "a@b.c",
                        "custom" to custom,
                        "type" to "someType",
                    ),
                ),
                PNJsonPatchOperation(op = "add", path = "/status", value = "active"),
            ),
            allFields().toWholePayloadPatchOperations()
        )
    }

    @Test
    fun hasPayloadFieldsIsFalseWhenOnlyStatusIsSet() {
        val statusOnly = DataSyncUserFields(
            name = null,
            externalId = null,
            profileUrl = null,
            email = null,
            custom = null,
            type = null,
            status = "active",
        )

        assertFalse(statusOnly.hasPayloadFields)
        assertTrue(allFields().hasPayloadFields)
    }

    @Test
    fun updatableValuesConvertToAllSevenFields() {
        val values = User.UpdatableValues(
            name = "Name",
            externalId = "ext",
            profileUrl = "http://profile",
            email = "a@b.c",
            custom = custom,
            type = "someType",
            status = "active",
        )

        assertEquals(allFields().toPatchOperations(), values.toDataSyncUserFields().toPatchOperations())
    }

    @Test
    fun toUserMapsAllFields() {
        val user = dataSyncUser(
            mapOf(
                "name" to "Name",
                "externalId" to "ext",
                "profileUrl" to "http://profile",
                "email" to "a@b.c",
                "custom" to mapOf("k" to "v"),
                "type" to "someType",
            )
        ).toUser(chat)

        assertEquals("user1", user.id)
        assertEquals("Name", user.name)
        assertEquals("ext", user.externalId)
        assertEquals("http://profile", user.profileUrl)
        assertEquals("a@b.c", user.email)
        assertEquals(mapOf("k" to "v"), user.custom)
        assertEquals("someType", user.type)
        assertEquals("active", user.status)
        assertEquals("2024-01-02", user.updated)
        assertEquals("etag", user.eTag)
        assertNull(user.lastActiveTimestamp)
    }

    @Test
    fun toUserWithNullPayloadHasNoPayloadFields() {
        val user = dataSyncUser(payload = null).toUser(chat)

        assertEquals("user1", user.id)
        assertNull(user.name)
        assertNull(user.externalId)
        assertNull(user.profileUrl)
        assertNull(user.email)
        assertNull(user.custom)
        assertNull(user.type)
        assertNull(user.lastActiveTimestamp)
        assertEquals("active", user.status)
    }

    @Test
    fun toUserIgnoresFieldsWithWrongTypes() {
        val user = dataSyncUser(
            mapOf(
                "name" to 5,
                "externalId" to true,
                "profileUrl" to listOf("x"),
                "email" to mapOf("a" to "b"),
                "custom" to "notAnObject",
                "type" to 1.5,
            )
        ).toUser(chat)

        assertNull(user.name)
        assertNull(user.externalId)
        assertNull(user.profileUrl)
        assertNull(user.email)
        assertNull(user.custom)
        assertNull(user.type)
    }

    @Test
    fun toUserConvertsCustomKeysToStrings() {
        val user = dataSyncUser(mapOf("custom" to mapOf(1 to "one", "two" to 2))).toUser(chat)

        assertEquals(mapOf("1" to "one", "two" to 2), user.custom)
    }

    @Test
    fun toUserReadsLastActiveTimestampStoredAsLong() {
        assertEquals(1_734_364_800_000L, userWithLastActiveTimestamp(1_734_364_800_000L).lastActiveTimestamp)
    }

    @Test
    fun toUserReadsLastActiveTimestampStoredAsDouble() {
        assertEquals(1_734_364_800_000L, userWithLastActiveTimestamp(1.7343648E12).lastActiveTimestamp)
    }

    @Test
    fun toUserReadsLastActiveTimestampStoredAsNumericString() {
        assertEquals(1_734_364_800_000L, userWithLastActiveTimestamp("1734364800000").lastActiveTimestamp)
    }

    @Test
    fun toUserIgnoresNonNumericLastActiveTimestamp() {
        assertNull(userWithLastActiveTimestamp("yesterday").lastActiveTimestamp)
    }

    private fun userWithLastActiveTimestamp(value: Any): User =
        dataSyncUser(mapOf("custom" to mapOf(LAST_ACTIVE_TIMESTAMP to value))).toUser(chat)

    @Test
    fun sortOnUpdatedMapsToUpdatedAt() {
        assertEquals(PNDataSyncSortField("updatedAt", ascending = true), PNSortKey.PNAsc(PNKey.UPDATED).toDataSyncSortField())
        assertEquals(PNDataSyncSortField("updatedAt", ascending = false), PNSortKey.PNDesc(PNKey.UPDATED).toDataSyncSortField())
    }

    @Test
    fun sortOnOtherKeysKeepsTheFieldNameAndDirection() {
        listOf(PNKey.ID to "id", PNKey.NAME to "name", PNKey.TYPE to "type", PNKey.STATUS to "status").forEach { (key, property) ->
            assertEquals(PNDataSyncSortField(property, ascending = true), PNSortKey.PNAsc(key).toDataSyncSortField())
            assertEquals(PNDataSyncSortField(property, ascending = false), PNSortKey.PNDesc(key).toDataSyncSortField())
        }
    }
}
