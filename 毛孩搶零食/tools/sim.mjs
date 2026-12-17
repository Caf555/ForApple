// 《毛孩搶零食》自動對打測試：檢查規則平衡與電腦對手強弱
// 用法：node 毛孩搶零食/tools/sim.mjs [局數]
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const html = readFileSync(join(here, '..', 'index.html'), 'utf8');
const m = html.match(/\/\*ENGINE-START\*\/([\s\S]*?)\/\*ENGINE-END\*\//);
if (!m) throw new Error('找不到 ENGINE 區塊');
// 第三個參數可以臨時覆蓋規則，例如 '{"maxTurns":40}'
const OV = JSON.parse(process.argv[4] || '{}');
const code = m[1].replace('const Engine = (() => {', 'Object.assign(CONFIG, __OV);\nconst Engine = (() => {');
const { CONFIG, Engine, AI, CAPTAINS } = new Function('__OV', code + '\nreturn { CONFIG, Engine, AI, CAPTAINS };')(OV);

const GAMES = Number(process.argv[2] || 200);
const rng = AI.makeRng(12345);

// 模擬玩家：depth 層推理、temp 手滑程度、trust 多常相信線索、fav 偏愛的動物
function humanBot(cfg) {
  return (s, side, tell) => {
    const g = Engine.grid(s);
    const my = Engine.legalMoves(s, side, g), op = Engine.legalMoves(s, 1 - side, g);
    const M = AI.matrix(s, side, my, op);
    let q = AI.predictOpp(M, cfg.depth - 1);
    let followed = false;
    if (cfg.oracle && tell && tell.exact) {
      q = op.map(mv => (mv.pid === tell.exact.pid && mv.to === tell.exact.to) ? 1 : 0);
    } else if (tell && rng() < cfg.trust) {
      // 相信線索：對手會出這一類、往這個方向（若有耳朵抖動就鎖定那隻）
      const tags = AI.tagsOf(s, 1 - side, op, g);
      const idx = op.map((_, j) => AI.fits(tags[j], tell) ? j : -1).filter(j => j >= 0);
      if (idx.length) { q = op.map((_, j) => idx.includes(j) ? 1 / idx.length : 0); followed = true; }
    }
    const vals = my.map((mv, i) => {
      let v = 0; for (let j = 0; j < op.length; j++) v += q[j] * M[i][j];
      if (cfg.fav && mv.pid >= 0 && s.pieces[mv.pid].type === cfg.fav) v += 25;
      return v;
    });
    const i = AI.pick(AI.softmax(vals, cfg.temp), rng);
    return { move: my[i], followed };
  };
}
const randomBot = (s, side) => { const ms = Engine.legalMoves(s, side); return { move: ms[(rng() * ms.length) | 0] }; };

function captainBot(captain, difficulty) {
  const model = AI.newModel();
  const f = (s, side) => AI.think(s, side, { captain, difficulty, model, rng });
  f.model = model;
  return f;
}

function newStats() {
  return { games: 0, win: [0, 0], draw: 0, timeout: 0, turns: 0, deliver: {}, scare: {}, bump: 0, waits: 0, moves: 0, score: [0, 0] };
}

// 跑一局。a 是藍方（0），b 是橘方（1）；captain 側先決定並露出線索
function play(botA, botB, st) {
  let s = Engine.newGame();
  while (!s.over) {
    const ra = botA(s, 0, null);
    const rb = botB(s, 1, ra.tell ? { ...ra.tell, exact: ra.move } : null);
    if (ra.tell && botA.model) AI.observe(botA.model, s, 1, rb.move, { followed: !!rb.followed });
    else if (botA.model) AI.observe(botA.model, s, 1, rb.move);
    if (botB.model) AI.observe(botB.model, s, 0, ra.move);
    if (!Engine.isLegal(s, 0, ra.move) || !Engine.isLegal(s, 1, rb.move)) throw new Error('不合法的走法');
    const pre = s;
    const r = Engine.resolve(s, [ra.move, rb.move], true);
    s = r.state;
    for (const e of r.events) {
      const t = pre.pieces[e.pid].type;
      if (e.t === 'deliver') st.deliver[t] = (st.deliver[t] || 0) + 1;
      if (e.t === 'scare') { const k = pre.pieces[e.by].type + '→' + t; st.scare[k] = (st.scare[k] || 0) + 1; }
      if (e.t === 'bump') st.bump++;
    }
    for (const mv of [ra.move, rb.move]) { st.moves++; if (mv.pid < 0) st.waits++; }
    sanity(s);
  }
  st.games++;
  st.turns += s.turn - 1;
  st.score[0] += s.score[0]; st.score[1] += s.score[1];
  if (s.winner === null) st.draw++; else st.win[s.winner]++;
  if (Math.max(...s.score) < CONFIG.treatsToWin) st.timeout++;
  return s;
}

// 檢查局面合理：不重疊、零食總數不變
function sanity(s) {
  const seen = new Set();
  let carry = 0;
  for (const p of s.pieces) {
    if (p.r < 0) throw new Error('有動物不在棋盤上');
    const k = p.r * Engine.W + p.c;
    if (seen.has(k)) throw new Error('兩隻動物重疊');
    seen.add(k);
    if (p.carry) carry++;
    if (p.sleep < 0) throw new Error('sleep < 0');
  }
  const total = s.treats.reduce((a, b) => a + b, 0) + carry + s.score[0] + s.score[1];
  if (total !== CONFIG.treatCells.length) throw new Error('零食數量不對：' + total);
}

function report(title, st, labels = ['藍', '橘']) {
  const pct = x => (100 * x / st.games).toFixed(1) + '%';
  console.log(`\n■ ${title}（${st.games} 局）`);
  console.log(`  勝率 ${labels[0]} ${pct(st.win[0])}　${labels[1]} ${pct(st.win[1])}　平手 ${pct(st.draw)}　｜ 時間到才結束 ${pct(st.timeout)}　平均 ${(st.turns / st.games).toFixed(1)} 回合`);
  console.log(`  平均送達 ${labels[0]} ${(st.score[0] / st.games).toFixed(2)}　${labels[1]} ${(st.score[1] / st.games).toFixed(2)}　｜ 等待比例 ${(100 * st.waits / st.moves).toFixed(1)}%　撞牆退回 ${(st.bump / st.games).toFixed(1)} 次/局`);
  const ds = Object.entries(st.deliver).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${(v / st.games).toFixed(2)}`).join('、');
  console.log(`  送達零食（每局）：${ds}`);
  const sc = Object.entries(st.scare).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${(v / st.games).toFixed(2)}`).join('、');
  console.log(`  嚇跑（每局）：${sc}`);
}

