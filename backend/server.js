'use strict';

const crypto = require('node:crypto');
const http = require('node:http');
const express = require('express');
const { WebSocketServer, WebSocket } = require('ws');

const PORT = Number(process.env.PORT || 10000);
const MAX_ROOM_SIZE = 8;
const ROOM_TTL_MS = 12 * 60 * 60 * 1000;
const MAX_MESSAGE_BYTES = 64 * 1024;
const ALLOWED_EVENTS = new Set([
  'FRIEND_PULSE', 'NOW_PLAYING_SYNC', 'WATCH_PARTY_SYNC', 'MULTIPLAYER_MINI_GAME'
]);
const rooms = new Map();
const clients = new Map();

const app = express();
app.disable('x-powered-by');
app.get('/health', (_req, res) => res.json({
  ok: true,
  service: 'island-sync-relay',
  uptimeSeconds: Math.floor(process.uptime()),
  rooms: rooms.size,
  connectedClients: clients.size,
  timestamp: Date.now()
}));
app.get('/', (_req, res) => res.type('text/plain').send('Island Sync Relay is running.'));
const server = http.createServer(app);
const wss = new WebSocketServer({ server, maxPayload: MAX_MESSAGE_BYTES, perMessageDeflate: false });

function send(ws, value) {
  if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify(value));
}
function validCode(value) { return typeof value === 'string' && /^\d{6}$/.test(value); }
function clientId() { return crypto.randomUUID(); }
function cleanupRoom(room) {
  if (room.members.size === 0) rooms.delete(room.code);
}
function broadcast(room, value, except = null) {
  const message = JSON.stringify(value);
  for (const peer of room.members.values()) {
    if (peer !== except && peer.readyState === WebSocket.OPEN) peer.send(message);
  }
}
function makeRoom(ownerId, ws, displayName) {
  let code;
  do { code = String(crypto.randomInt(0, 1_000_000)).padStart(6, '0'); } while (rooms.has(code));
  const room = { code, createdAt: Date.now(), expiresAt: Date.now() + ROOM_TTL_MS, members: new Map(), state: new Map() };
  rooms.set(code, room);
  joinRoom(room, ownerId, ws, displayName);
  return room;
}
function joinRoom(room, id, ws, displayName) {
  if (room.members.size >= MAX_ROOM_SIZE) throw new Error('ROOM_FULL');
  const member = { id, name: displayName.slice(0, 48), joinedAt: Date.now() };
  room.members.set(id, ws);
  clients.set(ws, { id, roomCode: room.code, member });
  ws.isAlive = true;
  send(ws, { type: 'ROOM_JOINED', roomCode: room.code, clientId: id, members: [...room.members.keys()] });
  broadcast(room, { type: 'MEMBER_JOINED', member }, ws);
}
function eventPayloadValid(type, payload) {
  if (!payload || typeof payload !== 'object' || Array.isArray(payload)) return false;
  if (type === 'FRIEND_PULSE') return typeof payload.text === 'string' && payload.text.trim().length > 0 && payload.text.length <= 240;
  if (type === 'NOW_PLAYING_SYNC') return typeof payload.title === 'string' && payload.title.length <= 200 && Number.isFinite(payload.positionMs);
  if (type === 'WATCH_PARTY_SYNC') return ['PLAY', 'PAUSE', 'SEEK', 'DRIFT_CORRECTION', 'REACTION'].includes(payload.action);
  if (type === 'MULTIPLAYER_MINI_GAME') return typeof payload.game === 'string' && payload.game.length <= 32 && typeof payload.action === 'string' && payload.action.length <= 48;
  return false;
}
function handleMessage(ws, raw) {
  let message;
  try { message = JSON.parse(raw.toString()); } catch { return send(ws, { type: 'ERROR', code: 'BAD_JSON' }); }
  if (!message || typeof message.type !== 'string') return send(ws, { type: 'ERROR', code: 'BAD_MESSAGE' });
  const current = clients.get(ws);
  if (message.type === 'CREATE_ROOM') {
    if (current) return send(ws, { type: 'ERROR', code: 'ALREADY_IN_ROOM' });
    const name = typeof message.displayName === 'string' ? message.displayName.trim() : 'Island user';
    const room = makeRoom(clientId(), ws, name || 'Island user');
    return send(ws, { type: 'ROOM_CREATED', roomCode: room.code, expiresAt: room.expiresAt });
  }
  if (message.type === 'JOIN_ROOM') {
    if (current) return send(ws, { type: 'ERROR', code: 'ALREADY_IN_ROOM' });
    if (!validCode(message.roomCode)) return send(ws, { type: 'ERROR', code: 'INVALID_ROOM_CODE' });
    const room = rooms.get(message.roomCode);
    if (!room || room.expiresAt < Date.now()) return send(ws, { type: 'ERROR', code: 'ROOM_NOT_FOUND' });
    try { joinRoom(room, clientId(), ws, typeof message.displayName === 'string' ? message.displayName.trim() : 'Island user'); }
    catch (error) { return send(ws, { type: 'ERROR', code: error.message }); }
    return;
  }
  if (message.type === 'LEAVE_ROOM') return leave(ws, 'LEFT');
  if (ALLOWED_EVENTS.has(message.type)) {
    if (!current) return send(ws, { type: 'ERROR', code: 'NOT_IN_ROOM' });
    if (!eventPayloadValid(message.type, message.payload)) return send(ws, { type: 'ERROR', code: 'INVALID_EVENT_PAYLOAD' });
    const room = rooms.get(current.roomCode);
    const event = { type: message.type, payload: message.payload, from: current.id, sentAt: Date.now() };
    if (message.type !== 'FRIEND_PULSE') room.state.set(message.type, event);
    broadcast(room, event);
    return;
  }
  send(ws, { type: 'ERROR', code: 'UNKNOWN_TYPE' });
}
function leave(ws, reason = 'DISCONNECTED') {
  const current = clients.get(ws);
  if (!current) return;
  clients.delete(ws);
  const room = rooms.get(current.roomCode);
  if (room) {
    room.members.delete(current.id);
    broadcast(room, { type: 'MEMBER_LEFT', clientId: current.id, reason });
    cleanupRoom(room);
  }
}

wss.on('connection', (ws) => {
  ws.isAlive = true;
  ws.on('pong', () => { ws.isAlive = true; });
  ws.on('message', (data) => handleMessage(ws, data));
  ws.on('close', () => leave(ws));
  ws.on('error', () => leave(ws, 'SOCKET_ERROR'));
  send(ws, { type: 'HELLO', protocol: 1, serverTimestamp: Date.now() });
});
const heartbeat = setInterval(() => {
  for (const ws of wss.clients) {
    if (!ws.isAlive) { ws.terminate(); continue; }
    ws.isAlive = false;
    ws.ping();
  }
  const now = Date.now();
  for (const room of rooms.values()) if (room.expiresAt <= now) {
    broadcast(room, { type: 'ROOM_EXPIRED' });
    for (const peer of room.members.values()) peer.close(1000, 'ROOM_EXPIRED');
    rooms.delete(room.code);
  }
}, 25_000);

server.listen(PORT, '0.0.0.0', () => console.log(`Island Sync Relay listening on ${PORT}`));
function shutdown() {
  clearInterval(heartbeat);
  for (const ws of wss.clients) ws.close(1001, 'SERVER_SHUTDOWN');
  server.close(() => process.exit(0));
  setTimeout(() => process.exit(1), 8_000).unref();
}
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
