'use strict';
/**
 * 主观评价成员拖拽排名 UI 验证（临时脚本）：拖拽 / 编辑名次 / 并列 / 保存 / 刷新持久化。
 */
const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const os = require('os');
const http = require('http');
const { loginPayload, toUserInfo } = require('./auth-helper');

const BASE = 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const PORT = 9242;
const OUT = path.join(__dirname, 'ui-report', 'rank');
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
      res.on('end', () => { try { resolve(JSON.parse(body)); } catch (e) { reject(new Error(body.slice(0, 200))); } });
    });
    req.on('error', reject);
    req.write(data); req.end();
  });
}

class Cdp {
  constructor(ws) {
    this.ws = ws; this.id = 0; this.pending = new Map();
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
  if (admin.code !== 200) throw new Error('admin login failed');

  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'rank-check-'));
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
    if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails).slice(0, 300));
    return r.result && r.result.value;
  }
  async function goto(url, ms) { await cdp.send('Page.navigate', { url }, sid); await sleep(ms || 3200); }
  async function shot(name) {
    const s = await cdp.send('Page.captureScreenshot', { format: 'png' }, sid);
    fs.writeFileSync(path.join(OUT, name + '.png'), Buffer.from(s.data, 'base64'));
  }

  await goto(BASE + '/login', 1800);
  await evaluate('localStorage.setItem("team_token",' + JSON.stringify(admin.data.token) +
    ');localStorage.setItem("team_user",' + JSON.stringify(JSON.stringify(toUserInfo(admin.data))) + ');"ok"');
  await goto(BASE + '/line?view=evaluation', 3800);

  const initial = await evaluate(`(function(){
    var rows = document.querySelectorAll('.rank-row');
    var names = [], ranks = [];
    for (var i=0;i<rows.length;i++){
      names.push((rows[i].querySelector('.member-name')||{}).innerText||'');
      var inp = rows[i].querySelector('.rank-input input');
      ranks.push(inp ? inp.value : '');
    }
    return { count: rows.length, names: names, ranks: ranks, hasHandle: !!document.querySelector('.drag-handle'), hasSave: document.body.innerText.indexOf('保存排名') > -1 };
  })()`);
  check('R01', '成员列表展示拖拽手柄、名次可编辑与保存按钮',
    initial.count > 2 && initial.hasHandle && initial.hasSave && initial.ranks[0] === '1',
    JSON.stringify(initial));

  // 拖拽：把第 1 行拖到第 3 行位置
  const afterDrag = await evaluate(`(function(){
    var rows = document.querySelectorAll('.rank-row');
    var dt = new DataTransfer();
    function fire(el, type){ el.dispatchEvent(new DragEvent(type, { bubbles: true, cancelable: true, dataTransfer: dt })); }
    var handle = rows[0].querySelector('.drag-handle');
    fire(handle, 'dragstart');
    fire(rows[2], 'dragover');
    fire(rows[2], 'drop');
    fire(handle, 'dragend');
    return 'ok';
  })()`);
  await sleep(600);
  const dragged = await evaluate(`(function(){
    var rows = document.querySelectorAll('.rank-row');
    var names = [], ranks = [];
    for (var i=0;i<rows.length;i++){
      names.push((rows[i].querySelector('.member-name')||{}).innerText||'');
      var inp = rows[i].querySelector('.rank-input input');
      ranks.push(inp ? Number(inp.value) : null);
    }
    return { names: names, ranks: ranks, dirty: !!document.querySelector('.rank-dirty') };
  })()`);
  const expected = initial.names.slice();
  const moved = expected.splice(0, 1)[0];
  expected.splice(2, 0, moved);
  const seq = expected.map((_, i) => i + 1);
  check('R02', '拖拽第 1 名到第 3 位后顺序与名次自动重排（1..N）',
    JSON.stringify(dragged.names) === JSON.stringify(expected)
      && JSON.stringify(dragged.ranks) === JSON.stringify(seq) && dragged.dirty,
    JSON.stringify({ names: dragged.names, expect: expected, ranks: dragged.ranks, dirty: dragged.dirty }));
  await shot('after-drag');

  // 手动修改第 2 行名次为 1，形成并列
  await evaluate(`(function(){
    var rows = document.querySelectorAll('.rank-row');
    var input = rows[1].querySelector('.rank-input input');
    var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    setter.call(input, '1');
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.dispatchEvent(new Event('change', { bubbles: true }));
    return 'ok';
  })()`);
  await sleep(600);
  const tieState = await evaluate(`(function(){
    var rows = document.querySelectorAll('.rank-row');
    var names = [], ranks = [];
    for (var i=0;i<rows.length;i++){
      names.push((rows[i].querySelector('.member-name')||{}).innerText||'');
      ranks.push(Number((rows[i].querySelector('.rank-input input')||{}).value));
    }
    return { names: names, ranks: ranks, dirty: !!document.querySelector('.rank-dirty') };
  })()`);
  check('R03', '编辑名次允许并列（第 2 行改为 1 后两人同为第 1 名）',
    tieState.ranks[0] === 1 && tieState.ranks[1] === 1 && tieState.ranks[2] === 3 && tieState.dirty,
    JSON.stringify(tieState));
  await shot('after-tie');

  // 点击保存排名
  await evaluate(`(function(){
    var btns = document.querySelectorAll('.rank-actions .el-button');
    for (var i=0;i<btns.length;i++){
      if ((btns[i].innerText||'').indexOf('保存排名') > -1) { btns[i].click(); return 'ok'; }
    }
    return 'miss';
  })()`);
  await sleep(1800);
  const afterSave = await evaluate(`(function(){ return { dirty: !!document.querySelector('.rank-dirty'), msg: (document.querySelector('.el-message')||{}).innerText||'' }; })()`);
  check('R04', '点击保存排名后提示成功且不再显示未保存标记', !afterSave.dirty && afterSave.msg.indexOf('已保存') > -1, JSON.stringify(afterSave));

  // 刷新页面验证持久化（含并列）
  await goto(BASE + '/line?view=evaluation', 3800);
  const reloaded = await evaluate(`(function(){
    var rows = document.querySelectorAll('.rank-row');
    var names = [], ranks = [];
    for (var i=0;i<rows.length;i++){
      names.push((rows[i].querySelector('.member-name')||{}).innerText||'');
      ranks.push(Number((rows[i].querySelector('.rank-input input')||{}).value));
    }
    return { names: names, ranks: ranks, dirty: !!document.querySelector('.rank-dirty') };
  })()`);
  check('R05', '刷新页面后排名顺序与并列名次保持已保存结果',
    JSON.stringify(reloaded.names) === JSON.stringify(tieState.names)
      && JSON.stringify(reloaded.ranks) === JSON.stringify(tieState.ranks) && !reloaded.dirty,
    JSON.stringify(reloaded));
  await shot('after-reload');

  fs.writeFileSync(path.join(OUT, 'report.json'), JSON.stringify({ results }, null, 2));
  ws.close();
  browser.kill();
  const failed = results.filter(r => !r.pass);
  console.log('\nPASS=' + (results.length - failed.length) + '/' + results.length);
  process.exit(failed.length ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
