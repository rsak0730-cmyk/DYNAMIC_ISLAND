'use strict';

const { spawn } = require('node:child_process');
const net = require('node:net');
const path = require('node:path');
const { once } = require('node:events');
const test = require('node:test');
const assert = require('node:assert/strict');
const WebSocket = require('ws');

async function freePort() {
  const server = net.createServer();
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const { port } = server.address();
  await new Promise((resolve, reject) => server.close(error => error ? reject(error) : resolve()));
  return port;
}

function waitForMessage(ws, predicate, timeoutMs = 3000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('Timed out waiting for WebSocket message')), timeoutMs);
    const onMessage = data => {
      const value = JSON.parse(data.toString());
      if (!predicate(value)) return;
      clearTimeout(timer);
      ws.off('message', onMessage);
      resolve(value);
    };
    ws.on('message', onMessage);
  });
}

function connect(url) {
  const ws = new WebSocket(url);
  const hello = waitForMessage(ws, message => message.type === 'HELLO');
  return once(ws, 'open').then(() => hello.then(message => ({ ws, hello: message })));
}

test('health and social room relay protocol', async t => {
  const port = await freePort();
  const child = spawn(process.execPath, [path.join(__dirname, '..', 'server.js')], {
    env: { ...process.env, PORT: String(port) },
    stdio: ['ignore', 'pipe', 'pipe']
  });
  let logs = '';
  child.stdout.on('data', chunk => { logs += chunk; });
  child.stderr.on('data', chunk => { logs += chunk; });
  t.after(async () => {
    if (child.exitCode === null) child.kill('SIGTERM');
    await Promise.race([once(child, 'exit'), new Promise(resolve => setTimeout(resolve, 2500))]);
  });

  const base = `http://127.0.0.1:${port}`;
  let health;
  for (let attempt = 0; attempt < 50; attempt += 1) {
    try {
      const response = await fetch(`${base}/health`);
      if (response.ok) { health = await response.json(); break; }
    } catch { /* wait for child startup */ }
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  assert.ok(health, `relay failed to start: ${logs}`);
  assert.equal(health.service, 'island-sync-relay');

  const ownerConnection = await connect(`ws://127.0.0.1:${port}`);
  const guestConnection = await connect(`ws://127.0.0.1:${port}`);
  const { ws: owner, hello } = ownerConnection;
  const { ws: guest } = guestConnection;
  t.after(() => { owner.close(); guest.close(); });
  assert.equal(hello.protocol, 1);
  owner.send(JSON.stringify({ type: 'CREATE_ROOM', displayName: 'Owner' }));
  const created = await waitForMessage(owner, message => message.type === 'ROOM_CREATED');
  assert.match(created.roomCode, /^\d{6}$/);

  guest.send(JSON.stringify({ type: 'JOIN_ROOM', roomCode: created.roomCode, displayName: 'Guest' }));
  const joined = await waitForMessage(guest, message => message.type === 'ROOM_JOINED');
  assert.equal(joined.roomCode, created.roomCode);
  const pulseAtOwner = waitForMessage(owner, message => message.type === 'FRIEND_PULSE');
  guest.send(JSON.stringify({ type: 'FRIEND_PULSE', payload: { text: 'Ready to play?' } }));
  assert.equal((await pulseAtOwner).payload.text, 'Ready to play?');

  const invalidAtGuest = waitForMessage(guest, message => message.type === 'ERROR');
  guest.send(JSON.stringify({ type: 'FRIEND_PULSE', payload: { text: '' } }));
  assert.equal((await invalidAtGuest).code, 'INVALID_EVENT_PAYLOAD');
  owner.close();
  guest.close();
});
