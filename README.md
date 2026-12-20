# FriendBook Messenger

A native Android social messaging application built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**, connected to **Supabase** (Auth, PostgreSQL, Realtime, and Storage).

> Note on architecture: Because this project builds directly inside a native Android Gradle environment, FriendBook Messenger is implemented natively in Kotlin/Compose (no Capacitor WebView wrapper needed). It compiles directly into an Android APK or AAB with stronger performance and lower memory usage on budget Android smartphones.

## What Is Built & Ready

- **Blue & White Material 3 Design**: Custom adaptive launcher icon, bundled `Plus Jakarta Sans` and `Noto Sans Bengali` fonts, light/dark/system themes, and responsive layout (`NavigationBar` on phones, `NavigationRail` on tablets).
- **Bilingual Support (English & বাংলা)**: Instant live language switcher on the Auth screen and inside Settings, persisted via DataStore Preferences.
- **Real Supabase Auth Integration** (`/auth/v1/`):
  - Email & password sign-up and sign-in
  - Google Sign-In via Jetpack `CredentialManager` (`/auth/v1/token?grant_type=id_token`)
  - Forgot password recovery & email verification resend
  - Persistent session tokens with automatic refresh
  - Secure logout & permanent account deletion RPC (`delete_my_account`)
- **Complete 11-Table PostgreSQL Schema & RLS** (`supabase/schema.sql`):
  - `profiles`, `blocked_users`, `friend_requests`, `friendships`, `conversations`, `conversation_members`, `messages`, `message_attachments`, `notifications`, `calls`, `reports`
  - Storage buckets (`avatars`, `chat-media`, `chat-documents`) with RLS access restrictions
- **Real-Time Messaging & Groups**:
  - Phoenix Channels WebSocket client (`SupabaseRealtimeClient`) with heartbeat & exponential backoff reconnect
  - Typing indicators, online presence, unread counts, message deduplication, reply, edit, soft delete, delivered/seen status
  - Photo/Video uploads via zero-permission Android Photo Picker (`PickVisualMedia`)
  - Document uploads via Storage Access Framework (`OpenDocument`)
  - Voice note recording (`MediaRecorder`) with runtime `RECORD_AUDIO` permission
  - Group creation, member list, admin badges, add/remove members, leave group
- **Friend System & Safety**:
  - Live database search by name, `@username`, or unique `FB-XXXX` ID
  - Incoming requests, sent requests, cancel/reject/accept, remove friend, block/unblock, report account
- **Call Signaling & History**:
  - Real `calls` table signaling records, Realtime broadcast channel for SDP/ICE payloads, incoming/outgoing call overlay, mute/camera toggle/switch controls, duration timer, and call history
- **Settings & Diagnostics**:
  - Privacy toggles, notification preferences, language/theme switching, blocked users shortcut, and live **Test Connection** endpoint checker

## What Still Requires External Credentials / Setup

1. **Supabase Backend**: Create a project at https://supabase.com, run `supabase/schema.sql` in the SQL Editor, and set `SUPABASE_URL` and `SUPABASE_ANON_KEY` in the **AI Studio Secrets panel**. (Never put your `service_role` key in the client app.)
2. **Google Sign-In**: Create an OAuth 2.0 Web Client ID in Google Cloud Console, enable Google provider in Supabase Auth, add your Android package name (`com.aistudio.friendbook.mxsrkp`) + SHA-1 fingerprint, and set `GOOGLE_WEB_CLIENT_ID` in AI Studio Secrets.
3. **Live WebRTC Audio/Video Media Transport**: Call signaling and call history are wired through Supabase. Live peer-to-peer audio/video streaming requires adding a native WebRTC peer SDK (e.g., `stream-webrtc-android`) and configuring an external TURN relay (`TURN_SERVER_URL`, `TURN_USERNAME`, `TURN_CREDENTIAL`). See `docs/ANDROID_BUILD_AND_WEBRTC_SETUP.md`.
4. **Remote Push Notifications (FCM)**: See `docs/FIREBASE_FCM_SETUP.md` and `supabase/edge-functions/send-push-notification/index.ts`.
