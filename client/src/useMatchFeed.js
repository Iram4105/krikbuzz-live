import { useEffect, useState } from 'react';
import { api } from './api';

const CACHE = 'krikbuzz-feed-';
const KEEP = 60;

function readCache(id) {
  try { return JSON.parse(localStorage.getItem(CACHE + id)) || []; } catch { return []; }
}

// Balls are keyed by seq, so replayed and live copies never duplicate.
const merge = (old, incoming) => {
  const bySeq = new Map(old.map((b) => [b.seq, b]));
  incoming.forEach((b) => bySeq.set(b.seq, { ...bySeq.get(b.seq), ...b }));
  return [...bySeq.values()].sort((a, b) => a.seq - b.seq).slice(-KEEP);
};

export function useMatchFeed(matchId) {
  const [balls, setBalls] = useState(() => readCache(matchId));
  const [messages, setMessages] = useState([]);
  const [leaderboard, setLeaderboard] = useState([]);
  const [status, setStatus] = useState('connecting');

  useEffect(() => {
    let socket, timer, stopped = false, delay = 500, lastSeq = 0;

    const addMessages = (list) => setMessages((old) =>
      [...new Map([...old, ...list].map((m) => [m.id, m])).values()].sort((a, b) => a.at - b.at).slice(-100));

    async function connect() {
      try {
        if (!lastSeq) {
          const match = (await api('/matches')).find((m) => m.id === matchId);
          lastSeq = Math.max(0, (match?.lastSeq || 0) - KEEP);
        }
        const [chat, board] = await Promise.all([
          api(`/matches/${matchId}/chat`), api(`/matches/${matchId}/leaderboard`)]);
        addMessages(chat.messages);
        setLeaderboard(board.leaderboard);
      } catch {
        return retry();
      }
      if (stopped) return;
      const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
      socket = new WebSocket(`${scheme}://${location.host}/ws?matchId=${matchId}&since=${lastSeq}`);
      socket.onopen = () => { delay = 500; setStatus('live'); };
      socket.onmessage = (event) => {
        const frame = JSON.parse(event.data);
        if (frame.type === 'ball') {
          if (frame.seq <= lastSeq) return;
          lastSeq = frame.seq;
          setBalls((old) => merge(old, [frame.ball]));
        } else if (frame.type === 'commentary') {
          setBalls((old) => old.map((b) => (b.seq === frame.seq ? { ...b, commentary: frame.commentary } : b)));
        } else if (frame.type === 'chat') {
          addMessages([frame.message]);
        } else if (frame.type === 'leaderboard') {
          setLeaderboard(frame.leaderboard);
        }
      };
      socket.onclose = retry;
    }

    function retry() {
      if (stopped) return;
      setStatus(navigator.onLine ? 'reconnecting' : 'offline');
      timer = setTimeout(connect, delay);
      delay = Math.min(delay * 2, 8000);
    }

    connect();
    return () => { stopped = true; clearTimeout(timer); socket?.close(); };
  }, [matchId]);

  useEffect(() => {
    try { localStorage.setItem(CACHE + matchId, JSON.stringify(balls)); } catch { /* storage full or blocked */ }
  }, [balls, matchId]);

  return { balls, messages, leaderboard, status };
}
