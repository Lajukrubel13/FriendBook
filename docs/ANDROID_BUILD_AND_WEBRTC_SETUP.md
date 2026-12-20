# Android Build & WebRTC TURN Setup Guide

## 1. Connect Supabase Backend

1. Open your Supabase project -> **SQL Editor**.
2. Paste and execute the entire contents of `supabase/schema.sql`.
3. Confirm in **Database -> Replication** that `messages`, `conversations`, `conversation_members`, `friend_requests`, `notifications`, `calls`, and `profiles` are enabled for Realtime.
4. Open the **Secrets panel in AI Studio** and add:
   - `SUPABASE_URL` (e.g. `https://your-project-ref.supabase.co`)
   - `SUPABASE_ANON_KEY` (your public anon/publishable key)
   - `GOOGLE_WEB_CLIENT_ID` (optional, for Google Sign-In)
   - `TURN_SERVER_URL`, `TURN_USERNAME`, `TURN_CREDENTIAL` (optional, for WebRTC relay)

## 2. External TURN Service Requirement (WebRTC)

STUN (`stun:stun.l.google.com:19302`) resolves public IP addresses, but many mobile carrier networks use symmetric NATs where direct peer-to-peer WebRTC calls fail without a **TURN relay server**.

Recommended options:
- **Cloudflare Calls TURN** or **Metered TURN** (managed, generous free tier)
- Self-hosted **coturn** server on a VPS with TLS (`turns:turn.yourdomain.com:5349`)

Configure the relay credentials in AI Studio Secrets (`TURN_SERVER_URL`, `TURN_USERNAME`, `TURN_CREDENTIAL`). The client reads them safely through `SupabaseConfig.iceServers()`.

> Note: FriendBook currently implements **Supabase call signaling, permissions, controls, and call history**. To carry live peer-to-peer audio/video frames, add a native WebRTC peer engine (such as `io.getstream:stream-webrtc-android`), bind its `PeerConnection` offers/answers/ICE candidates to `SupabaseRealtimeClient.sendWebRtcSignal(...)`, and attach remote/local video tracks to `CallOverlayScreen`.

## 3. Build Installable APK or App Bundle (AAB)

- In AI Studio, use the export / APK / AAB build menu to generate a signed build.
- Or locally with Gradle (Java 17+ and Android SDK configured):
  ```bash
  ./gradlew :app:assembleDebug
  ./gradlew :app:bundleRelease
  ```
- Output paths:
  - Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
  - Release AAB: `app/build/outputs/bundle/release/app-release.aab`
