/*ENGINE-START*/
// ================================================================
// 規則設定區：平衡調整時改這裡的數字
// ================================================================
const CONFIG = {
  W: 5, H: 5,            // 棋盤寬、高
  mode: 'C',             // A：每回合動 1 隻；B：每回合動 2 隻；C：動 1 隻＋放 1 個玩具陷阱
  stealToWin: 2,         // 偷回幾份零食就贏
  jarSnacks: 3,          // 每個罐子裡有幾份零食
  maxTurns: 36,          // 回合上限
  overtime: 6,           // 平手時的延長賽回合數
  restTurns: 1,          // 被嚇跑後休息幾回合
  trapEffect: 'stun',    // stun：踩到陷阱原地分心一回合；home：直接回家
  trapNoRepeat: true,    // 不能連續兩回合放同一格
  carryDeliverTo: 'half', // row：叼回自家那一排任一格就算；half：叼回自家這半邊（最後兩排）；jar：要送到自己的罐子
  guardJar: false,       // false：自己的動物不能站在自家罐子上（不能一直蹲著守）
  scoreOn: 'deliver',    // deliver：叼回家才得分；steal：碰到對方罐子就得分，並一溜煙跑回家
  slots: [[4, 1], [4, 3], [3, 2]],   // 藍方三隻動物的開局位置（橘方點對稱）
  jar: [4, 2],                       // 藍方罐子位置（橘方點對稱）
  lineup: [['shiba', 'cat', 'mouse'], ['shiba', 'cat', 'mouse']],
};

// 動物資料：group 陣營（dog 嚇 cat、cat 嚇 small、small 嚇 dog；wall 推不動；spiky 誰進牠的格子都被刺回家）
// moves：[方向, 最少格, 最多格, 方式, 叼零食時可用]
//   方向 O 上下左右、D 斜向、K 八方向、N 日字；方式 slide 一路走（被擋就停）、jump 直接跳到、squeeze 鑽過一隻
const SPECIES = {
  shiba:    { name: '柴犬',   group: 'dog',   moves: [['O', 1, 1, 'slide', 1], ['O', 2, 2, 'slide', 0]] },
  husky:    { name: '哈士奇', group: 'dog',   noJar: 1, moves: [['O', 1, 1, 'slide', 1], ['O', 2, 3, 'slide', 0]] },
  cat:      { name: '貓',     group: 'cat',   moves: [['K', 1, 1, 'slide', 1], ['D', 2, 2, 'jump', 0]] },
  siamese:  { name: '暹羅貓', group: 'cat',   moves: [['O', 1, 1, 'slide', 1], ['N', 1, 1, 'jump', 0]] },
  mouse:    { name: '老鼠',   group: 'small', moves: [['K', 1, 1, 'slide', 1], ['O', 2, 2, 'squeeze', 0]] },
  rabbit:   { name: '兔子',   group: 'small', moves: [['O', 1, 1, 'slide', 1], ['O', 2, 2, 'jump', 0]] },
  turtle:   { name: '烏龜',   group: 'wall',  moves: [['O', 1, 1, 'slide', 1]] },
  hedgehog: { name: '刺蝟',   group: 'spiky', noJar: 1, moves: [['O', 1, 1, 'slide', 1]] },
};

