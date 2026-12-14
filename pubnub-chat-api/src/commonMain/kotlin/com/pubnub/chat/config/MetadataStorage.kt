package com.pubnub.chat.config

/**
 * Specifies the backend used by the Chat SDK to store and read user, channel and membership metadata.
 */
enum class MetadataStorage {
    /**
     * Store metadata in App Context.
     */
    APP_CONTEXT,

    /**
     * Store metadata in DataSync. This is the default.
     */
    DATA_SYNC
}
