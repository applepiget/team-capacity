'use strict';
const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const os = require('os');
const http = require('http');
const { loginPayload, toUserInfo } = require('C:/Users/Admin1/Desktop/aicoding实践/AI协作项目骨架_1796113401241215019/tests/auth-helper');

const BASE = 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const PORT = 9241;
const OUT = 'C:/Users/Admin1/Desktop/aicoding实践/AI协作项目骨架_1796113401241215019/tests/ui-report/embed';
const sleep = ms => new Promise(r => setTimeout(r, ms));

function postJson(url, payload) {
  return new Promise((resolve, reject) => {
    const data = JSON.stringify(payload || {});
    const req = http.request(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) }
    }, res => {
      let body = '';
      res.on('data', c => (body += c));
      res.on('end', () => { try { resolve(JSON.parse(body)); } catch (e) { reject(e); } });
    });
    req.on('error', reject);
    req.write(data); req.end();
  });
}

class Cdp {
  constructor(ws) { this.ws = ws; this.id = 0; this.pending = new Map();
    ws.addEventListener('message', ev => {
      const m = JSON.parse(ev.data);
      if (m.id && this.pending.has(m.id)) {
        const { resolve, reject } = this.pending.get(m.id);
        this.pending.delete(m.id);
        m.error ? reject(new Error(JSON.stringify(m.error))) : resolve(m.result);
      }
    });
  }
  send(method, params, sessionId) {
    const id = ++this.id;
    const payload = { id, method, params: params || {} };
    if (sessionId) payload.sessionId = sessionId;
    this.ws.send(JSON.stringify(payload));
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      setTimeout(() => { if (this.pending.has(id)) { this.pending.delete(id); reject(new Error('CDP timeout ' + method)); } }, 30000);
    });
  }
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const results = [];
  const check = (id, desc, pass, detail) => {
    results.push({ id, desc, pass: !!pass, detail });
    console.log((pass ? '  [PASS] ' : '  [FAIL] ') + id + ' ' + desc + (pass ? '' : ' -> ' + detail));
  };

  const admin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  const member = await postJson(API + '/udp-aplt/team/auth/login', { username: 'member07', password: 'Member@1234' });
  const leader = await postJson(API + '/udp-aplt/team/auth/login', { username: 'leader01', password: 'LeaderTest@1234' });
  if (admin.code !== 200) throw new Error('admin login fail');
  if (member.code !== 200) throw new Error('member login fail ' + JSON.stringify(member));

  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'embed-check-'));
  const browser = spawn(EDGE, ['--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--remote-debugging-port=' + PORT, '--user-data-dir=' + profile, '--window-size=1440,1000', 'about:blank'], { stdio: 'ignore' });
  let version = null;
  for (let i = 0; i < 40; i++) {
    try {
      version = await new Promise((resolve, reject) => {
        const req = http.get('http://127.0.0.1:' + PORT + '/json/version', res => {
          let b = ''; res.on('data', c => (b += c)); res.on('end', () => resolve(JSON.parse(b)));
        });
        req.on('error', reject);
      });
      break;
    } catch (e) { await sleep(500); }
  }
  if (!version) { browser.kill(); throw new Error('browser not ready'); }
  const ws = new WebSocket(version.webSocketDebuggerUrl);
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
  const cdp = new Cdp(ws);
  const target = await cdp.send('Target.createTarget', { url: 'about:blank' });
  const attached = await cdp.send('Target.attachToTarget', { targetId: target.targetId, flatten: true });
  const sid = attached.sessionId;
  await cdp.send('Page.enable', {}, sid);
  await cdp.send('Runtime.enable', {}, sid);

  async function evaluate(expr) {
    const r = await cdp.send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true }, sid);
    return r.result && r.result.value;
  }
  async function goto(url, ms) { await cdp.send('Page.navigate', { url }, sid); await sleep(ms || 3200); }
  async function inject(login) {
    await goto(BASE + '/login', 1800);
    await evaluate('localStorage.setItem("team_token",' + JSON.stringify(login.data.token) +
      ');localStorage.setItem("team_user",' + JSON.stringify(JSON.stringify(toUserInfo(login.data))) + ');"ok"');
  }
  async function shot(name) {
    const s = await cdp.send('Page.captureScreenshot', { format: 'png' }, sid);
    fs.writeFileSync(path.join(OUT, name + '.png'), Buffer.from(s.data, 'base64'));
  }

  // ---------- 管理员 ----------
  await inject(admin);
  await goto(BASE + '/line?view=evaluation', 3800);
  const adminState = await evaluate(`(function(){
    var nav = document.querySelector('.app-nav'); var side = document.querySelector('.line-side');
    return {
      navText: nav ? nav.innerText.replace(/\\n+/g,' ') : '',
      sideText: side ? side.innerText.replace(/\\n+/g,' ') : '',
      hasSummary: !!document.querySelector('.summary-row'),
      hasMemberTable: !!document.querySelector('.member-table'),
      body: document.body.innerText.slice(0, 400)
    };
  })()`);
  check('E01', '管理员条线排名左侧出现「主观评价」且菜单不再有独立主观评价项',
    adminState.sideText.indexOf('主观评价') > -1 && adminState.navText.indexOf('主观评价') < 0,
    JSON.stringify(adminState));
  check('E02', '管理员点击后右侧展示主观评价（统计卡 + 成员评价表）',
    adminState.hasSummary && adminState.hasMemberTable, JSON.stringify({ s: adminState.hasSummary, t: adminState.hasMemberTable }));
  await shot('admin-evaluation');

  // 切月度仍联动
  await evaluate(`(function(){
    var radios = document.querySelectorAll('.period-bar .el-radio-button');
    for (var i=0;i<radios.length;i++){ if((radios[i].innerText||'').trim()==='月度'){ radios[i].click(); return 'ok'; } }
    return 'miss';
  })()`);
  await sleep(2000);
  const monthLabel = await evaluate(`(function(){
    var el = document.querySelector('.summary-value--text'); return el ? el.innerText.trim() : '';
  })()`);
  const now = new Date();
  check('E03', '主观评价嵌入后周期切换联动（顶部月度选择生效）',
    monthLabel.indexOf(now.getFullYear() + '年') > -1 && monthLabel.indexOf((now.getMonth() + 1) + '月') > -1,
    monthLabel);
  await shot('admin-evaluation-month');

  // 回到普通条线
  await evaluate(`(function(){
    var items = document.querySelectorAll('.line-side .line-item');
    for (var i=0;i<items.length;i++){ if(items[i].className.indexOf('line-item--eval')<0){ items[i].click(); return 'ok'; } }
    return 'miss';
  })()`);
  await sleep(2600);
  const backState = await evaluate(`(function(){return {hasRank: !!document.querySelector('.rank-table'), hasEval: !!document.querySelector('.summary-row'), side: (document.querySelector('.line-side')||{}).innerText||''}})()`);
  check('E04', '点击普通条线可切回条线排名', backState.hasRank && !backState.hasEval, JSON.stringify(backState));
  await shot('admin-line-back');

  // ---------- 团队成员 ----------
  await inject(member);
  await goto(BASE + '/line', 3600);
  const memberState = await evaluate(`(function(){
    var side = document.querySelector('.line-side');
    return { side: side ? side.innerText.replace(/\\n+/g,' ') : '', hasEvalItem: !!document.querySelector('.line-item--eval'), hasSummary: !!document.querySelector('.summary-row') };
  })()`);
  check('E05', '团队成员条线排名左侧不展示「主观评价」',
    !memberState.hasEvalItem && memberState.side.indexOf('主观评价') < 0, JSON.stringify(memberState));
  await goto(BASE + '/line?view=evaluation', 3200);
  const memberDirect = await evaluate(`(function(){
    return { hasEvalItem: !!document.querySelector('.line-item--eval'), hasSummary: !!document.querySelector('.summary-row'), path: location.pathname + location.search };
  })()`);
  check('E06', '团队成员带 view=evaluation 参数也不展示主观评价',
    !memberDirect.hasEvalItem && !memberDirect.hasSummary, JSON.stringify(memberDirect));
  await shot('member-line');

  // 旧链接重定向（用管理员身份验证，成员本身无权查看评价视图）
  await inject(admin);
  await goto(BASE + '/line/evaluation', 3400);
  const legacy = await evaluate(`(function(){return {path: location.pathname, search: location.search, hasEval: !!document.querySelector('.summary-row')}})()`);
  check('E07', '旧链接 /line/evaluation 重定向到条线排名评价视图',
    legacy.path === '/line' && legacy.search.indexOf('view=evaluation') > -1 && legacy.hasEval,
    JSON.stringify(legacy));

  // ---------- 团队负责人 ----------
  if (leader.code === 200) {
    await inject(leader);
    await goto(BASE + '/line', 3600);
    const leaderState = await evaluate(`(function(){
      var side = document.querySelector('.line-side');
      return { hasEvalItem: !!document.querySelector('.line-item--eval'), side: side ? side.innerText.replace(/\\n+/g,' ') : '' };
    })()`);
    check('E08', '团队负责人可见「主观评价」入口（与系统管理员一致）', leaderState.hasEvalItem, JSON.stringify(leaderState));
    await shot('leader-line');
  } else {
    console.log('  [SKIP] leader login failed: ' + leader.msg);
  }

  fs.writeFileSync(path.join(OUT, 'report.json'), JSON.stringify({ results }, null, 2));
  ws.close();
  browser.kill();
  const failed = results.filter(r => !r.pass);
  console.log('\nPASS=' + (results.length - failed.length) + '/' + results.length);
  process.exit(failed.length ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
