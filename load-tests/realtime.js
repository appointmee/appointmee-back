import ws from 'k6/ws';
import { check, sleep } from 'k6';

export const options = {
  scenarios: {
    realtime_connections: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 10),
      duration: __ENV.DURATION || '30s',
    },
  },
};

export default function () {
  const base = __ENV.WS_URL || 'ws://localhost:8080/ws';
  const token = __ENV.JWT;
  if (!token) return;

  const response = ws.connect(base, {
    headers: { Origin: __ENV.ORIGIN || 'http://localhost:4200' },
  }, (socket) => {
    socket.on('open', () => {
      socket.send(`CONNECT\naccept-version:1.2\nAuthorization:Bearer ${token}\n\n\0`);
      socket.send('SUBSCRIBE\nid:notifications\ndestination:/user/queue/notificaciones\n\n\0');
    });
    socket.setTimeout(() => socket.close(), 25000);
  });

  check(response, { 'WebSocket handshake aceptado': (r) => r && r.status === 101 });
  sleep(1);
}
