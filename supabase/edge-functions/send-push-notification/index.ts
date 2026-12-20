// Supabase Edge Function: send-push-notification
// Delivers push notifications securely via Firebase Cloud Messaging HTTP v1 API.
// Deploy with: supabase functions deploy send-push-notification
// Required Supabase Secrets:
//   FCM_PROJECT_ID
//   FCM_SERVICE_ACCOUNT_JSON  (Server-side ONLY — never ship in the Android app)
//   SUPABASE_URL
//   SUPABASE_SERVICE_ROLE_KEY

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

interface PushPayload {
  recipient_user_id: string;
  title: string;
  body: string;
  type: "message" | "friend_request" | "friend_accepted" | "incoming_call" | "group_update";
  reference_id?: string;
}

serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }

  const authHeader = req.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) {
    return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401 });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const fcmProjectId = Deno.env.get("FCM_PROJECT_ID") ?? "";

  if (!supabaseUrl || !serviceRoleKey || !fcmProjectId) {
    return new Response(
      JSON.stringify({ error: "Server push secrets not configured." }),
      { status: 503 }
    );
  }

  const adminClient = createClient(supabaseUrl, serviceRoleKey);
  const callerToken = authHeader.replace("Bearer ", "");
  const { data: callerData, error: authErr } = await adminClient.auth.getUser(callerToken);
  if (authErr || !callerData.user) {
    return new Response(JSON.stringify({ error: "Invalid user token" }), { status: 401 });
  }

  const payload: PushPayload = await req.json();
  const { data: recipient } = await adminClient
    .from("profiles")
    .select("fcm_token")
    .eq("id", payload.recipient_user_id)
    .single();

  if (!recipient?.fcm_token) {
    return new Response(JSON.stringify({ sent: false, reason: "Recipient has no FCM token" }), {
      status: 200,
    });
  }

  // Exchange the FCM service account JWT for a short-lived OAuth2 access token using your
  // preferred Google Auth helper (e.g., npm:google-auth-library) before POSTing to:
  // https://fcm.googleapis.com/v1/projects/${fcmProjectId}/messages:send
  return new Response(
    JSON.stringify({
      sent: false,
      note: "Wire OAuth2 token exchange for FCM_SERVICE_ACCOUNT_JSON before enabling live push delivery. See docs/FIREBASE_FCM_SETUP.md.",
      target_channel: payload.type === "message" ? "messages" : "social_calls",
    }),
    { headers: { "Content-Type": "application/json" }, status: 200 }
  );
});
