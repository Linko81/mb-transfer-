const { WebSocketServer } = require('ws');
const rooms = new Map();
new WebSocketServer({ port: process.env.PORT || 8080, maxPayload: 65536 }).on('connection', (ws, req) => {
  const q = new URL(req.url, 'http://x').searchParams, id = q.get('id'), role = q.get('role');
  if (!/^[A-Z2-9]{8}$/.test(id || '')) return ws.close(1008, 'bad id');
  ws.alive = true; ws.on('pong', () => (ws.alive = true)); ws.on('error', () => {});
  let room = rooms.get(id);
  if (role === 'share') {
    if (room) return ws.close(1008, 'id in use');
    rooms.set(id, (room = { share: ws, recv: null, ok: false }));
  } else {
    if (role !== 'recv' || !room || room.recv) return ws.close(1008, 'unavailable');
    room.recv = ws; room.ok = false; room.share.send('join');
  }
  ws.on('message', (data, binary) => {
    if (!binary && ws === room.share && room.recv) {
      const t = data.toString();
      if (t === 'approve') { room.ok = true; room.recv.send('approved'); }
      if (t === 'reject' || t === 'kick') room.recv.close(1008, 'removed by owner');
    } else if (binary && room.ok) {
      const peer = ws === room.share ? room.recv : room.share;
      if (!peer) return;
      if (peer.bufferedAmount > 16e6) return peer.close(1013, 'too slow');
      peer.send(data);
    }
  });
  ws.on('close', () => {
    if (ws === room.share) { rooms.delete(id); room.recv?.close(1000, 'sharing stopped'); }
    else if (ws === room.recv) { room.recv = null; room.ok = false; if (room.share.readyState === 1) room.share.send('left'); }
  });
  ws.isServer = true;
}).on('connection', () => {});
setInterval(() => { for (const r of rooms.values()) for (const s of [r.share, r.recv]) if (s) { if (!s.alive) s.terminate(); else { s.alive = false; s.ping(); } } }, 30000);
