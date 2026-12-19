// 《毛孩搶零食》自動對打測試：檢查規則平衡、交鋒次數、讀心的價值
// 用法：node 毛孩搶零食/tools/sim.mjs [局數] [測試項目] [規則覆蓋 JSON] [引擎檔案，預設 index.html]
//   測試項目：balance（同等級互打）、oracle（看穿對手 vs 一般）、casual（一般 vs 新手）
//             ladder（一般玩家 vs 四位隊長，例如 ladder:hard、ladder:normal:kame）
//             roster（隨機陣容互打，看 8 種動物的強弱）
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const src = readFileSync(process.argv[5] || join(here, '..', 'index.html'), 'utf8');
const m = src.match(/\/\*ENGINE-START\*\/([\s\S]*?)\/\*ENGINE-END\*\//);
if (!m) throw new Error('找不到 ENGINE 區塊');
const OV = JSON.parse(process.argv[4] || '{}');
const code = m[1].replace('const Engine = (() => {', 'Object.assign(CONFIG, __OV);\nconst Engine = (() => {');
const { CONFIG, Engine, AI, CAPTAINS, SPECIES } = new Function('__OV', code + '\nreturn { CONFIG, Engine, AI, CAPTAINS, SPECIES };')(OV);

const GAMES = Number(process.argv[2] || 100);
const which = process.argv[3] || 'balance';
const rng = AI.makeRng(Number(process.env.SEED || 4242));
const BOT = {
  std: { depth: 2, temp: 30 },
  casual: { depth: 1, temp: 50 },
  sharp: { depth: 2, temp: 10 },
};

function play(cfgA, cfgB, st, lineup) {
  let s = Engine.newGame(lineup);
  const model = AI.newModel();
  while (!s.over) {
    const a = AI.think(s, 0, { ...cfgA, rng });
    const b = cfgB.captain ? AI.thinkCap(s, 1, { ...cfgB, model, rng }) : AI.think(s, 1, { ...cfgB, rng, oracle: cfgB.oracle ? a.act : null });
    if (cfgB.captain) AI.observe(model, s, 0, a.act);
    const r = Engine.resolve(s, [a.act, b.act], true);
    for (const e of r.events) {
      st.ev[e.t] = (st.ev[e.t] || 0) + 1;
      if (e.t === 'scare' && e.by >= 0) { const k = s.pieces[e.by].sp + '→' + s.pieces[e.pid].sp; st.scare[k] = (st.scare[k] || 0) + 1; }
    }
    for (const x of [a.act, b.act]) { st.acts++; if (!x.moves.length) st.waits++; }
    s = r.state;
  }
  st.games++; st.turns += s.turn - 1; st.last = s;
  if (s.winner === null) st.draw++; else st.win[s.winner]++;
  if (Math.max(...s.score) < CONFIG.stealToWin) st.timeout++;
}
const newStats = () => ({ games: 0, win: [0, 0], draw: 0, timeout: 0, turns: 0, ev: {}, scare: {}, acts: 0, waits: 0 });
function report(title, st, labels = ['藍', '橘']) {
  const g = st.games, pct = x => (100 * x / g).toFixed(1) + '%', per = k => ((st.ev[k] || 0) / g).toFixed(2);
  console.log(`\n■ ${title}（${g} 局）`);
  console.log(`  勝率 ${labels[0]} ${pct(st.win[0])}　${labels[1]} ${pct(st.win[1])}　平手 ${pct(st.draw)}　｜ 時間到才結束 ${pct(st.timeout)}　平均 ${(st.turns / g).toFixed(1)} 回合`);
  console.log(`  每局：偷到 ${per('steal')}　送達 ${per('deliver')}　嚇跑 ${per('scare')}　踩陷阱 ${per('trap')}　撞回 ${per('bump')}　｜ 等待 ${(100 * st.waits / st.acts).toFixed(1)}%`);
  const sc = Object.entries(st.scare).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${(v / g).toFixed(2)}`).join('、');
  if (sc) console.log(`  嚇跑明細：${sc}`);
}

const t0 = Date.now();
if (which === 'balance') { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.std, BOT.std, st); report(`模式 ${CONFIG.mode}：同等級互打`, st); }
if (which === 'oracle') { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.std, { ...BOT.std, oracle: true }, st); report(`模式 ${CONFIG.mode}：一般 vs 看穿對手`, st, ['一般', '看穿']); }
if (which === 'casual') { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.casual, BOT.std, st); report(`模式 ${CONFIG.mode}：新手 vs 一般`, st, ['新手', '一般']); }
if (which.startsWith('ladder')) {
  const diff = which.split(':')[1] || 'normal';
  const only = which.split(':')[2];
  for (const cap of Object.keys(CAPTAINS)) {
    if (only && cap !== only) continue;
    const st = newStats();
    for (let i = 0; i < GAMES; i++) play(BOT.std, { captain: cap, difficulty: diff }, st, [CONFIG.lineup[0], AI.capLineup(cap, rng)]);
    report(`${CAPTAINS[cap].name}（${diff}）`, st, ['一般玩家', '隊長']);
  }
}
if (which === 'roster') {
  // 隨機陣容互打：看每種動物、每個陣容的勝率
  const SP = Object.keys(SPECIES);
  const all = []; for (let a = 0; a < SP.length; a++) for (let b = a + 1; b < SP.length; b++) for (let c = b + 1; c < SP.length; c++) all.push([SP[a], SP[b], SP[c]]);
  const shuffle = a => { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(rng() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
  const sp = {}, lu = {}, st = newStats();
  for (let i = 0; i < GAMES; i++) {
    const A = shuffle(all[Math.floor(rng() * all.length)]), B = shuffle(all[Math.floor(rng() * all.length)]);
    play(BOT.std, BOT.std, st, [A, B]);
    const w = st.last.winner;
    [[A, 0], [B, 1]].forEach(([L, side]) => {
      const r = w === side ? 1 : w === null ? 0.5 : 0;
      for (const x of L) { sp[x] = sp[x] || [0, 0]; sp[x][0] += r; sp[x][1]++; }
      const k = L.slice().sort().join('+'); lu[k] = lu[k] || [0, 0]; lu[k][0] += r; lu[k][1]++;
    });
  }
  report('隨機陣容互打', st);
  console.log('JSON' + JSON.stringify({ sp, lu }));
}
console.log(`耗時 ${((Date.now() - t0) / 1000).toFixed(1)} 秒`);
