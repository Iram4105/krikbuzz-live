// Run against a live server: node --test tests/contract.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';

const BASE = process.env.BASE_URL || 'http://localhost:8080';
const M = `${BASE}/api/matches/demo`;
const call = async (url, body, token) => {
  const res = await fetch(url, {
    method: body ? 'POST' : 'GET',
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }) },
    body: body && JSON.stringify(body),
  });
  return { status: res.status, data: await res.json() };
};
const newFan = async () => (await call(`${BASE}/api/auth/signup`,
  { email: `t${Date.now()}${Math.random().toString(36).slice(2)}@test.dev`, password: 'secret123', name: 'Tester' })).data;

test('health', async () => assert.deepEqual((await call(`${BASE}/api/health`)).data, { status: 'ok' }));

test('signup never grants admin; simulate is 401 then 403', async () => {
  const fan = await newFan();
  assert.equal(fan.user.role, 'fan');
  assert.equal((await call(`${M}/simulate`, {})).status, 401);
  assert.equal((await call(`${M}/simulate`, {}, fan.token)).status, 403);
});

test('balls after since are ascending', async () => {
  const [match] = (await call(`${BASE}/api/matches`)).data.filter((m) => m.id === 'demo');
  const since = Math.max(0, match.lastSeq - 10);
  const seqs = (await call(`${M}/balls?since=${since}`)).data.balls.map((b) => b.seq);
  assert.ok(seqs.every((s, i) => s > since && (i === 0 || s > seqs[i - 1])));
});

test('websocket replays without gaps or duplicates, then goes live', async () => {
  const [match] = (await call(`${BASE}/api/matches`)).data.filter((m) => m.id === 'demo');
  const since = Math.max(0, match.lastSeq - 5);
  const ws = new WebSocket(`${BASE.replace('http', 'ws')}/ws?matchId=demo&since=${since}`);
  const seqs = [];
  await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('timed out')), 20000);
    ws.onmessage = (e) => {
      const f = JSON.parse(e.data);
      if (f.type === 'ball') seqs.push(f.seq);
      if (seqs.length === 8) { clearTimeout(timer); resolve(); }
    };
  });
  ws.close();
  assert.deepEqual(seqs, seqs.map((_, i) => since + 1 + i));
});

test('one prediction per over', async () => {
  const fan = await newFan();
  const [match] = (await call(`${BASE}/api/matches`)).data.filter((m) => m.id === 'demo');
  const body = { innings: match.innings + 1, over: 0, bucket: '6-10' };
  assert.equal((await call(`${M}/predictions`, body, fan.token)).status, 200);
  assert.equal((await call(`${M}/predictions`, body, fan.token)).status, 409);
});

test('abuse is 422', async () => {
  const fan = await newFan();
  assert.equal((await call(`${M}/chat`, { text: 'you are an idiot' }, fan.token)).status, 422);
});

test('sixth message in 10s is 429', async () => {
  const fan = await newFan();
  const results = await Promise.all([1, 2, 3, 4, 5, 6].map((i) => call(`${M}/chat`, { text: `come on ${i}` }, fan.token)));
  assert.equal(results.filter((r) => r.status === 429).length, 1);
});

test('ask refuses what the data cannot answer', async () => {
  const { data } = await call(`${M}/ask`, { question: 'How many sixes has Kohli hit in his career?' });
  assert.match(data.answer, /can't answer/);
});

test('concurrent predictions create exactly one pick per fan and over', async () => {
  const fan = await newFan();
  const [match] = (await call(`${BASE}/api/matches`)).data.filter((m) => m.id === 'demo');
  // A future innings opening is a valid prediction window and avoids racing
  // the continuously advancing demo over during this concurrency test.
  const body = { innings: match.innings + 1, over: 0, bucket: '11+' };
  const results = await Promise.all(
    Array.from({ length: 20 }, () => call(`${M}/predictions`, body, fan.token))
  );
  assert.equal(results.filter((r) => r.status === 200).length, 1);
  assert.equal(results.filter((r) => r.status === 409).length, 19);
});
