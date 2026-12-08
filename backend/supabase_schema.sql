create extension if not exists pgcrypto;

create table if not exists public.users (
  id uuid primary key references auth.users(id) on delete cascade,
  display_name text not null default 'Island user' check (char_length(display_name) between 1 and 48),
  avatar_url text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.friend_rooms (
  id uuid primary key default gen_random_uuid(),
  room_code char(6) not null unique check (room_code ~ '^[0-9]{6}$'),
  owner_id uuid not null references public.users(id) on delete cascade,
  is_private boolean not null default true,
  expires_at timestamptz not null default (now() + interval '12 hours'),
  created_at timestamptz not null default now()
);

create table if not exists public.room_members (
  room_id uuid not null references public.friend_rooms(id) on delete cascade,
  user_id uuid not null references public.users(id) on delete cascade,
  joined_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  primary key (room_id, user_id)
);

create table if not exists public.status_history (
  id bigint generated always as identity primary key,
  room_id uuid not null references public.friend_rooms(id) on delete cascade,
  user_id uuid not null references public.users(id) on delete cascade,
  channel text not null check (channel in ('FRIEND_PULSE','NOW_PLAYING_SYNC','WATCH_PARTY_SYNC','MULTIPLAYER_MINI_GAME')),
  payload jsonb not null check (pg_column_size(payload) <= 32768),
  created_at timestamptz not null default now()
);

create table if not exists public.watch_sessions (
  id uuid primary key default gen_random_uuid(),
  room_id uuid not null references public.friend_rooms(id) on delete cascade,
  host_id uuid not null references public.users(id) on delete cascade,
  media_title text not null default '',
  media_artist text not null default '',
  playback_state text not null default 'PAUSE' check (playback_state in ('PLAY','PAUSE')),
  position_ms bigint not null default 0 check (position_ms >= 0),
  server_timestamp timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists friend_rooms_expiry_idx on public.friend_rooms(expires_at);
create index if not exists room_members_user_idx on public.room_members(user_id);
create index if not exists status_history_room_created_idx on public.status_history(room_id, created_at desc);
create index if not exists watch_sessions_room_idx on public.watch_sessions(room_id);

create or replace function public.touch_updated_at() returns trigger language plpgsql as $$
begin new.updated_at = now(); return new; end; $$;

drop trigger if exists users_touch_updated_at on public.users;
create trigger users_touch_updated_at before update on public.users for each row execute function public.touch_updated_at();
drop trigger if exists watch_sessions_touch_updated_at on public.watch_sessions;
create trigger watch_sessions_touch_updated_at before update on public.watch_sessions for each row execute function public.touch_updated_at();

create or replace function public.cleanup_expired_friend_rooms() returns integer language plpgsql security definer set search_path = public as $$
declare deleted_count integer;
begin
  delete from public.friend_rooms where expires_at <= now();
  get diagnostics deleted_count = row_count;
  return deleted_count;
end; $$;

alter table public.users enable row level security;
alter table public.friend_rooms enable row level security;
alter table public.room_members enable row level security;
alter table public.status_history enable row level security;
alter table public.watch_sessions enable row level security;

drop policy if exists users_select_self on public.users;
create policy users_select_self on public.users for select to authenticated using (id = auth.uid());
drop policy if exists users_insert_self on public.users;
create policy users_insert_self on public.users for insert to authenticated with check (id = auth.uid());
drop policy if exists users_update_self on public.users;
create policy users_update_self on public.users for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

drop policy if exists rooms_read_member on public.friend_rooms;
create policy rooms_read_member on public.friend_rooms for select to authenticated using (
  owner_id = auth.uid() or exists (select 1 from public.room_members m where m.room_id = id and m.user_id = auth.uid())
);
drop policy if exists rooms_create_self on public.friend_rooms;
create policy rooms_create_self on public.friend_rooms for insert to authenticated with check (owner_id = auth.uid());
drop policy if exists rooms_delete_owner on public.friend_rooms;
create policy rooms_delete_owner on public.friend_rooms for delete to authenticated using (owner_id = auth.uid());

drop policy if exists members_read_room on public.room_members;
create policy members_read_room on public.room_members for select to authenticated using (
  user_id = auth.uid() or exists (select 1 from public.room_members mine where mine.room_id = room_members.room_id and mine.user_id = auth.uid())
);
drop policy if exists members_join_self on public.room_members;
create policy members_join_self on public.room_members for insert to authenticated with check (user_id = auth.uid());
drop policy if exists members_leave_self on public.room_members;
create policy members_leave_self on public.room_members for delete to authenticated using (user_id = auth.uid());
drop policy if exists members_update_self on public.room_members;
create policy members_update_self on public.room_members for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists history_read_room on public.status_history;
create policy history_read_room on public.status_history for select to authenticated using (
  exists (select 1 from public.room_members m where m.room_id = status_history.room_id and m.user_id = auth.uid())
);
drop policy if exists history_insert_member on public.status_history;
create policy history_insert_member on public.status_history for insert to authenticated with check (
  user_id = auth.uid() and exists (select 1 from public.room_members m where m.room_id = status_history.room_id and m.user_id = auth.uid())
);

drop policy if exists watch_read_member on public.watch_sessions;
create policy watch_read_member on public.watch_sessions for select to authenticated using (
  exists (select 1 from public.room_members m where m.room_id = watch_sessions.room_id and m.user_id = auth.uid())
);
drop policy if exists watch_write_host on public.watch_sessions;
create policy watch_write_host on public.watch_sessions for all to authenticated using (host_id = auth.uid()) with check (
  host_id = auth.uid() and exists (select 1 from public.room_members m where m.room_id = watch_sessions.room_id and m.user_id = auth.uid())
);

-- Optional Realtime replication for clients that subscribe directly through Supabase.
do $$ begin
  alter publication supabase_realtime add table public.status_history;
exception when duplicate_object then null; when undefined_object then null;
end $$;