const Engine = (() => {
  const W = CONFIG.W, H = CONFIG.H, CELLS = W * H;
  const HOME = [H - 1, 0];
  const DIRS = {
    O: [[1, 0], [-1, 0], [0, 1], [0, -1]],
    D: [[1, 1], [1, -1], [-1, 1], [-1, -1]],
    N: [[1, 2], [2, 1], [-1, 2], [-2, 1], [1, -2], [2, -1], [-1, -2], [-2, -1]],
  };
  DIRS.K = DIRS.O.concat(DIRS.D);
  const inside = (r, c) => r >= 0 && r < H && c >= 0 && c < W;
  const mirror = ([r, c]) => [H - 1 - r, W - 1 - c];
  const JAR = [CONFIG.jar[0] * W + CONFIG.jar[1], (H - 1 - CONFIG.jar[0]) * W + (W - 1 - CONFIG.jar[1])];
  const CYCLE = { dog: 'cat', cat: 'small', small: 'dog' };

  // 陣營相剋：1 = a 嚇跑 b；-1 = b 嚇跑 a；0 = 都不行
  function beats(a, b) {
    const ga = SPECIES[a].group, gb = SPECIES[b].group;
    if (CYCLE[ga] === gb) return 1;
    if (CYCLE[gb] === ga) return -1;
    return 0;
  }

  function newGame(lineup) {
    lineup = lineup || CONFIG.lineup;
    const pieces = [];
    for (let side = 0; side < 2; side++) {
      lineup[side].forEach((sp, i) => {
        const [r, c] = side === 0 ? CONFIG.slots[i] : mirror(CONFIG.slots[i]);
        pieces.push({ id: pieces.length, side, sp, r, c, sr: r, sc: c, carry: false, sleep: 0 });
      });
    }
    return { pieces, jars: [CONFIG.jarSnacks, CONFIG.jarSnacks], score: [0, 0], scares: [0, 0], traps: [-1, -1], lastTrap: [-1, -1], turn: 1, over: false, winner: null };
  }
  function clone(s) {
    return { pieces: s.pieces.map(p => ({ ...p })), jars: s.jars.slice(), score: s.score.slice(), scares: s.scares.slice(), traps: s.traps.slice(), lastTrap: s.lastTrap.slice(), turn: s.turn, over: s.over, winner: s.winner };
  }
  function grid(s) {
    const g = new Int8Array(CELLS).fill(-1);
    for (const p of s.pieces) if (p.r >= 0) g[p.r * W + p.c] = p.id;
    return g;
  }

  // 一隻動物能走到的格子
  function targets(s, p, g, ignoreSleep) {
    const res = [];
    if (p.r < 0 || (p.sleep > 0 && !ignoreSleep)) return res;
    const spec = SPECIES[p.sp];
    const ok = (r, c) => {
      if (!inside(r, c)) return false;
      const o = g[r * W + c];
      if (o >= 0 && s.pieces[o].side === p.side) return false;
      if ((spec.noJar || !CONFIG.guardJar) && r * W + c === JAR[p.side]) return false;
      return true;
    };
    const add = cell => { if (!res.includes(cell)) res.push(cell); };
    for (const [dk, dmin, dmax, kind, carryOk] of spec.moves) {
      if (p.carry && !carryOk) continue;
      for (const [dr, dc] of DIRS[dk]) {
        if (kind === 'slide') {
          for (let d = 1; d <= dmax; d++) {
            const r = p.r + dr * d, c = p.c + dc * d;
            if (!inside(r, c)) break;
            if (d >= dmin && ok(r, c)) add(r * W + c);
            if (g[r * W + c] >= 0) break;
          }
        } else if (kind === 'jump') {
          const r = p.r + dr * dmax, c = p.c + dc * dmax;
          if (ok(r, c)) add(r * W + c);
        } else if (kind === 'squeeze') {
          const r1 = p.r + dr, c1 = p.c + dc, r = p.r + dr * 2, c = p.c + dc * 2;
          if (inside(r1, c1) && g[r1 * W + c1] >= 0 && ok(r, c)) add(r * W + c);
        }
      }
    }
    return res;
  }

  // 自己半場可放陷阱的格子
  function trapCells(s, side, g) {
    g = g || grid(s);
    const out = [];
    for (let cell = 0; cell < CELLS; cell++) {
      const r = (cell / W) | 0;
      const mine = side === 0 ? r > (H - 1) / 2 : r < (H - 1) / 2;
      if (!mine || g[cell] >= 0 || cell === JAR[side]) continue;
      if (CONFIG.trapNoRepeat && cell === s.lastTrap[side]) continue;
      out.push(cell);
    }
    return out;
  }

  const WAIT = { moves: [], trap: -1 };

  // 單一動物的走法（含等待），A、C 模式用
  function singleMoves(s, side, g) {
    g = g || grid(s);
    const out = [[]];
    if (s.over) return out;
    for (const p of s.pieces) if (p.side === side) for (const to of targets(s, p, g)) out.push([{ pid: p.id, to }]);
    return out;
  }

  // 所有合法指令
  function legalActions(s, side, g) {
    g = g || grid(s);
    const singles = singleMoves(s, side, g);
    if (CONFIG.mode === 'A') return singles.map(m => ({ moves: m, trap: -1 }));
    if (CONFIG.mode === 'B') {
      const out = singles.map(m => ({ moves: m, trap: -1 }));
      for (let i = 1; i < singles.length; i++) for (let j = i + 1; j < singles.length; j++) {
        const a = singles[i][0], b = singles[j][0];
        if (a.pid >= b.pid || a.to === b.to) continue;
        out.push({ moves: [a, b], trap: -1 });
      }
      return out;
    }
    const tc = trapCells(s, side, g);
    const out = [];
    for (const m of singles) { if (!tc.length) out.push({ moves: m, trap: -1 }); for (const t of tc) out.push({ moves: m, trap: t }); }
    return out;
  }
  function isLegal(s, side, a) {
    const key = x => JSON.stringify([x.moves.map(m => [m.pid, m.to]).sort(), x.trap]);
    const k = key(a);
    return legalActions(s, side).some(x => key(x) === k);
  }

  function placeHome(s, p) {
    const g = grid(s);
    const pref = p.sr * W + p.sc;
    if (g[pref] < 0 && !((SPECIES[p.sp].noJar || !CONFIG.guardJar) && pref === JAR[p.side])) { p.r = p.sr; p.c = p.sc; return; }
    const dir = p.side === 0 ? -1 : 1;
    for (let k = 0; k < H; k++) {
      const r = HOME[p.side] + dir * k;
      let best = -1, bd = 99;
      for (let c = 0; c < W; c++) {
        const cell = r * W + c;
        if (g[cell] >= 0 || ((SPECIES[p.sp].noJar || !CONFIG.guardJar) && cell === JAR[p.side])) continue;
        const d = Math.abs(c - p.sc);
        if (d < bd) { bd = d; best = c; }
      }
      if (best >= 0) { p.r = r; p.c = best; return; }
    }
  }

  // 揭曉：acts[0] 藍方、acts[1] 橘方 = { moves:[{pid,to}], trap }
  function resolve(s0, acts, wantEvents) {
    const s = clone(s0);
    const P = s.pieces;
    const ev = wantEvents ? [] : null;
    s.traps = [acts[0] ? acts[0].trap : -1, acts[1] ? acts[1].trap : -1];
    const movers = [];
    for (let side = 0; side < 2; side++) for (const m of (acts[side] ? acts[side].moves : [])) {
      const p = P[m.pid];
      movers.push({ side, p, from: p.r * W + p.c, to: m.to, res: null });
    }
    const scared = [];
    const setCell = (p, cell) => { p.r = (cell / W) | 0; p.c = cell % W; };
    const doMove = M => { M.res = 'move'; setCell(M.p, M.to); if (ev) ev.push({ t: 'move', pid: M.p.id, from: M.from, to: M.to }); };
    const doBlock = (M, by) => { M.res = 'block'; if (ev) ev.push({ t: 'bump', pid: M.p.id, from: M.from, to: M.to, by }); };
    const doScare = (p, at, by, M) => { if (M) M.res = 'scared'; scared.push({ p, at, by }); p.r = -1; p.c = -1; };
    const grp = p => SPECIES[p.sp].group;

    // 1. 兩隻都在移動：搶同一格或擦身而過
    for (let i = 0; i < movers.length; i++) for (let j = i + 1; j < movers.length; j++) {
      const X = movers[i], Y = movers[j];
      if (X.res || Y.res || X.side === Y.side) continue;
      const same = X.to === Y.to, swap = X.to === Y.from && Y.to === X.from;
      if (!same && !swap) continue;
      const gx = grp(X.p), gy = grp(Y.p);
      if (gx === 'wall' || gy === 'wall') {
        if (same && (gx === 'wall') !== (gy === 'wall')) { const T = gx === 'wall' ? X : Y, O = T === X ? Y : X; doBlock(O, T.p.id); doMove(T); }
        else { doBlock(X, Y.p.id); doBlock(Y, X.p.id); }
        continue;
      }
      if (gx === 'spiky' || gy === 'spiky') {
        if (gx === 'spiky' && gy === 'spiky') { doBlock(X, Y.p.id); doBlock(Y, X.p.id); continue; }
        const S = gx === 'spiky' ? X : Y, O = S === X ? Y : X;
        doScare(O.p, same ? O.to : O.from, S.p.id, O); doMove(S);
        continue;
      }
      const b = beats(X.p.sp, Y.p.sp);
      if (b === 0) { doBlock(X, Y.p.id); doBlock(Y, X.p.id); continue; }
      const Wn = b > 0 ? X : Y, L = b > 0 ? Y : X;
      doScare(L.p, same ? L.to : L.from, Wn.p.id, L); doMove(Wn);
    }

    // 2. 其餘移動，依「誰先離開」的順序處理
    let pending = movers.filter(M => !M.res);
    let guard = 0;
    while (pending.length && guard++ < 10) {
      let progressed = false;
      for (const M of pending) {
        const dep = pending.find(Y => Y !== M && Y.from === M.to);
        if (dep) continue;
        settle(M);
        progressed = true;
      }
      pending = pending.filter(M => !M.res);
      if (!progressed) { for (const M of pending) doMove(M); pending = []; } // 繞一圈互換：大家都走得到
    }
    function settle(M) {
      const O = P.find(q => q !== M.p && q.r >= 0 && q.r * W + q.c === M.to);
      if (!O) { doMove(M); return; }
      if (O.side === M.p.side) { doBlock(M, O.id); return; }
      const ga = grp(M.p), gd = grp(O);
      if (gd === 'spiky' && ga !== 'wall' && ga !== 'spiky') { doScare(M.p, M.to, O.id, M); return; }
      if (ga === 'wall' || gd === 'wall' || ga === 'spiky') { doBlock(M, O.id); return; }
      const b = beats(M.p.sp, O.sp);
      if (b > 0) { doScare(O, M.to, M.p.id, null); doMove(M); }
      else if (b < 0) doScare(M.p, M.to, O.id, M);
      else doBlock(M, O.id);
    }

    // 3. 陷阱
    const trapped = [];
    for (const M of movers) {
      if (M.res !== 'move') continue;
      const enemyTrap = s.traps[1 - M.side];
      if (enemyTrap >= 0 && M.to === enemyTrap) {
        trapped.push(M.p);
        if (ev) ev.push({ t: 'trap', pid: M.p.id, cell: M.to });
        if (CONFIG.trapEffect === 'home') { M.res = 'trapped'; doScare(M.p, M.to, -1, null); }
      }
    }

    // 4. 被嚇跑：零食回罐、回家、休息
    for (const sc of scared) {
      const p = sc.p;
      if (p.carry) { p.carry = false; s.jars[1 - p.side]++; if (ev) ev.push({ t: 'drop', pid: p.id, cell: sc.at }); }
      placeHome(s, p);
      p.sleep = CONFIG.restTurns;
      if (sc.by >= 0) s.scares[1 - p.side]++;
      if (ev) ev.push({ t: 'scare', pid: p.id, by: sc.by, at: sc.at, home: p.r * W + p.c });
    }
    for (const p of P) if (!scared.some(x => x.p === p) && !trapped.includes(p) && p.sleep > 0) p.sleep--;
    if (CONFIG.trapEffect === 'stun') for (const p of trapped) p.sleep = 1;

    // 5. 偷零食、送回家
    for (const M of movers) {
      if (M.res !== 'move' || M.p.r < 0) continue;
      const p = M.p, cell = p.r * W + p.c;
      if (!p.carry && cell === JAR[1 - p.side] && s.jars[1 - p.side] > 0) {
        s.jars[1 - p.side]--;
        if (CONFIG.scoreOn === 'steal') {
          s.score[p.side]++; placeHome(s, p);
          if (ev) ev.push({ t: 'steal', pid: p.id, cell, home: p.r * W + p.c, side: p.side });
          continue;
        }
        p.carry = true;
        if (ev) ev.push({ t: 'steal', pid: p.id, cell });
      }
      const home = CONFIG.carryDeliverTo === 'jar' ? cell === JAR[p.side] : CONFIG.carryDeliverTo === 'half' ? (p.side === 0 ? p.r >= H - 2 : p.r <= 1) : p.r === HOME[p.side];
      if (p.carry && home && !trapped.includes(p)) {
        p.carry = false; s.score[p.side]++;
        if (ev) ev.push({ t: 'deliver', pid: p.id, side: p.side });
      }
    }
    s.lastTrap = s.traps.slice();

    // 6. 勝負
    const WIN = CONFIG.stealToWin;
    if (s.score[0] >= WIN || s.score[1] >= WIN) {
      s.over = true;
      s.winner = s.score[0] === s.score[1] ? null : (s.score[0] > s.score[1] ? 0 : 1);
    } else if (s.turn >= CONFIG.maxTurns && (s.score[0] !== s.score[1] || s.turn >= CONFIG.maxTurns + CONFIG.overtime)) {
      s.over = true;
      if (s.score[0] !== s.score[1]) s.winner = s.score[0] > s.score[1] ? 0 : 1;
      else if (s.scares[0] !== s.scares[1]) { s.winner = s.scares[0] > s.scares[1] ? 0 : 1; s.byScares = true; }
      else s.winner = null;
    }
    s.turn++;
    if (ev) return { state: s, events: ev };
    return s;
  }

  // ---------- 距離表（空棋盤），評分用 ----------
  const DIST = {};
  (function () {
    const g = new Int8Array(CELLS).fill(-1);
    const fake = { pieces: [] };
    for (const sp in SPECIES) {
      DIST[sp] = [[], []];
      for (let carry = 0; carry < 2; carry++) for (let from = 0; from < CELLS; from++) {
        const d = new Array(CELLS).fill(99); d[from] = 0;
        const q = [from];
        while (q.length) {
          const cur = q.shift();
          const p = { sp, side: -1, r: (cur / W) | 0, c: cur % W, carry: !!carry, sleep: 0 };
          for (const t of targets(fake, p, g)) if (d[t] > d[cur] + 1) { d[t] = d[cur] + 1; q.push(t); }
        }
        DIST[sp][carry].push(d);
      }
    }
  })();

  const EVAL = { score: 600, carry: 220, carryProg: 45, sleep: 30, threat: 140, danger: 30, dangerCarry: 160, guard: 40 };

  function evaluate(s, side, w) {
    w = w || EVAL;
    if (s.over) return s.winner === side ? 10000 : s.winner === 1 - side ? -10000 : 0;
    const g = grid(s);
    const reach = [new Array(CELLS), new Array(CELLS)];
    for (const p of s.pieces) if (p.r >= 0 && p.sleep === 0) for (const t of targets(s, p, g)) (reach[p.side][t] || (reach[p.side][t] = [])).push(p.sp);
    let v = 0;
    for (let sd = 0; sd < 2; sd++) {
      const sign = sd === side ? 1 : -1;
      let x = s.score[sd] * w.score;
      const enemyJar = JAR[1 - sd];
      const guardOn = g[enemyJar] >= 0 && s.pieces[g[enemyJar]].side === 1 - sd ? s.pieces[g[enemyJar]] : null;
      let bestThreat = 0;
      for (const p of s.pieces) {
        if (p.side !== sd || p.r < 0) continue;
        const cell = p.r * W + p.c;
        if (p.carry) {
          let d = 99;
          const dist = DIST[p.sp][1][cell];
          for (let c = 0; c < W; c++) { d = Math.min(d, dist[HOME[sd] * W + c]); if (CONFIG.carryDeliverTo === 'half') d = Math.min(d, dist[(sd === 0 ? H - 2 : 1) * W + c]); }
          x += w.carry + Math.max(0, 6 - d) * w.carryProg;
        } else if (s.jars[1 - sd] > 0) {
          // 對對方罐子的威脅：越近越大；罐子上的守衛剋我就打折
          let d = DIST[p.sp][0][cell][enemyJar] + p.sleep;
          if (guardOn) { const b = beats(p.sp, guardOn.sp); const gg = SPECIES[guardOn.sp].group; if (b <= 0 || gg === 'wall' || gg === 'spiky') d += 2; }
          bestThreat = Math.max(bestThreat, w.threat / (1 + d));
        }
        if (p.sleep > 0) x -= w.sleep;
        const th = reach[1 - sd][cell];
        const pg = SPECIES[p.sp].group;
        if (th && pg !== 'wall' && pg !== 'spiky' && th.some(t => beats(t, p.sp) > 0)) x -= p.carry ? w.dangerCarry : w.danger;
      }
      x += bestThreat;
      // 有自己人守罐子
      const myJar = JAR[sd];
      if (g[myJar] >= 0 && s.pieces[g[myJar]].side === sd) x += w.guard;
      v += sign * x;
    }
    return v;
  }

  // 出手類別（給隊長的小動作用）：以主要那一隻的走法判斷
  function category(s, side, act, g) {
    g = g || grid(s);
    if (!act.moves.length) return 'wait';
    let best = 'guard';
    const rank = { attack: 3, treat: 2, guard: 1 };
    for (const m of act.moves) {
      const p = s.pieces[m.pid];
      let c = 'guard';
      const o = g[m.to];
      if (o >= 0 && s.pieces[o].side !== side) c = 'attack';
      else if (p.carry || m.to === JAR[1 - side] || DIST[p.sp][0][m.to][JAR[1 - side]] < DIST[p.sp][0][p.r * W + p.c][JAR[1 - side]]) c = 'treat';
      if (rank[c] > rank[best]) best = c;
    }
    return best;
  }

  return { W, H, CELLS, HOME, JAR, DIRS, beats, newGame, clone, grid, targets, trapCells, singleMoves, legalActions, isLegal, resolve, evaluate, category, EVAL, DIST, WAIT };
})();

