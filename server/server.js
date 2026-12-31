
const http = require("http");
const WebSocket = require("ws");
const { WebSocketServer } = WebSocket;

const rooms = new Map();

const server = http.createServer((req, res) => {
  if (req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    return res.end(JSON.stringify({ status: "ok", service: "MB TRANSFER relay" }));
  }
  res.writeHead(404);
  res.end("MB TRANSFER relay");
});

const wss = new WebSocketServer({
  server,
  maxPayload: 65536
});

wss.on("connection", (ws, req) => {
  const q = new URL(req.url, "http://localhost").searchParams;
  const id = q.get("id");
  const role = q.get("role");

  if (!/^[A-Z2-9]{8}$/.test(id || "")) {
    return ws.close(1008, "bad id");
  }

  ws.alive = true;
  ws.on("pong", () => { ws.alive = true; });
  ws.on("error", () => {});

  let room = rooms.get(id);

  if (role === "share") {
    if (room) return ws.close(1008, "id in use");
    room = { share: ws, recv: null, ok: false };
    rooms.set(id, room);
  } else if (role === "recv" && room && !room.recv) {
    room.recv = ws;
    room.ok = false;
    room.share.send("join");
  } else {
    return ws.close(1008, "unavailable");
  }

  ws.on("message", (data, binary) => {
    if (!binary && ws === room.share) {
      const message = data.toString();

      if (message === "approve" && room.recv) {
        room.ok = true;
        room.recv.send("approved");
      }

      if ((message === "reject" || message === "kick") && room.recv) {
        room.recv.close(1008, "removed by owner");
      }

      return;
    }

    if (binary && room.ok) {
      const peer = ws === room.share ? room.recv : room.share;
      if (!peer || peer.readyState !== WebSocket.OPEN) return;

      if (peer.bufferedAmount > 16000000) {
        return peer.close(1013, "too slow");
      }

      peer.send(data, { binary: true });
    }
  });

  ws.on("close", () => {
    if (ws === room.share) {
      rooms.delete(id);
      if (room.recv) room.recv.close(1000, "sharing stopped");
    } else if (ws === room.recv) {
      room.recv = null;
      room.ok = false;
      if (room.share.readyState === WebSocket.OPEN) {
        room.share.send("left");
      }
    }
  });
});

const timer = setInterval(() => {
  for (const room of rooms.values()) {
    for (const ws of [room.share, room.recv]) {
      if (!ws) continue;

      if (!ws.alive) {
        ws.terminate();
      } else {
        ws.alive = false;
        ws.ping();
      }
    }
  }
}, 30000);

server.listen(process.env.PORT || 10000, "0.0.0.0", () => {
  console.log("MB TRANSFER relay is running");
});

process.on("SIGTERM", () => {
  clearInterval(timer);
  server.close();
});
