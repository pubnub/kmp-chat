package com.pubnub.chat.internal.metadata

import com.pubnub.api.models.consumer.datasync.PNDataSyncSortField
import com.pubnub.api.models.consumer.datasync.entity.PNJsonPatchOperation
import com.pubnub.api.models.consumer.datasync.user.PNDataSyncUser
import com.pubnub.api.models.consumer.objects.PNKey
import com.pubnub.api.models.consumer.objects.PNSortKey
import com.pubnub.chat.User
import com.pubnub.chat.internal.ChatInternal
import com.pubnub.chat.internal.LAST_ACTIVE_TIMESTAMP
import com.pubnub.chat.internal.UserImpl
import com.pubnub.kmp.CustomObject
import tryLong

internal const val DATA_SYNC_USER_CLASS_VERSION = 1

private const val OP_ADD = "add"
private const val PAYLOAD_NAME = "name"
private const val PAYLOAD_EXTERNAL_ID = "externalId"
private const val PAYLOAD_PROFILE_URL = "profileUrl"
private const val PAYLOAD_EMAIL = "email"
private const val PAYLOAD_CUSTOM = "custom"
private const val PAYLOAD_TYPE = "type"
private const val SORT_UPDATED_AT = "updatedAt"

/**
 * User values to write. A null value means "leave unchanged" in a patch and "absent" on create.
 */
internal class DataSyncUserFields(
    val name: String?,
    val externalId: String?,
    val profileUrl: String?,
    val email: String?,
    val custom: CustomObject?,
    val type: String?,
    val status: String?,
) {
    private fun payloadEntries(): List<Pair<String, Any>> = listOfNotNull(
        name?.let { PAYLOAD_NAME to it },
        externalId?.let { PAYLOAD_EXTERNAL_ID to it },
        profileUrl?.let { PAYLOAD_PROFILE_URL to it },
        email?.let { PAYLOAD_EMAIL to it },
        custom?.let { PAYLOAD_CUSTOM to it },
        type?.let { PAYLOAD_TYPE to it },
    )

    val hasPayloadFields: Boolean get() = payloadEntries().isNotEmpty()

    fun toPayload(): Map<String, Any> = payloadEntries().toMap()

    fun toPatchOperations(): List<PNJsonPatchOperation> =
        payloadEntries().map { (field, value) -> PNJsonPatchOperation(op = OP_ADD, path = "/payload/$field", value = value) } +
            statusOperation()

    fun toWholePayloadPatchOperations(): List<PNJsonPatchOperation> =
        listOf(PNJsonPatchOperation(op = OP_ADD, path = "/payload", value = toPayload())) + statusOperation()

    private fun statusOperation(): List<PNJsonPatchOperation> =
        listOfNotNull(status?.let { PNJsonPatchOperation(op = OP_ADD, path = "/status", value = it) })
}

internal fun User.UpdatableValues.toDataSyncUserFields() = DataSyncUserFields(
    name = name,
    externalId = externalId,
    profileUrl = profileUrl,
    email = email,
    custom = custom,
    type = type,
    status = status,
)

internal fun PNDataSyncUser.toUser(chat: ChatInternal): User {
    val custom = (payload?.get(PAYLOAD_CUSTOM) as? Map<*, *>)
        ?.entries
        ?.associate { (key, value) -> key.toString() to value }

    return UserImpl(
        chat = chat,
        id = id,
        name = payload?.get(PAYLOAD_NAME) as? String,
        externalId = payload?.get(PAYLOAD_EXTERNAL_ID) as? String,
        profileUrl = payload?.get(PAYLOAD_PROFILE_URL) as? String,
        email = payload?.get(PAYLOAD_EMAIL) as? String,
        custom = custom,
        status = status,
        type = payload?.get(PAYLOAD_TYPE) as? String,
        updated = updatedAt,
        eTag = eTag,
        lastActiveTimestamp = custom?.get(LAST_ACTIVE_TIMESTAMP)?.tryLong(),
    )
}

internal fun PNSortKey<PNKey>.toDataSyncSortField(): PNDataSyncSortField {
    val property = when (val field = toSortParameter().substringBefore(':')) {
        PNKey.UPDATED.fieldName -> SORT_UPDATED_AT
        else -> field
    }
    return PNDataSyncSortField(property = property, ascending = this !is PNSortKey.PNDesc)
}
