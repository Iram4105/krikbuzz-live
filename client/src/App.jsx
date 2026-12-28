import { useState } from 'react';
import { api } from './api';
import { useMatchFeed } from './useMatchFeed';

const MATCH = 'demo';
const TABS = ['Live', 'Predict', 'Chat', 'Ask'];
const overs = (legal) => `${Math.floor(legal / 6)}.${legal % 6}`;

function readSession() {
  try { return JSON.parse(localStorage.getItem('krikbuzz-session')); } catch { return null; }
}

export default function App() {
  const [session, setSession] = useState(readSession);
  const [tab, setTab] = useState('Live');
  const feed = useMatchFeed(MATCH);
  const last = feed.balls.at(-1);

  function save(next) {
    setSession(next);
    try {
      if (next) localStorage.setItem('krikbuzz-session', JSON.stringify(next));
      else localStorage.removeItem('krikbuzz-session');
    } catch { /* private mode */ }
  }

  // Expired tokens sign the user out; other errors are shown by the caller.
  async function send(path, body) {
    try {
      return await api(path, { body, token: session?.token });
    } catch (e) {
      if (e.status === 401) save(null);
      throw e;
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1>Krikbuzz Live</h1>
        {session
          ? <div className="account"><span className="account-dot" /> {session.user.name}<button className="link" onClick={() => save(null)}>Sign out</button></div>
          : <span className="guest-pill">● Watching as guest</span>}
      </header>

      <Scoreboard ball={last} status={feed.status} />

      <nav className="tabs" aria-label="Match sections">
        {TABS.map((t) => (
          <button key={t} aria-current={tab === t ? 'page' : undefined} onClick={() => setTab(t)}>{t}</button>
        ))}
      </nav>

      <main className="content">
        {tab === 'Live' && <Live balls={feed.balls} session={session} send={send} />}
        {tab === 'Predict' && (session
          ? <Predict last={last} leaderboard={feed.leaderboard} session={session} send={send} />
          : <SignIn onDone={save} />)}
        {tab === 'Chat' && (<>
          <Chat messages={feed.messages} session={session} send={send} />
          {!session && <SignIn onDone={save} />}
        </>)}
        {tab === 'Ask' && <Ask send={send} />}
      </main>
    </div>
  );
}

function Scoreboard({ ball, status }) {
  if (!ball) {
    return <section className="board"><p className="board-kicker">● MATCH CENTRE</p><p>{status === 'live' ? 'Waiting for the first ball.' : 'Connecting to the match…'}</p></section>;
  }
  const indiaBats = ball.innings % 2 === 1;
  const rate = ball.totalLegal ? ((ball.totalRuns * 6) / ball.totalLegal).toFixed(2) : '0.00';
  return (
    <section className="board" aria-label="Scoreboard"><p className="board-kicker">● MATCH CENTRE <span className="match-chip">DEMO MATCH</span></p>
      <p className="innings-label">{indiaBats ? '🇮🇳 INDIA XI' : '🇦🇺 AUSTRALIA XI'} · INNINGS {ball.innings}</p>
      <p className="score" aria-live="polite" aria-atomic="true">{ball.totalRuns}/{ball.totalWickets}</p>
      <p className="score-meta"><span>OVERS <b>{overs(ball.totalLegal)}</b></span><span>RUN RATE <b>{rate}</b></span></p>
      <p role="status" className={`status ${status}`}>
        {status === 'live' ? 'Live' : status === 'offline' ? 'Offline, showing the last saved score' : 'Reconnecting…'}
      </p>
    </section>
  );
}

function Live({ balls, session, send }) {
  const [error, setError] = useState('');
  if (!balls.length) return <p className="empty">No balls yet. They will appear here as they are bowled.</p>;
  return (
    <>
      {session?.user.role === 'admin' && (
        <button onClick={() => send(`/matches/${MATCH}/simulate`, {}).then(() => setError(''), (e) => setError(e.message))}>
          Bowl a ball
        </button>
      )}
      {error && <p role="alert" className="error">{error}</p>}
      <div className="section-head"><div><span className="eyebrow">BALL BY BALL</span><h2>Match timeline</h2></div><span className="count-pill">{balls.length} recent events</span></div>
      <ul className="balls">
        {[...balls].reverse().map((b) => (
          <li key={b.seq} className="ball-row">
            <span className={`bead e${b.eventLabel}`} aria-label={`Result ${b.eventLabel}`}>
              {b.eventLabel === 'DOT' ? '•' : b.eventLabel}
            </span>
            <span className="ball-copy"><b>{b.overNum}.{b.ballInOver}</b> {b.commentary}</span>
          </li>
        ))}
      </ul>
    </>
  );
}

function Predict({ last, leaderboard, session, send }) {
  const [note, setNote] = useState('');
  const current = last ? Math.floor(last.totalLegal / 6) : 0;
  const ended = last && (last.totalWickets >= 10 || last.totalLegal >= 120);
  const nextInnings = !last || ended || current >= 19;
  const innings = last ? last.innings + (nextInnings ? 1 : 0) : 1;
  const over = nextInnings ? 0 : current + 1;

  async function predict(bucket) {
    try {
      await send(`/matches/${MATCH}/predictions`, { innings, over, bucket });
      setNote(`Saved: ${bucket} runs in over ${over + 1}.`);
    } catch (e) {
      setNote(e.message);
    }
  }

  return (
    <>
      {session.user.role === 'fan' ? (
        <>
          <div className="section-head"><div><span className="eyebrow">YOUR CALL</span><h2>Predict the over</h2></div><span className="count-pill">Earn up to 10 pts</span></div>
          <fieldset className="prediction-options">
            <legend>Runs in over {over + 1}, innings {innings}</legend>
            {['0-5', '6-10', '11+'].map((b) => <button key={b} onClick={() => predict(b)}>{b}</button>)}
          </fieldset>
        </>
      ) : <p className="empty">Sign in with a fan account to predict.</p>}
      <p role="status">{note}</p>
      <div className="section-head leaderboard-head"><div><span className="eyebrow">TOP FANS</span><h2>Leaderboard</h2></div><span className="count-pill">Live rankings</span></div>
      {leaderboard.length ? (
        <table>
          <thead><tr><th>Fan</th><th>Picks</th><th>Points</th></tr></thead>
          <tbody>
            {leaderboard.map((r) => <tr key={r.userId}><td>{r.name}</td><td>{r.predictions}</td><td>{r.points}</td></tr>)}
          </tbody>
        </table>
      ) : <p className="empty">No scored picks yet. Make the first one.</p>}
    </>
  );
}

function Chat({ messages, session, send }) {
  const [text, setText] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      await send(`/matches/${MATCH}/chat`, { text });
      setText('');
      setError('');
    } catch (err) {
      setError(err.message);
    }
    setBusy(false);
  }

  return (
    <>
      <div className="section-head"><div><span className="eyebrow">FAN ZONE</span><h2>Live chat</h2></div></div>
      <ul className="chat" aria-live="polite">
        {messages.map((m) => <li key={m.id}><b>{m.name}</b> {m.text}</li>)}
      </ul>
      {!messages.length && <p className="empty">No messages yet.</p>}
      {session && (
        <form onSubmit={submit}>
          <label htmlFor="msg">Message</label>
          <div className="row">
            <input id="msg" value={text} maxLength={280} required onChange={(e) => setText(e.target.value)} />
            <button disabled={busy}>Send</button>
          </div>
          {error && <p role="alert" className="error">{error}</p>}
        </form>
      )}
    </>
  );
}