// ================================================================
// 電腦對手
// ================================================================
const AI = (() => {
  const { W } = Engine;
  function makeRng(seed) {
    let a = seed >>> 0;
    return () => { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
  }
  function softmax(vals, T) {
    let mx = -Infinity; for (const v of vals) if (v > mx) mx = v;
    const e = vals.map(v => Math.exp((v - mx) / Math.max(T, 0.01)));
    const sum = e.reduce((a, b) => a + b, 0);
    return e.map(x => x / sum);
  }
  function pick(dist, rng) { let r = rng(), acc = 0; for (let i = 0; i < dist.length; i++) { acc += dist[i]; if (r <= acc) return i; } return dist.length - 1; }
  const MODEL_T = 40;

  // 依推理層數預測對手（列 = 我，欄 = 對手）
  function levels(M, level) {
    const nI = M.length, nJ = M[0].length;
    let p = new Array(nI).fill(1 / nI), q = new Array(nJ).fill(1 / nJ);
    for (let k = 1; k <= level; k++) {
      const qv = []; for (let j = 0; j < nJ; j++) { let v = 0; for (let i = 0; i < nI; i++) v -= p[i] * M[i][j]; qv.push(v); }
      const pv = []; for (let i = 0; i < nI; i++) { let v = 0; for (let j = 0; j < nJ; j++) v += q[j] * M[i][j]; pv.push(v); }
      q = softmax(qv, MODEL_T); p = softmax(pv, MODEL_T);
    }
    return { p, q };
  }

  // 通用（A、B 模式）：整個指令一起算
  function thinkPlain(s, side, o) {
    const g = Engine.grid(s);
    const mine = Engine.legalActions(s, side, g), theirs = Engine.legalActions(s, 1 - side, g);
    const M = mine.map(a => theirs.map(b => Engine.evaluate(Engine.resolve(s, side === 0 ? [a, b] : [b, a]), side, o.w)));
    let q;
    if (o.oracle) q = theirs.map(b => sameAct(b, o.oracle) ? 1 : 0);
    else q = levels(M, o.depth - 1).q;
    const vals = mine.map((_, i) => { let v = 0; for (let j = 0; j < theirs.length; j++) v += q[j] * M[i][j]; return v; });
    const i = o.oracle ? vals.indexOf(Math.max(...vals)) : pick(softmax(vals, o.temp), o.rng);
    return { act: mine[i], cat: Engine.category(s, side, mine[i], g) };
  }
  const sameAct = (a, b) => a.trap === b.trap && a.moves.length === b.moves.length && a.moves.every(m => b.moves.some(x => x.pid === m.pid && x.to === m.to));

  // C 模式：走法和陷阱分開想
  function thinkC(s, side, o) {
    const g = Engine.grid(s);
    const mine = Engine.singleMoves(s, side, g), theirs = Engine.singleMoves(s, 1 - side, g);
    const myT = Engine.trapCells(s, side, g), opT = Engine.trapCells(s, 1 - side, g);
    const dest = m => m.length ? m[0].to : -1;
    // R[i][j][k]：k 的 bit0 = 我的陷阱抓到他、bit1 = 他的陷阱抓到我
    const R = mine.map(a => theirs.map(b => {
      const out = [];
      const myCatch = myT.includes(dest(b)), opCatch = opT.includes(dest(a));
      for (let k = 0; k < 4; k++) {
        let kk = k;
        if (!myCatch) kk &= ~1;
        if (!opCatch) kk &= ~2;
        if (kk !== k) { out.push(out[kk]); continue; }
        const ma = { moves: a, trap: k & 1 ? dest(b) : -1 }, mb = { moves: b, trap: k & 2 ? dest(a) : -1 };
        out.push(Engine.evaluate(Engine.resolve(s, side === 0 ? [ma, mb] : [mb, ma]), side, o.w));
      }
      return out;
    }));
    // 預測：先假設雙方陷阱平均亂放
    const rhoU = i => opT.includes(dest(mine[i])) ? 1 / opT.length : 0;
    const sigU = j => myT.includes(dest(theirs[j])) ? 1 / myT.length : 0;
    const eff = (i, j, rho, sig) => { const r = R[i][j]; return (1 - rho) * ((1 - sig) * r[0] + sig * r[1]) + rho * ((1 - sig) * r[2] + sig * r[3]); };
    const M0 = mine.map((_, i) => theirs.map((_, j) => eff(i, j, rhoU(i), sigU(j))));
    let q, rhoOf;
    if (o.oracle) {
      q = theirs.map(b => sameMoves(b, o.oracle.moves) ? 1 : 0);
      rhoOf = i => dest(mine[i]) === o.oracle.trap ? 1 : 0;
    } else {
      const L = levels(M0, Math.max(1, o.depth - 1));
      q = o.depth <= 1 ? new Array(theirs.length).fill(1 / theirs.length) : L.q;
      // 對手會把陷阱放在「他猜我會落腳」的地方
      const mass = {};
      L.p.forEach((pp, i) => { const d = dest(mine[i]); if (opT.includes(d)) mass[d] = (mass[d] || 0) + pp; });
      let tot = 0; for (const c of opT) tot += Math.pow((mass[c] || 0) + 0.02, 2);
      rhoOf = i => { const d = dest(mine[i]); return opT.includes(d) ? Math.pow((mass[d] || 0) + 0.02, 2) / tot : 0; };
    }
    // 每個走法搭配最好的陷阱
    const cand = [];
    mine.forEach((a, i) => {
      const rho = rhoOf(i);
      let base = 0; for (let j = 0; j < theirs.length; j++) base += q[j] * eff(i, j, rho, 0);
      const gain = {};
      for (let j = 0; j < theirs.length; j++) { const d = dest(theirs[j]); if (myT.includes(d)) gain[d] = (gain[d] || 0) + q[j] * (eff(i, j, rho, 1) - eff(i, j, rho, 0)); }
      const tv = myT.map(t => gain[t] || 0);
      for (let k = 0; k < myT.length; k++) cand.push({ i, trap: myT[k], v: base + tv[k] });
      if (!myT.length) cand.push({ i, trap: -1, v: base });
    });
    const vals = cand.map(c => c.v);
    const k = o.oracle ? vals.indexOf(Math.max(...vals)) : pick(softmax(vals, o.temp), o.rng);
    const act = { moves: mine[cand[k].i], trap: cand[k].trap };
    return { act, cat: Engine.category(s, side, act, g) };
  }
  const sameMoves = (a, b) => a.length === b.length && a.every(m => b.some(x => x.pid === m.pid && x.to === m.to));

  function think(s, side, o) {
    o = { depth: 2, temp: 30, rng: Math.random, ...o };
    return CONFIG.mode === 'C' ? thinkC(s, side, o) : thinkPlain(s, side, o);
  }
  return { think, makeRng, softmax, pick, levels };
})();
/*ENGINE-END*/