const t0 = Date.now();
const which = process.argv[3] || 'all';

if (which === 'all' || which === 'balance') {
  const st = newStats();
  for (let i = 0; i < GAMES; i++) play(humanBot({ depth: 2, temp: 30, trust: 0 }), humanBot({ depth: 2, temp: 30, trust: 0 }), st);
  report('平衡：兩個同等級玩家互打', st);
  const st2 = newStats();
  for (let i = 0; i < GAMES; i++) play(randomBot, randomBot, st2);
  report('對照：兩個亂走的玩家', st2);
}

if (which === 'all' || which.startsWith('ladder')) {
  const casual = { depth: 1, temp: 45, trust: 0.6, fav: 'dog' };
  const only = which.split(':')[1];
  for (const cap of Object.keys(CAPTAINS)) {
    if (only && cap !== only) continue;
    for (const dif of ['easy', 'normal', 'hard']) {
      const st = newStats();
      const n = Math.max(20, Math.round(GAMES / 2));
      for (let i = 0; i < n; i++) play(captainBot(cap, dif), humanBot(casual), st);
      report(`${CAPTAINS[cap].name}（${dif}）對 一般玩家`, st, [CAPTAINS[cap].name, '玩家']);
      if (dif === 'normal') {
        const st2 = newStats();
        for (let i = 0; i < n; i++) play(captainBot(cap, dif), humanBot({ ...casual, trust: 0 }), st2);
        report(`${CAPTAINS[cap].name}（${dif}）對 完全不信線索的玩家`, st2, [CAPTAINS[cap].name, '玩家']);
      }
    }
  }
}
if (which.startsWith('tells')) {
  // 讀線索有沒有用：完全相信線索 vs 完全不看線索
  const cap = which.split(':')[1] || 'fu';
  for (const [label, cfg] of [['看穿真正走法', { oracle: true }], ['完全相信線索', { trust: 1 }], ['完全不看線索', { trust: 0 }]]) {
    const st = newStats();
    for (let i = 0; i < GAMES; i++) play(captainBot(cap, 'normal'), humanBot({ depth: 1, temp: +(process.env.T || 45), fav: 'dog', ...cfg }), st);
    report(`${CAPTAINS[cap].name}（normal）對 ${label}的玩家`, st, [CAPTAINS[cap].name, '玩家']);
  }
}
console.log(`\n耗時 ${((Date.now() - t0) / 1000).toFixed(1)} 秒`);
