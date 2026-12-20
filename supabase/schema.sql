-- =============================================================================
-- FriendBook Messenger — Complete Supabase PostgreSQL Schema & RLS Policies
-- =============================================================================
-- Run this script inside the Supabase Dashboard -> SQL Editor on a fresh project.
-- Security: Every table enforces Row Level Security (RLS). Never expose your
-- Supabase service_role key inside any mobile or web client.
-- =============================================================================

create extension if not exists "pgcrypto";

-- -----------------------------------------------------------------------------
-- 1. PROFILES
-- -----------------------------------------------------------------------------
create table if not exists public.profiles (
    id uuid primary key references auth.users (id) on delete cascade,
    unique_code text not null unique default ('FB-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8))),
    full_name text not null default '',
    username text not null unique check (char_length(username) between 3 and 32 and username ~ '^[a-z0-9._]+$'),
    avatar_url text,
    bio text not null default '' check (char_length(bio) <= 280),
    is_online boolean not null default false,
    last_seen timestamptz not null default now(),
    show_online_status boolean not null default true,
    show_last_seen boolean not null default true,
    allow_friend_requests boolean not null default true,
    fcm_token text,
    preferred_language text not null default 'en' check (preferred_language in ('en', 'bn')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists idx_profiles_full_name on public.profiles using gin (to_tsvector('simple', full_name));
create index if not exists idx_profiles_username_lower on public.profiles (lower(username));
create index if not exists idx_profiles_unique_code_upper on public.profiles (upper(unique_code));

-- Automatically create a profile row when a new auth user signs up
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    base_username text;
    candidate_username text;
begin
    base_username := lower(regexp_replace(coalesce(new.raw_user_meta_data->>'username', split_part(new.email, '@', 1)), '[^a-z0-9._]', '', 'g'));
    if char_length(base_username) < 3 then
        base_username := 'user' || substr(replace(new.id::text, '-', ''), 1, 6);
    end if;
    candidate_username := substr(base_username, 1, 24);
    if exists (select 1 from public.profiles where username = candidate_username) then
        candidate_username := substr(base_username, 1, 20) || '_' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 5);
    end if;

    insert into public.profiles (id, full_name, username, avatar_url)
    values (
        new.id,
        coalesce(nullif(new.raw_user_meta_data->>'full_name', ''), candidate_username),
        candidate_username,
        new.raw_user_meta_data->>'avatar_url'
    )
    on conflict (id) do nothing;

    return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row execute function public.handle_new_user();

-- -----------------------------------------------------------------------------
-- 2. BLOCKED USERS
-- -----------------------------------------------------------------------------
create table if not exists public.blocked_users (
    id uuid primary key default gen_random_uuid(),
    blocker_id uuid not null references public.profiles (id) on delete cascade,
    blocked_id uuid not null references public.profiles (id) on delete cascade,
    created_at timestamptz not null default now(),
    constraint no_self_block check (blocker_id <> blocked_id),
    constraint unique_block_pair unique (blocker_id, blocked_id)
);

create index if not exists idx_blocked_users_blocker on public.blocked_users (blocker_id);
create index if not exists idx_blocked_users_blocked on public.blocked_users (blocked_id);

-- -----------------------------------------------------------------------------
-- 3. FRIEND REQUESTS
-- -----------------------------------------------------------------------------
create table if not exists public.friend_requests (
    id uuid primary key default gen_random_uuid(),
    sender_id uuid not null references public.profiles (id) on delete cascade,
    receiver_id uuid not null references public.profiles (id) on delete cascade,
    status text not null default 'pending' check (status in ('pending', 'accepted', 'rejected', 'cancelled')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint no_self_friend_request check (sender_id <> receiver_id)
);

-- Prevent duplicate pending friend requests in either direction
create unique index if not exists idx_friend_requests_unique_pending
    on public.friend_requests (least(sender_id, receiver_id), greatest(sender_id, receiver_id))
    where status = 'pending';

create index if not exists idx_friend_requests_receiver on public.friend_requests (receiver_id, status);
create index if not exists idx_friend_requests_sender on public.friend_requests (sender_id, status);

-- -----------------------------------------------------------------------------
-- 4. FRIENDSHIPS (canonical pair ordering user_a < user_b prevents duplicates)
-- -----------------------------------------------------------------------------
create table if not exists public.friendships (
    id uuid primary key default gen_random_uuid(),
    user_a uuid not null references public.profiles (id) on delete cascade,
    user_b uuid not null references public.profiles (id) on delete cascade,
    created_at timestamptz not null default now(),
    constraint canonical_friendship_pair check (user_a < user_b),
    constraint unique_friendship_pair unique (user_a, user_b)
);

create index if not exists idx_friendships_user_a on public.friendships (user_a);
create index if not exists idx_friendships_user_b on public.friendships (user_b);

-- -----------------------------------------------------------------------------
-- 5. CONVERSATIONS & MEMBERS
-- -----------------------------------------------------------------------------
create table if not exists public.conversations (
    id uuid primary key default gen_random_uuid(),
    is_group boolean not null default false,
    name text check (name is null or char_length(name) <= 100),
    photo_url text,
    created_by uuid not null references public.profiles (id) on delete set null,
    direct_key text unique, -- format 'min_uuid:max_uuid' for 1:1 chats
    last_message_text text,
    last_message_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists idx_conversations_last_message_at on public.conversations (last_message_at desc nulls last);

create table if not exists public.conversation_members (
    id uuid primary key default gen_random_uuid(),
    conversation_id uuid not null references public.conversations (id) on delete cascade,
    user_id uuid not null references public.profiles (id) on delete cascade,
    role text not null default 'member' check (role in ('admin', 'member')),
    joined_at timestamptz not null default now(),
    last_read_at timestamptz not null default now(),
    is_muted boolean not null default false,
    constraint unique_conversation_member unique (conversation_id, user_id)
);

create index if not exists idx_conv_members_user on public.conversation_members (user_id);
create index if not exists idx_conv_members_conv on public.conversation_members (conversation_id);

-- -----------------------------------------------------------------------------
-- 6. MESSAGES
-- -----------------------------------------------------------------------------
create table if not exists public.messages (
    id uuid primary key default gen_random_uuid(),
    conversation_id uuid not null references public.conversations (id) on delete cascade,
    sender_id uuid not null references public.profiles (id) on delete cascade,
    content text not null default '' check (char_length(content) <= 4000),
    message_type text not null default 'text' check (message_type in ('text', 'image', 'video', 'audio', 'document', 'system')),
    reply_to_id uuid references public.messages (id) on delete set null,
    status text not null default 'sent' check (status in ('sent', 'delivered', 'seen')),
    edited_at timestamptz,
    deleted_at timestamptz,
    created_at timestamptz not null default now()
);

create index if not exists idx_messages_conversation_created on public.messages (conversation_id, created_at desc);
create index if not exists idx_messages_sender on public.messages (sender_id);

-- Update parent conversation summary on new message
create or replace function public.update_conversation_last_message()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    preview text;
begin
    preview := case new.message_type
        when 'image' then 'Photo'
        when 'video' then 'Video'
        when 'audio' then 'Voice message'
        when 'document' then 'Document'
        else left(new.content, 120)
    end;

    update public.conversations
    set last_message_text = preview,
        last_message_at = new.created_at,
        updated_at = now()
    where id = new.conversation_id;

    return new;
end;
$$;

drop trigger if exists trg_update_conversation_last_message on public.messages;
create trigger trg_update_conversation_last_message
    after insert on public.messages
    for each row execute function public.update_conversation_last_message();

-- -----------------------------------------------------------------------------
-- 7. MESSAGE ATTACHMENTS
-- -----------------------------------------------------------------------------
create table if not exists public.message_attachments (
    id uuid primary key default gen_random_uuid(),
    message_id uuid not null references public.messages (id) on delete cascade,
    storage_bucket text not null check (storage_bucket in ('chat-media', 'chat-documents')),
    storage_path text not null,
    file_name text not null,
    mime_type text not null,
    file_size_bytes bigint not null default 0 check (file_size_bytes >= 0),
    duration_ms integer,
    created_at timestamptz not null default now()
);

create index if not exists idx_attachments_message on public.message_attachments (message_id);

-- -----------------------------------------------------------------------------
-- 8. NOTIFICATIONS
-- -----------------------------------------------------------------------------
create table if not exists public.notifications (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles (id) on delete cascade,
    actor_id uuid references public.profiles (id) on delete set null,
    type text not null check (type in ('message', 'friend_request', 'friend_accepted', 'incoming_call', 'group_update', 'system')),
    title text not null,
    body text not null,
    reference_id uuid,
    is_read boolean not null default false,
    created_at timestamptz not null default now()
);

create index if not exists idx_notifications_user_created on public.notifications (user_id, created_at desc);
create index if not exists idx_notifications_unread on public.notifications (user_id) where is_read = false;

-- -----------------------------------------------------------------------------
-- 9. CALLS (WebRTC Signaling & Call History)
-- -----------------------------------------------------------------------------
create table if not exists public.calls (
    id uuid primary key default gen_random_uuid(),
    conversation_id uuid references public.conversations (id) on delete set null,
    caller_id uuid not null references public.profiles (id) on delete cascade,
    callee_id uuid not null references public.profiles (id) on delete cascade,
    call_type text not null check (call_type in ('audio', 'video')),
    status text not null default 'ringing' check (status in ('ringing', 'accepted', 'rejected', 'ended', 'missed', 'busy')),
    sdp_offer text,
    sdp_answer text,
    started_at timestamptz,
    ended_at timestamptz,
    duration_seconds integer not null default 0 check (duration_seconds >= 0),
    created_at timestamptz not null default now(),
    constraint no_self_call check (caller_id <> callee_id)
);

create index if not exists idx_calls_caller on public.calls (caller_id, created_at desc);
create index if not exists idx_calls_callee on public.calls (callee_id, created_at desc);

-- -----------------------------------------------------------------------------
-- 10. REPORTS
-- -----------------------------------------------------------------------------
create table if not exists public.reports (
    id uuid primary key default gen_random_uuid(),
    reporter_id uuid not null references public.profiles (id) on delete cascade,
    reported_user_id uuid not null references public.profiles (id) on delete cascade,
    reason text not null check (char_length(reason) between 3 and 100),
    details text check (details is null or char_length(details) <= 1000),
    status text not null default 'open' check (status in ('open', 'reviewed', 'resolved', 'dismissed')),
    created_at timestamptz not null default now(),
    constraint no_self_report check (reporter_id <> reported_user_id)
);

-- =============================================================================
-- SECURITY DEFINER HELPERS
-- =============================================================================

create or replace function public.is_conversation_member(p_conversation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.conversation_members
        where conversation_id = p_conversation_id
          and user_id = auth.uid()
    );
$$;

create or replace function public.is_conversation_admin(p_conversation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.conversation_members
        where conversation_id = p_conversation_id
          and user_id = auth.uid()
          and role = 'admin'
    );
$$;

create or replace function public.is_blocked_between(p_user_1 uuid, p_user_2 uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.blocked_users
        where (blocker_id = p_user_1 and blocked_id = p_user_2)
           or (blocker_id = p_user_2 and blocked_id = p_user_1)
    );
$$;

-- Atomically accept a friend request and insert canonical friendship + notification
create or replace function public.accept_friend_request(p_request_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_req record;
    v_a uuid;
    v_b uuid;
begin
    select * into v_req
    from public.friend_requests
    where id = p_request_id
      and receiver_id = auth.uid()
      and status = 'pending';

    if not found then
        raise exception 'Friend request not found or not pending';
    end if;

    update public.friend_requests
    set status = 'accepted', updated_at = now()
    where id = p_request_id;

    v_a := least(v_req.sender_id, v_req.receiver_id);
    v_b := greatest(v_req.sender_id, v_req.receiver_id);

    insert into public.friendships (user_a, user_b)
    values (v_a, v_b)
    on conflict (user_a, user_b) do nothing;

    insert into public.notifications (user_id, actor_id, type, title, body, reference_id)
    values (
        v_req.sender_id,
        auth.uid(),
        'friend_accepted',
        'Friend Request Accepted',
        'Your friend request was accepted.',
        p_request_id
    );
end;
$$;

-- Safely create or return an existing 1:1 conversation
create or replace function public.get_or_create_direct_conversation(p_other_user_id uuid)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_key text;
    v_conv_id uuid;
begin
    if v_me is null then
        raise exception 'Not authenticated';
    end if;
    if v_me = p_other_user_id then
        raise exception 'Cannot message yourself';
    end if;
    if public.is_blocked_between(v_me, p_other_user_id) then
        raise exception 'Cannot start conversation due to block settings';
    end if;

    v_key := least(v_me, p_other_user_id)::text || ':' || greatest(v_me, p_other_user_id)::text;

    select id into v_conv_id from public.conversations where direct_key = v_key;
    if found then
        return v_conv_id;
    end if;

    insert into public.conversations (is_group, created_by, direct_key)
    values (false, v_me, v_key)
    returning id into v_conv_id;

    insert into public.conversation_members (conversation_id, user_id, role)
    values
        (v_conv_id, v_me, 'admin'),
        (v_conv_id, p_other_user_id, 'member')
    on conflict (conversation_id, user_id) do nothing;

    return v_conv_id;
end;
$$;

-- Allow an authenticated user to permanently delete their own account
create or replace function public.delete_my_account()
returns void
language plpgsql
security definer
set search_path = public, auth
as $$
declare
    v_uid uuid := auth.uid();
begin
    if v_uid is null then
        raise exception 'Not authenticated';
    end if;
    delete from auth.users where id = v_uid;
end;
$$;

-- =============================================================================
-- ROW LEVEL SECURITY (RLS) POLICIES
-- =============================================================================

alter table public.profiles enable row level security;
alter table public.blocked_users enable row level security;
alter table public.friend_requests enable row level security;
alter table public.friendships enable row level security;
alter table public.conversations enable row level security;
alter table public.conversation_members enable row level security;
alter table public.messages enable row level security;
alter table public.message_attachments enable row level security;
alter table public.notifications enable row level security;
alter table public.calls enable row level security;
alter table public.reports enable row level security;

-- PROFILES: Authenticated users can discover profiles that haven't blocked them; edit only own
create policy "profiles_select_authenticated" on public.profiles
    for select to authenticated
    using (not public.is_blocked_between(auth.uid(), id) or id = auth.uid());

create policy "profiles_insert_own" on public.profiles
    for insert to authenticated
    with check (auth.uid() = id);

create policy "profiles_update_own" on public.profiles
    for update to authenticated
    using (auth.uid() = id)
    with check (auth.uid() = id);

-- BLOCKED USERS: Users see and manage only their own block list
create policy "blocked_select_own" on public.blocked_users
    for select to authenticated
    using (auth.uid() = blocker_id);

create policy "blocked_insert_own" on public.blocked_users
    for insert to authenticated
    with check (auth.uid() = blocker_id and blocker_id <> blocked_id);

create policy "blocked_delete_own" on public.blocked_users
    for delete to authenticated
    using (auth.uid() = blocker_id);

-- FRIEND REQUESTS: Only sender or receiver can view/modify; blocked pairs disallowed
create policy "fr_select_participants" on public.friend_requests
    for select to authenticated
    using (auth.uid() = sender_id or auth.uid() = receiver_id);

create policy "fr_insert_sender" on public.friend_requests
    for insert to authenticated
    with check (
        auth.uid() = sender_id
        and sender_id <> receiver_id
        and status = 'pending'
        and not public.is_blocked_between(sender_id, receiver_id)
    );

create policy "fr_update_participants" on public.friend_requests
    for update to authenticated
    using (auth.uid() = sender_id or auth.uid() = receiver_id)
    with check (
        (auth.uid() = receiver_id and status in ('accepted', 'rejected'))
        or (auth.uid() = sender_id and status = 'cancelled')
    );

-- FRIENDSHIPS: Only the two friends can view or remove
create policy "friendships_select_own" on public.friendships
    for select to authenticated
    using (auth.uid() = user_a or auth.uid() = user_b);

create policy "friendships_delete_own" on public.friendships
    for delete to authenticated
    using (auth.uid() = user_a or auth.uid() = user_b);

-- CONVERSATIONS: Only members can view; authenticated creators can insert; admins update group metadata
create policy "conversations_select_member" on public.conversations
    for select to authenticated
    using (public.is_conversation_member(id));

create policy "conversations_insert_creator" on public.conversations
    for insert to authenticated
    with check (auth.uid() = created_by);

create policy "conversations_update_admin" on public.conversations
    for update to authenticated
    using (public.is_conversation_admin(id))
    with check (public.is_conversation_admin(id));

-- CONVERSATION MEMBERS: Members can view roster; admins can add/remove; users can leave
create policy "conv_members_select_member" on public.conversation_members
    for select to authenticated
    using (public.is_conversation_member(conversation_id));

create policy "conv_members_insert_admin_or_self_creator" on public.conversation_members
    for insert to authenticated
    with check (
        public.is_conversation_admin(conversation_id)
        or (user_id = auth.uid() and exists (
            select 1 from public.conversations c
            where c.id = conversation_id and c.created_by = auth.uid()
        ))
    );

create policy "conv_members_update_own" on public.conversation_members
    for update to authenticated
    using (user_id = auth.uid() or public.is_conversation_admin(conversation_id));

create policy "conv_members_delete_self_or_admin" on public.conversation_members
    for delete to authenticated
    using (user_id = auth.uid() or public.is_conversation_admin(conversation_id));

-- MESSAGES: Strictly private to conversation members
create policy "messages_select_member" on public.messages
    for select to authenticated
    using (public.is_conversation_member(conversation_id));

create policy "messages_insert_member" on public.messages
    for insert to authenticated
    with check (auth.uid() = sender_id and public.is_conversation_member(conversation_id));

create policy "messages_update_sender" on public.messages
    for update to authenticated
    using (auth.uid() = sender_id or public.is_conversation_member(conversation_id));

create policy "messages_delete_sender" on public.messages
    for delete to authenticated
    using (auth.uid() = sender_id);

-- MESSAGE ATTACHMENTS: Strictly linked to visible messages
create policy "attachments_select_member" on public.message_attachments
    for select to authenticated
    using (exists (
        select 1 from public.messages m
        where m.id = message_id and public.is_conversation_member(m.conversation_id)
    ));

create policy "attachments_insert_sender" on public.message_attachments
    for insert to authenticated
    with check (exists (
        select 1 from public.messages m
        where m.id = message_id and m.sender_id = auth.uid()
    ));

-- NOTIFICATIONS: Recipient reads/updates own; authenticated actors can insert for valid events
create policy "notifications_select_own" on public.notifications
    for select to authenticated
    using (auth.uid() = user_id);

create policy "notifications_insert_actor" on public.notifications
    for insert to authenticated
    with check (auth.uid() = actor_id and not public.is_blocked_between(auth.uid(), user_id));

create policy "notifications_update_own" on public.notifications
    for update to authenticated
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- CALLS: Only caller and callee can see or update signaling rows
create policy "calls_select_participants" on public.calls
    for select to authenticated
    using (auth.uid() = caller_id or auth.uid() = callee_id);

create policy "calls_insert_caller" on public.calls
    for insert to authenticated
    with check (
        auth.uid() = caller_id
        and caller_id <> callee_id
        and not public.is_blocked_between(caller_id, callee_id)
    );

create policy "calls_update_participants" on public.calls
    for update to authenticated
    using (auth.uid() = caller_id or auth.uid() = callee_id);

-- REPORTS: Users can submit and view only their own reports
create policy "reports_insert_own" on public.reports
    for insert to authenticated
    with check (auth.uid() = reporter_id and reporter_id <> reported_user_id);

create policy "reports_select_own" on public.reports
    for select to authenticated
    using (auth.uid() = reporter_id);

-- =============================================================================
-- SUPABASE STORAGE BUCKETS & POLICIES
-- =============================================================================

insert into storage.buckets (id, name, public)
values
    ('avatars', 'avatars', true),
    ('chat-media', 'chat-media', false),
    ('chat-documents', 'chat-documents', false)
on conflict (id) do nothing;

-- Avatars: public read, owner upload/update/delete under <uid>/...
create policy "avatars_public_read" on storage.objects
    for select using (bucket_id = 'avatars');

create policy "avatars_owner_write" on storage.objects
    for insert to authenticated
    with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);

create policy "avatars_owner_update" on storage.objects
    for update to authenticated
    using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);

-- Chat media & documents: private buckets, access restricted to conversation members
create policy "chat_files_member_read" on storage.objects
    for select to authenticated
    using (
        bucket_id in ('chat-media', 'chat-documents')
        and public.is_conversation_member(((storage.foldername(name))[1])::uuid)
    );

create policy "chat_files_member_upload" on storage.objects
    for insert to authenticated
    with check (
        bucket_id in ('chat-media', 'chat-documents')
        and public.is_conversation_member(((storage.foldername(name))[1])::uuid)
    );

-- =============================================================================
-- REALTIME PUBLICATION
-- =============================================================================
alter publication supabase_realtime add table public.messages;
alter publication supabase_realtime add table public.conversations;
alter publication supabase_realtime add table public.conversation_members;
alter publication supabase_realtime add table public.friend_requests;
alter publication supabase_realtime add table public.notifications;
alter publication supabase_realtime add table public.calls;
alter publication supabase_realtime add table public.profiles;
