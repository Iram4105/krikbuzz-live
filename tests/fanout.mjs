// 50 clients: for each live ball, how long between the first and last client receiving it?
const BASE = process.env.BASE_URL || 'http://localhost:8080';
const CLIENTS = 50, BALLS = 5;
const match = (await (await fetch(`${BASE}/api/matches`)).json()).find((m) => m.id === 'demo');
const arrivals = new Map();

const sockets = Array.from({ length: CLIENTS }, (_, client) => {
  const ws = new WebSocket(`${BASE.replace('http', 'ws')}/ws?matchId=demo&since=${match.lastSeq}`);
  ws.onmessage = (e) => {
    const f = JSON.parse(e.data);
    if (f.type !== 'ball') return;
    if (!arrivals.has(f.seq)) arrivals.set(f.seq, new Map());
    arrivals.get(f.seq).set(client, performance.now());
  };
  return ws;
});

await new Promise((r) => setTimeout(r, (BALLS + 3) * 3000));
sockets.forEach((s) => s.close());

const complete = [...arrivals].filter(([, m]) => m.size === CLIENTS).slice(-BALLS);
const spreads = complete.map(([seq, m]) => {
  const spread = Math.max(...m.values()) - Math.min(...m.values());
  console.log(`seq ${seq}: ${m.size} clients, spread ${spread.toFixed(1)} ms`);
  return spread;
});
const ok = complete.length === BALLS && spreads.every((s) => s < 1000);
console.log(ok ? 'PASS' : 'FAIL');
process.exit(ok ? 0 : 1);
