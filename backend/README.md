# Island Sync Relay

Node.js/Express health API plus a `ws` room relay for Dynamic Island social sync. It supports six-digit room codes, bounded rooms, payload validation, WebSocket ping/pong liveness, room expiry, and relay events for friend pulses, now-playing metadata, watch-party controls/reactions, and mini-game state.

## Run locally

Requires Node.js 20 or newer.

```sh
cd backend
npm install
npm start
```

The HTTP service listens on `0.0.0.0:${PORT}` (default `10000`). Check `GET /health`. WebSocket clients connect to `ws://host:10000` locally or `wss://<render-service>.onrender.com` on Render.

## WebSocket protocol

Send JSON messages:

```json
{"type":"CREATE_ROOM","displayName":"Asha"}
{"type":"JOIN_ROOM","roomCode":"123456","displayName":"Asha"}
{"type":"FRIEND_PULSE","payload":{"text":"Free now","haptic":true,"chime":false}}
{"type":"NOW_PLAYING_SYNC","payload":{"title":"Track","artist":"Artist","coverColor":"#235577","playbackState":"PLAY","positionMs":18200,"serverTimestamp":1730000000000}}
{"type":"WATCH_PARTY_SYNC","payload":{"action":"PLAY","positionMs":18200}}
{"type":"WATCH_PARTY_SYNC","payload":{"action":"REACTION","emoji":"🔥"}}
{"type":"MULTIPLAYER_MINI_GAME","payload":{"game":"pong","action":"state","x":0.5,"y":0.3}}
{"type":"LEAVE_ROOM"}
```

The relay returns `HELLO`, `ROOM_CREATED`, and `ROOM_JOINED`, then broadcasts room events with `from` and `sentAt`. Supported watch actions are `PLAY`, `PAUSE`, `SEEK`, `DRIFT_CORRECTION`, and `REACTION`. Keep payloads small; maximum WebSocket message size is 64 KiB. Room codes are ephemeral in-memory relay state and rooms expire after 12 hours. The relay is not an authoritative identity system: production clients should authenticate users and authorize room membership before using it for private content.

## Deploy to Render

1. Push the repository to GitHub and create a Render Blueprint using `backend/render.yaml` (or create a Node web service with root directory `backend`).
2. Set `SUPABASE_URL` and `SUPABASE_ANON_KEY` to the project URL and public anon key from Supabase Project Settings → API. These values are not server secrets; never put a service-role key in the Android app.
3. Render supplies `PORT`; the blueprint's value is only a local/default fallback. Use the generated HTTPS/WSS Render URL in clients.
4. Verify `https://<service>.onrender.com/health`.

## Supabase persistence schema

Run `supabase_schema.sql` in the Supabase SQL Editor. It creates user profiles, room membership, status history, watch sessions, RLS policies, indexes, and a cleanup function. Database persistence is provisioned independently of this initial relay: the current relay's room membership and fan-out state live in process memory and reset on restart. For persistent production room state, clients should use Supabase Auth + RLS directly, or add an authenticated server-side persistence adapter backed by a separately protected service-role secret. Do not expose a service-role key to clients.

`cleanup_expired_friend_rooms()` can be scheduled using Supabase Cron if enabled on your project; the SQL function itself is also safe to invoke manually.
