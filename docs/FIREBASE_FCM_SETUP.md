# Firebase Cloud Messaging (FCM) Push Notification Setup

FriendBook Messenger already creates Android notification channels (`friendbook_messages` and `friendbook_social_calls`), requests `POST_NOTIFICATIONS` on Android 13+, and posts local alerts when Supabase Realtime delivers new events while the app is running.

To receive **background / killed-app push notifications**, complete the following steps:

1. Create a Firebase project at https://console.firebase.google.com and register an Android app with package name `com.aistudio.friendbook.mxsrkp`.
2. Download `google-services.json` and place it inside `app/google-services.json`.
3. Add `firebase-messaging` to `app/build.gradle.kts`, implement a `FirebaseMessagingService` to upload the device token to `profiles.fcm_token`, and display notifications matching channels `friendbook_messages` / `friendbook_social_calls`.
4. **Server-Side Delivery (Never ship private keys in the APK)**:
   - Generate a Firebase Admin service account JSON key (Project Settings -> Service Accounts).
   - Deploy `supabase/edge-functions/send-push-notification/index.ts` using the Supabase CLI:
     ```bash
     supabase secrets set FCM_PROJECT_ID=your-firebase-project-id
     supabase secrets set FCM_SERVICE_ACCOUNT_JSON='{"type":"service_account",...}'
     supabase functions deploy send-push-notification
     ```
   - Wire OAuth2 token exchange inside the Edge Function so it sends messages to:
     `https://fcm.googleapis.com/v1/projects/<FCM_PROJECT_ID>/messages:send`.