function Ask({ send }) {
  const [question, setQuestion] = useState('');
  const [answer, setAnswer] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      setAnswer((await send(`/matches/${MATCH}/ask`, { question })).answer);
    } catch (err) {
      setAnswer(err.message);
    }
    setBusy(false);
  }

  return (
    <form onSubmit={submit}>
      <label htmlFor="q">Ask about this innings</label>
      <div className="row">
        <input id="q" value={question} maxLength={200} required placeholder="How many sixes so far?"
          onChange={(e) => setQuestion(e.target.value)} />
        <button disabled={busy}>Ask</button>
      </div>
      <p role="status">{busy ? 'Checking the scorebook…' : answer}</p>
    </form>
  );
}

function SignIn({ onDone }) {
  const [signup, setSignup] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const body = Object.fromEntries(new FormData(e.target));
      onDone(await api(`/auth/${signup ? 'signup' : 'login'}`, { body }));
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <form className="auth-card" onSubmit={submit}>
      <span className="eyebrow">JOIN THE CROWD</span><h2>{signup ? 'Create a fan account' : 'Sign in to join in'}</h2>
      {signup && <label>Name<input name="name" required maxLength={40} autoComplete="name" /></label>}
      <label>Email<input name="email" type="email" required autoComplete="email" /></label>
      <label>Password<input name="password" type="password" required minLength={6} maxLength={72}
        autoComplete={signup ? 'new-password' : 'current-password'} /></label>
      {error && <p role="alert" className="error">{error}</p>}
      <button disabled={busy}>{signup ? 'Create account' : 'Sign in'}</button>
      <button type="button" className="link" onClick={() => { setSignup(!signup); setError(''); }}>
        {signup ? 'I already have an account' : 'Create a new account'}
      </button>
    </form>
  );
}
