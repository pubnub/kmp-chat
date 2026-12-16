<!-- js-chat/README.md -->

# PubNub JavaScript Chat SDK (Kotlin Multiplatform Chat, JS Target)
**⚠️ NOTE:** This directory contains the **JavaScript/TypeScript artifacts** automatically generated from the KMP Kotlin code.
- **Don’t edit these `.ts` files directly.**
- If you want to change any logic, update the Kotlin sources in the root modules (e.g. `commonMain`, `jsMain`) and then run build task to regenerate the JS/TS output.

---


Chat SDK offers a set of handy methods to create your own feature-rich chat or add a chat to your existing application.

## Supported frameworks

Chat SDK is written in TypeScript and relies on the existing [JavaScript SDK](https://www.pubnub.com/docs/sdks/javascript). It's framework-agnostic and lets you build a chat app using any JavaScript-based framework, like:

- React
- React Native
- Vue
- Angular

## Features

Chat SDK offers a wide range of features to build direct, group, and public chats.

Explore these documentation sections for details:

- **Channels** - manage [channels](https://www.pubnub.com/docs/chat/chat-sdk/build/features/channels/create), [join](https://www.pubnub.com/docs/chat/chat-sdk/build/features/channels/join) or [leave](https://www.pubnub.com/docs/chat/chat-sdk/build/features/channels/leave) them, [invite](https://www.pubnub.com/docs/chat/chat-sdk/build/features/channels/invite) other chat members, or [reference channel names](https://www.pubnub.com/docs/chat/chat-sdk/build/features/channels/references) in messages through hashtags.
- **Users** - manage [users](https://www.pubnub.com/docs/chat/chat-sdk/build/features/users/create), track user's [presence](https://www.pubnub.com/docs/chat/chat-sdk/build/features/users/presence), [mention](https://www.pubnub.com/docs/chat/chat-sdk/build/features/users/mentions) users, manage [permissions](https://www.pubnub.com/docs/chat/chat-sdk/build/features/users/permissions) or [report](https://www.pubnub.com/docs/chat/chat-sdk/build/features/users/moderation) users for misbehaving.
- **Messages** - manage [messages](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/send-receive), add [reactions](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/reactions), [forward](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/forward) messages to others, [pin](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/pinned) them to channels, add [quotes](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/quotes) or [links](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/links), create [threads](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/threads) or send [files](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/files), [report](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/moderation) offensive messages, or shows users how many messages they missed while they were offline through [unread messages](https://www.pubnub.com/docs/chat/chat-sdk/build/features/messages/unread).

Also, add [typing indicators](https://www.pubnub.com/docs/chat/chat-sdk/build/features/typing-indicator), [push notifications](https://www.pubnub.com/docs/chat/chat-sdk/build/features/push-notifications), and more.

## Presence and connection lifecycle

An idle subscriber can still receive messages after disappearing from the online list.
By default, `Chat.init()` sends no periodic Presence heartbeats. If your keyset does not
count subscribe requests as heartbeats, configure a positive `heartbeatInterval` or set
`presenceTimeout` so the SDK calculates an interval. For example, `presenceTimeout: 60`
sets a 29-second heartbeat interval. Choose a timeout for your application: shorter
intervals send more requests. See [JavaScript configuration](https://www.pubnub.com/docs/sdks/javascript/api-reference/configuration).

- **Switching rooms:** Call the stop functions returned by `onMessageReceived()` and `onPresenceChanged()` for the old room.
- **Resuming:** Register a [connection status listener](https://www.pubnub.com/docs/chat/chat-sdk/build/features/connection-management) before calling `reconnectSubscriptions()`. Wait for `PN_CONNECTION_ONLINE` rather than treating promise resolution as proof of connectivity. If you need to recover missed messages, reconcile with channel history when Message Persistence is enabled.
- **Ending a session:** Call `chat.destroy()` while the client can still send requests. A closed tab or broken connection may prevent a leave request from reaching the service. Handle Presence timeouts as well as leave events.

## Samples

Test our TypeScript sample chat apps created in various JavaScript frameworks:

| Source code                                                                                 | Framework    | Description                                                                              |
| :------------------------------------------------------------------------------------------ | :----------- | :--------------------------------------------------------------------------------------- |
| [Direct chat](https://github.com/pubnub/js-chat/tree/master/samples/getting-started)        | React        | Basic 1:1 support chat letting you exchange messages between a user and a support agent. |
| [Group chat](https://github.com/pubnub/js-chat/tree/master/samples/react-native-group-chat) | React Native | Feature-full group chat letting you test most of the features offered by the Chat SDK.   |

## Tutorial
[Chat SDK Tutorial for React](https://www.pubnub.com/tutorials/chat-sdk-react/)

## Chat SDK docs

You'll find all the information about working with Chat SDK in the official [PubNub Chat SDK documentation](https://pubnub.com/docs/chat/chat-sdk/overview).
