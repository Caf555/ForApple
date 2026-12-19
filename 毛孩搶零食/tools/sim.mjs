// 《毛孩搶零食》自動對打測試：檢查規則平衡、交鋒次數、讀心的價值
// 用法：node 毛孩搶零食/tools/sim.mjs [局數] [測試項目] [規則覆蓋 JSON] [引擎檔案，預設 index.html]
//   測試項目：balance（同等級互打）、oracle（看穿對手 vs 一般）、casual（一般 vs 新手）
//             ladder（一般玩家 vs 四位隊長，例如 ladder:hard、ladder:normal:kame）
//             roster（隨機陣容互打，看 8 種動物的強弱）
//             maps（每張地圖各打一輪）、compare（v0.7 規則到 v0.8 規則逐項加上去比較）
//   環境變數：SEED 亂數種子；MAP 只用某一張地圖；AITEMP 電腦手滑程度；PLAN、PLAND 往後多看幾步的權重與步數
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const src = readFileSync(process.argv[5] || join(here, '..', 'index.html'), 'utf8');
const m = src.match(/\/\*ENGINE-START\*\/([\s\S]*?)\/\*ENGINE-END\*\//);
if (!m) throw new Error('找不到 ENGINE 區塊');
const code = m[1].replace('const Engine = (() => {', 'Object.assign(CONFIG, __OV);\nconst Engine = (() => {');
// 依規則覆蓋建立一套引擎（compare 會建好幾套）
const build = ov => new Function('__OV', code + '\nreturn { CONFIG, Engine, AI, CAPTAINS, SPECIES };')(ov || {});
const BASE_OV = JSON.parse(process.argv[4] || '{}');
let X = build(BASE_OV);

const GAMES = Number(process.argv[2] || 100);
const which = process.argv[3] || 'balance';
const rng = X.AI.makeRng(Number(process.env.SEED || 4242));
const BOT = {
  std: { depth: 2, temp: Number(process.env.AITEMP || 30), plan: Number(process.env.PLAN ?? 1), planDepth: Number(process.env.PLAND || 2) },
  casual: { depth: 1, temp: 50 },
  sharp: { depth: 2, temp: 10 },
};
const CONTACT = ['scare', 'trap', 'yarn', 'hole', 'fence'];

function mapsOf(X) {
  if (process.env.MAP) return [process.env.MAP];
  const ok = X.CONFIG.maps.filter(id => X.Engine.MAP_IDS.includes(id));
  return ok.length ? ok : ['open'];
}

// 闖關每一關的地圖、有沒有機關（和遊戲裡的 STAGE 一樣）
const STAGE = { fu: ['open', false], mikan: ['gate', true], kame: ['garden', true], nezu: ['park', true] };
function play(cfgA, cfgB, st, lineup, map, gadOn = true) {
  const { Engine, AI } = X;
  const maps = mapsOf(X);
  map = map || maps[Math.floor(rng() * maps.length)];
  const gadgets = gadOn ? [0, 1].map(sd => AI.placeGadgets(map, sd, rng, sd === 1 && cfgB.captain ? X.CAPTAINS[cfgB.captain].gad : undefined)) : [[], []];
  let s = Engine.newGame(lineup, { map, gadgets });
  const model = AI.newModel();
  while (!s.over) {
    const a = AI.think(s, 0, { ...cfgA, rng });
    const b = cfgB.captain ? AI.thinkCap(s, 1, { ...cfgB, model, rng }) : AI.think(s, 1, { ...cfgB, rng, oracle: cfgB.oracle ? a.act : null });
    if (cfgB.captain) AI.observe(model, s, 0, a.act);
    const r = Engine.resolve(s, [a.act, b.act], true);
    for (const e of r.events) {
      st.ev[e.t] = (st.ev[e.t] || 0) + 1;
      if (e.t === 'scare' && e.by >= 0) { const k = s.pieces[e.by].sp + '→' + s.pieces[e.pid].sp; st.scare[k] = (st.scare[k] || 0) + 1; }
      if (e.t === 'trap' && e.old) st.ev.trapOld = (st.ev.trapOld || 0) + 1;
    }
    for (const x of [a.act, b.act]) { st.acts++; if (!x.moves.length) st.waits++; }
    s = r.state;
  }
  st.games++; st.turns += s.turn - 1; st.last = s;
  if (s.winner === null) st.draw++; else st.win[s.winner]++;
  if (Math.max(...s.score) < X.CONFIG.stealToWin) st.timeout++;
}
const newStats = () => ({ games: 0, win: [0, 0], draw: 0, timeout: 0, turns: 0, ev: {}, scare: {}, acts: 0, waits: 0 });
const per = (st, k) => (st.ev[k] || 0) / st.games;
const contacts = st => CONTACT.reduce((a, k) => a + per(st, k), 0);
function report(title, st, labels = ['藍', '橘']) {
  const g = st.games, pct = x => (100 * x / g).toFixed(1) + '%', f = k => per(st, k).toFixed(2);
  console.log(`\n■ ${title}（${g} 局）`);
  console.log(`  勝率 ${labels[0]} ${pct(st.win[0])}　${labels[1]} ${pct(st.win[1])}　平手 ${pct(st.draw)}　｜ 時間到才結束 ${pct(st.timeout)}　平均 ${(st.turns / g).toFixed(1)} 回合`);
  console.log(`  每局：偷到 ${f('steal')}　送達 ${f('deliver')}　嚇跑 ${f('scare')}　踩陷阱 ${f('trap')}（舊陷阱 ${f('trapOld')}）　撞回 ${f('bump')}　｜ 等待 ${(100 * st.waits / st.acts).toFixed(1)}%`);
  if (st.ev.yarn || st.ev.fence || st.ev.hole || st.ev.caught || st.ev.slide) console.log(`  機關與地形：毛線球 ${f('yarn')}　撞隱形圍欄 ${f('fence')}　掉地洞 ${f('hole')}　偷完沒走被抓 ${f('caught')}　滑梯 ${f('slide')}`);
  const steal = per(st, 'steal'), del = per(st, 'deliver');
  console.log(`  交手 ${contacts(st).toFixed(2)} 次／局（每 ${(st.turns / g / Math.max(0.01, contacts(st))).toFixed(1)} 回合 1 次）　偷到後被攔下 ${steal ? (100 * (1 - del / steal)).toFixed(0) : '-'}%`);
  const sc = Object.entries(st.scare).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${(v / g).toFixed(2)}`).join('、');
  if (sc) console.log(`  嚇跑明細：${sc}`);
}

const t0 = Date.now();
if (which === 'balance') { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.std, BOT.std, st); report(`模式 ${X.CONFIG.mode}：同等級互打`, st); }
if (which === 'oracle') { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.std, { ...BOT.std, oracle: true }, st); report(`模式 ${X.CONFIG.mode}：一般 vs 看穿對手`, st, ['一般', '看穿']); }
if (which === 'casual') { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.casual, BOT.std, st); report(`模式 ${X.CONFIG.mode}：新手 vs 一般`, st, ['新手', '一般']); }
if (which === 'maps') {
  for (const map of mapsOf(X)) { const st = newStats(); for (let i = 0; i < GAMES; i++) play(BOT.std, BOT.std, st, null, map); report(`地圖 ${map}`, st); }
}
if (which === 'compare') {
  const OLD = { W: 5, H: 5, jar: [4, 2], slots: [[4, 1], [4, 3], [3, 2]], maxTurns: 36, trapLife: 1, jarRule: 'old', support: false, gadgets: 0, maps: ['open'] };
  const SLOW = { carryDeliverTo: 'half', carryRule: 'species' };
  const steps = [
    ['v0.7 現行規則（5×5）', { ...OLD, ...SLOW }],
    ['① 7×7 地圖＋地形', { ...SLOW, trapLife: 1, jarRule: 'old', support: false, gadgets: 0 }],
    ['② ＋罐子規則修正', { ...SLOW, trapLife: 1, support: false, gadgets: 0 }],
    ['③ ＋暗中機關', { ...SLOW, trapLife: 1, support: false }],
    ['④ ＋陷阱留 2 回合', { ...SLOW, support: false }],
    ['⑤ ＋包夾支援', { ...SLOW }],
    ['⑥ ＋節奏調整（v0.8 全部）', {}],
  ];
  const rows = [];
  for (const [name, ov] of steps) {
    X = build({ ...ov, ...BASE_OV });
    const st = newStats();
    for (let i = 0; i < GAMES; i++) play(BOT.std, BOT.std, st);
    report(name, st);
    const steal = per(st, 'steal'), del = per(st, 'deliver');
    rows.push([name, contacts(st).toFixed(1), (st.turns / st.games / Math.max(0.01, contacts(st))).toFixed(1), steal ? (100 * (1 - del / steal)).toFixed(0) + '%' : '-', (100 * st.timeout / st.games).toFixed(0) + '%', (st.turns / st.games).toFixed(1), (100 * (st.win[0] - st.win[1]) / st.games).toFixed(1)]);
  }
  console.log('\n| 規則 | 交手／局 | 幾回合交手 1 次 | 偷到後被攔下 | 時間到 | 平均回合 | 藍－橘勝率 |\n|---|---|---|---|---|---|---|');
  for (const r of rows) console.log('| ' + r.join(' | ') + ' |');
}
if (which.startsWith('ladder')) {
  // ladder:難度:隊長；預設用闖關那一關的地圖（環境變數 MAP 可以指定地圖，機關照開）
  const diff = which.split(':')[1] || 'normal';
  const only = which.split(':')[2];
  for (const cap of Object.keys(X.CAPTAINS)) {
    if (only && cap !== only) continue;
    const st = newStats();
    const [map, gad] = process.env.MAP ? [process.env.MAP, true] : STAGE[cap];
    for (let i = 0; i < GAMES; i++) play(BOT.std, { captain: cap, difficulty: diff }, st, [X.CONFIG.lineup[0], X.AI.capLineup(cap, rng)], map, gad);
    report(`${X.CAPTAINS[cap].name}（${diff}，${map}${gad ? '' : '，無機關'}）`, st, ['一般玩家', '隊長']);
  }
}
if (which === 'roster') {
  // 隨機陣容互打：看每種動物、每個陣容的勝率
  const SP = Object.keys(X.SPECIES);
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
