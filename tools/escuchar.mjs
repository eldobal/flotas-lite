// Escucha /topic/fleet y /topic/alerts como lo haría la app de un administrador. Sin dependencias (Node 22).
// Uso: node tools/escuchar.mjs <correo> <clave> [puerto]
// Solo habla con este equipo: así la clave nunca sale hacia otro servidor.
const [, , email, password, puertoPedido = '8080'] = process.argv;
const puerto = Number(puertoPedido);
if (!email || !password || !Number.isInteger(puerto) || puerto < 1 || puerto > 65535) {
  console.error('Uso: node tools/escuchar.mjs <correo> <clave> [puerto]');
  process.exit(1);
}
const base = `http://localhost:${puerto}`;

const login = await fetch(`${base}/api/auth/login`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ email, password }),
});
if (!login.ok) {
  console.error(`Login falló: ${login.status}`);
  process.exit(1);
}
const { accessToken } = await login.json();

const ws = new WebSocket(`${base.replace(/^http/, 'ws')}/ws`);
// Cada frame STOMP termina en el byte nulo: \0.
const frame = (comando, cabeceras = {}, cuerpo = '') =>
  `${comando}\n${Object.entries(cabeceras).map(([k, v]) => `${k}:${v}`).join('\n')}\n\n${cuerpo}\0`;

ws.onopen = () =>
  ws.send(frame('CONNECT', { 'accept-version': '1.2', host: 'localhost', Authorization: `Bearer ${accessToken}` }));

ws.onmessage = ({ data }) => {
  for (const crudo of String(data).split('\0')) {
    const texto = crudo.replace(/^\n+/, ''); // los latidos llegan como saltos de línea
    if (!texto) continue;
    const [cabecera, ...cuerpo] = texto.split('\n\n');
    const [comando, ...lineas] = cabecera.split('\n');
    if (comando === 'CONNECTED') {
      console.log('conectado: escuchando /topic/fleet y /topic/alerts');
      ws.send(frame('SUBSCRIBE', { id: 'flota', destination: '/topic/fleet' }));
      ws.send(frame('SUBSCRIBE', { id: 'alertas', destination: '/topic/alerts' }));
    } else if (comando === 'MESSAGE') {
      const destino = lineas.find((l) => l.startsWith('destination:')).slice('destination:'.length);
      console.log(`[${destino}] ${cuerpo.join('\n\n')}`);
    } else if (comando === 'ERROR') {
      console.log(`ERROR del servidor: ${cuerpo.join('\n\n')}`);
    }
  }
};
ws.onclose = ({ code, reason }) => {
  console.log(`conexión cerrada (${code}) ${reason}`);
  process.exit(0);
};
ws.onerror = (e) => console.error('error de conexión:', e.message ?? e);
