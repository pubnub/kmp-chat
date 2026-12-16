package com.pubnub.chat.user

import com.pubnub.api.models.consumer.objects.PNPage
import com.pubnub.chat.User

/**
 * Result of a users query.
 *
 * @property users Users on the current page.
 * @property next Page to pass to get the next page of results, or `null` if this is the last page.
 * @property prev Page to pass to get the previous page of results. Always `null` with
 *   [com.pubnub.chat.config.MetadataStorage.DATA_SYNC], which only supports forward paging.
 * @property total Number of users matching the query across all pages. Only available with
 *   [com.pubnub.chat.config.MetadataStorage.APP_CONTEXT]. With [com.pubnub.chat.config.MetadataStorage.DATA_SYNC]
 *   it is always `0`, because DataSync does not return a count. Use [next] to tell whether more pages exist.
 */
class GetUsersResponse(
    val users: List<User>,
    val next: PNPage.PNNext?,
    val prev: PNPage.PNPrev?,
    val total: Int,
)
