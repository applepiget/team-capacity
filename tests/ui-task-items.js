/**
 * 任务需求项拆分 UI 冒烟：验证列表按任务展示、详情展示需求项与汇总、编辑弹窗需求项增删、
 * 成员按需求项改工作量。
 *
 * 用法（前后端都在运行时）：
 *   node tests/ui-task-items.js
 *
 * 副作用：会通过接口创建一个临时任务 ZZ任务需求项烟测-*，结束时删除（含参与人与需求项）。
 */

const { spawn } = require('child_process');
const { loginPayload, toUserInfo } = require('./auth-helper');
const fs = require('fs');
const path = require('path');
const os = require('os');

const BASE = process.env.BASE_URL || 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const OUT_DIR = path.join(__dirname, 'ui-report', 'task-items');
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const DEBUG_PORT = 9225;
const STORAGE_TOKEN = 'team_token';
const STORAGE_USER = 'team_user';
const TEMP_TASK_NO = 'ZZ-ITEM-SMOKE-001';
const TEMP_TASK_NAME = 'ZZ任务需求项烟测';
const MEMBER_PERSON_ID = '1900000000000000001';

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

function postJson(url, payload, token) {
  return new Promise((resolve, reject) => {
    const data = JSON.stringify(payload || {});
    const headers = { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) };
    if (token) {
      headers.token = token;
    }
    const req = require('http').request(url, { method: 'POST', headers }, res => {
      let body = '';
      res.on('data', c => (body += c));
      res.on('end', () => {
        try {
          resolve(JSON.parse(body));
        } catch (e) {
          reject(new Error('非 JSON 响应：' + body.slice(0, 200)));
        }
      });
    });
    req.on('error', reject);
    req.write(data);
    req.end();
  });
}

class Cdp {
  constructor(ws) {
    this.ws = ws;
    this.id = 0;
    this.pending = new Map();
    this.listeners = [];
    ws.addEventListener('message', ev => {
      const msg = JSON.parse(ev.data);
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id);
        this.pending.delete(msg.id);
        if (msg.error) {
          reject(new Error(msg.method + ' 失败：' + JSON.stringify(msg.error)));
        } else {
          resolve(msg.result);
        }
        return;
      }
      this.listeners.forEach(fn => fn(msg));
    });
  }

  send(method, params, sessionId) {
    const id = ++this.id;
    const payload = { id, method, params: params || {} };
    if (sessionId) {
      payload.sessionId = sessionId;
    }
    this.ws.send(JSON.stringify(payload));
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      setTimeout(() => {
        if (this.pending.has(id)) {
          this.pending.delete(id);
          reject(new Error('CDP 超时：' + method));
        }
      }, 30000);
    });
  }
}

async function main() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const managerLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  if (managerLogin.code !== 200) {
    throw new Error('管理员登录失败：' + JSON.stringify(managerLogin));
  }
  const managerToken = managerLogin.data.token;
  const memberLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('member', MEMBER_PERSON_ID));
  if (memberLogin.code !== 200) {
    throw new Error('成员登录失败：' + JSON.stringify(memberLogin));
  }

  const report = { checks: [], cleanup: null };
  let tempTaskId = null;
  let browser = null;
  let cdp = null;
  let sid = null;
  let target = null;
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-task-items-'));
  const problems = [];

  try {
    // 清理上次残留后创建临时任务（2 个需求项）
    await removeTaskByNo(managerToken, TEMP_TASK_NO);
    const created = await postJson(API + '/udp-aplt/team/task/create', {
      taskNo: TEMP_TASK_NO,
      taskName: TEMP_TASK_NAME,
      versionDesc: '有版本',
      ftDate: '2027-02-01',
      releaseDate: '2027-02-10',
      prodDate: '2027-02-20',
      members: [{ personId: MEMBER_PERSON_ID, isOwner: 1 }],
      items: [
        { itemName: '烟测需求项A', workload: 10, funcWorkload: 4, nonFuncWorkload: 2, controlWorkload: 1 },
        { itemName: '烟测需求项B', workload: 5, funcWorkload: 3 }
      ]
    }, managerToken);
    if (created.code !== 200) {
      throw new Error('创建临时任务失败：' + JSON.stringify(created));
    }
    tempTaskId = created.data.taskId;

    browser = spawn(EDGE, [
      '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--remote-debugging-port=' + DEBUG_PORT, '--user-data-dir=' + profile,
      '--window-size=1440,900', 'about:blank'
    ], { stdio: 'ignore' });

    let version = null;
    for (let i = 0; i < 40; i++) {
      try {
        version = await new Promise((resolve, reject) => {
          const req = require('http').get('http://127.0.0.1:' + DEBUG_PORT + '/json/version', res => {
            let body = '';
            res.on('data', c => (body += c));
            res.on('end', () => {
              try { resolve(JSON.parse(body)); } catch (e) { reject(e); }
            });
          });
          req.on('error', reject);
        });
        break;
      } catch (e) {
        await sleep(500);
      }
    }
    if (!version) {
      throw new Error('浏览器调试端口未就绪');
    }
    const ws = new WebSocket(version.webSocketDebuggerUrl);
    await new Promise((resolve, reject) => {
      ws.addEventListener('open', resolve);
      ws.addEventListener('error', reject);
    });
    cdp = new Cdp(ws);
    target = await cdp.send('Target.createTarget', { url: 'about:blank' });
    const attached = await cdp.send('Target.attachToTarget', { targetId: target.targetId, flatten: true });
    sid = attached.sessionId;
    cdp.listeners.push(msg => {
      if (msg.sessionId !== sid) {
        return;
      }
      if (msg.method === 'Runtime.exceptionThrown') {
        const d = msg.params.exceptionDetails;
        problems.push('未捕获异常：' + ((d.exception && d.exception.description) || d.text));
      }
      if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
        problems.push('console.error：' + msg.params.args.map(a => a.value || a.description || '').join(' '));
      }
    });
    await cdp.send('Page.enable', {}, sid);
    await cdp.send('Runtime.enable', {}, sid);

    const evaluate = async expression => {
      const result = await cdp.send('Runtime.evaluate',
        { expression, returnByValue: true, awaitPromise: true }, sid);
      if (result.exceptionDetails) {
        throw new Error('页面脚本报错：' + JSON.stringify(result.exceptionDetails));
      }
      return result.result.value;
    };
    const goto = async (url, waitMs) => {
      await cdp.send('Page.navigate', { url }, sid);
      await sleep(waitMs || 2800);
    };
    const setLogin = async (token, user) => {
      await evaluate(
        'localStorage.setItem(' + JSON.stringify(STORAGE_TOKEN) + ', ' + JSON.stringify(token) + ');' +
        'localStorage.setItem(' + JSON.stringify(STORAGE_USER) + ', ' + JSON.stringify(JSON.stringify(user)) + '); "ok"'
      );
    };
    const check = (name, pass, detail) => {
      report.checks.push({ name, pass: !!pass, detail: detail === undefined ? '' : String(detail) });
      console.log('[' + (pass ? 'OK' : 'FAIL') + '] ' + name + (detail !== undefined ? ' — ' + detail : ''));
    };

    await goto(BASE + '/login', 2500);
    await setLogin(managerToken, {
      userId: managerLogin.data.userId,
      username: managerLogin.data.username,
      personId: managerLogin.data.personId,
      personName: managerLogin.data.personName,
      roles: managerLogin.data.roles || [],
      permissions: managerLogin.data.permissions || [],
      dataScope: managerLogin.data.dataScope || 'ALL',
      mustChangePwd: !!managerLogin.data.mustChangePwd
    });

    // ---------- 1) 任务列表：一行一个任务，只展示任务名称 ----------
    await goto(BASE + '/task', 3200);
    await evaluate(`new Promise(function(resolve){
      var n = 0;
      var t = setInterval(function(){
        if (document.querySelectorAll('.el-table__body-wrapper tbody tr').length > 0 || ++n > 30) {
          clearInterval(t); resolve(true);
        }
      }, 200);
    })`);
    const listInfo = await evaluate(`(function(){
      var headers = Array.prototype.map.call(document.querySelectorAll('.el-table__header-wrapper th .cell'), function(n){return n.innerText.trim()});
      var rows = Array.prototype.map.call(document.querySelectorAll('.el-table__body-wrapper tbody tr'), function(tr){return tr.innerText.replace(/\\s+/g,' ').trim()});
      var analyst = rows.filter(function(t){return t.indexOf('分析师工作台2026年功能优化') > -1})[0] || '';
      // 本脚本先创建了一条临时烟测任务（ZZ任务需求项烟测），列表统计时排除它
      var realRows = rows.filter(function(t){return t.indexOf('ZZ任务需求项烟测') === -1});
      return { headers: headers, rowCount: realRows.length, totalRows: rows.length, analyst: analyst, hasReqColumn: headers.some(function(h){return h.indexOf('需求项') > -1}) };
    })()`);
    check('列表表头为「任务名称」且无需求项列', listInfo.headers.indexOf('任务名称') > -1 && !listInfo.hasReqColumn, listInfo.headers.join('|'));
    check('列表一行一个任务（12 条，不含临时烟测任务）', listInfo.rowCount === 12, 'rows=' + listInfo.rowCount + ',total=' + listInfo.totalRows);
    check('列表不展示需求项内容（无需求项名称）', listInfo.analyst.indexOf('完善图计算能力') === -1, listInfo.analyst);
    check('分析师任务展示汇总开发工作量 555 人天', listInfo.analyst.indexOf('555 人天') > -1, listInfo.analyst);

    // 进入分析师任务详情
    await evaluate(`(function(){
      var rows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
      for (var i = 0; i < rows.length; i++) {
        if (rows[i].innerText.indexOf('分析师工作台2026年功能优化') > -1) {
          var btn = rows[i].querySelector('.task-link');
          if (btn) { btn.click(); return 'clicked'; }
        }
      }
      return 'not-found';
    })()`);
    await sleep(2800);
    const detailInfo = await evaluate(`(function(){
      var panels = Array.prototype.map.call(document.querySelectorAll('.section-panel'), function(p){
        var title = p.querySelector('.section-title');
        return title ? title.innerText.trim() : '';
      });
      var itemPanel = null;
      Array.prototype.forEach.call(document.querySelectorAll('.section-panel'), function(p){
        var title = p.querySelector('.section-title');
        if (title && title.innerText.trim() === '需求项') { itemPanel = p; }
      });
      var itemRows = itemPanel ? Array.prototype.map.call(itemPanel.querySelectorAll('.el-table__body-wrapper tbody tr'), function(tr){return tr.innerText.replace(/\\s+/g,' ').trim()}) : [];
      var hint = itemPanel ? (itemPanel.querySelector('.table-hint') || {innerText:''}).innerText.trim() : '';
      var labels = Array.prototype.map.call(document.querySelectorAll('.field-label'), function(n){return n.innerText.trim()});
      var layout = { width: document.documentElement.scrollWidth, client: document.documentElement.clientWidth };
      return {
        url: location.pathname,
        hasItemPanel: !!itemPanel,
        itemRows: itemRows,
        hint: hint,
        basicHasReqItemName: labels.indexOf('需求项名称') > -1,
        layout: layout
      };
    })()`);
    check('详情存在「需求项」区块', detailInfo.hasItemPanel, detailInfo.url);
    check('详情展示 5 个需求项', detailInfo.itemRows.length === 5, detailInfo.itemRows.join(' || ').slice(0, 200));
    check('需求项含开发工作量且合计正确',
      detailInfo.itemRows.some(r => r.indexOf('完善图计算能力') > -1 && r.indexOf('258') > -1) &&
      detailInfo.itemRows.some(r => r.indexOf('平台工具能力提升') > -1 && r.indexOf('18') > -1),
      detailInfo.itemRows.slice(0, 2).join(' || ').slice(0, 200));
    check('详情汇总文案 555 人天 / 633 人天', detailInfo.hint.indexOf('555') > -1 && detailInfo.hint.indexOf('633') > -1, detailInfo.hint);
    check('基本信息不再展示需求项名称字段', !detailInfo.basicHasReqItemName);

    // ---------- 2) 编辑弹窗：需求项可增删、自动合计 ----------
    await evaluate(`(function(){
      var bs = document.querySelectorAll('.hero-actions button');
      for (var i = 0; i < bs.length; i++) {
        if (bs[i].innerText.trim() === '编辑') { bs[i].click(); return 'clicked'; }
      }
      return 'not-found';
    })()`);
    await sleep(1200);
    const formInfo = await evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"])');
      if (!dlg) return null;
      var cards = dlg.querySelectorAll('.item-card');
      var total = (dlg.querySelector('.item-total') || {innerText:''}).innerText.replace(/\\s+/g,' ').trim();
      var names = Array.prototype.map.call(dlg.querySelectorAll('.item-card input'), function(n){return n.value}).filter(function(v){return v && v.indexOf('能力') > -1 || v && v.indexOf('指标') > -1 || v && v.indexOf('tbds') > -1});
      return { cards: cards.length, total: total, names: names };
    })()`);
    check('编辑弹窗展示 5 个需求项卡片', formInfo && formInfo.cards === 5, formInfo && formInfo.cards);
    check('编辑弹窗自动合计 633.0 / 555.0', formInfo && formInfo.total.indexOf('633.0') > -1 && formInfo.total.indexOf('555.0') > -1, formInfo && formInfo.total);
    await evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"])');
      var btn = dlg.querySelector('.item-add-btn');
      if (btn) { btn.click(); return 'clicked'; }
      return 'not-found';
    })()`);
    await sleep(400);
    const afterAdd = await evaluate(`document.querySelectorAll('.el-dialog__wrapper:not([style*="display: none"]) .item-card').length`);
    check('点击「添加需求项」新增一行', afterAdd === 6, 'cards=' + afterAdd);
    await evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"])');
      var bs = dlg.querySelectorAll('.el-dialog__footer button');
      for (var i = 0; i < bs.length; i++) {
        if (bs[i].innerText.trim() === '取消') { bs[i].click(); return 'cancel'; }
      }
      return 'not-found';
    })()`);
    await sleep(500);

    // ---------- 3) 成员按需求项改工作量 ----------
    await setLogin(memberLogin.data.token, toUserInfo(memberLogin.data));
    await goto(BASE + '/task/detail/' + tempTaskId, 3000);
    const memberDetail = await evaluate(`(function(){
      var btn = null;
      var bs = document.querySelectorAll('.hero-actions button');
      for (var i = 0; i < bs.length; i++) {
        if (bs[i].innerText.trim() === '改工作量') { btn = bs[i]; }
      }
      if (!btn) { return { hasBtn: false }; }
      btn.click();
      return { hasBtn: true };
    })()`);
    check('参与人成员在详情可见「改工作量」入口', memberDetail.hasBtn);
    await sleep(900);
    const wlInfo = await evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"])');
      if (!dlg) return null;
      var rows = dlg.querySelectorAll('.el-table__body-wrapper tbody tr');
      var total = (dlg.querySelector('.workload-total') || {innerText:''}).innerText.replace(/\\s+/g,' ').trim();
      return { rows: rows.length, total: total, firstRow: rows[0] ? rows[0].innerText.replace(/\\s+/g,' ').trim() : '' };
    })()`);
    check('改工作量弹窗按需求项列出 2 行', wlInfo && wlInfo.rows === 2, wlInfo && wlInfo.firstRow);
    check('改工作量弹窗合计 15.0 人天', wlInfo && wlInfo.total.indexOf('15.0') > -1, wlInfo && wlInfo.total);
    // 把第一行需求项总工作量从 10 改成 12
    await evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"])');
      var inp = dlg.querySelector('.el-table__body-wrapper tbody tr input.el-input__inner');
      if (!inp) { return 'no-input'; }
      inp.focus();
      inp.value = '12';
      inp.dispatchEvent(new Event('input', { bubbles: true }));
      inp.dispatchEvent(new Event('change', { bubbles: true }));
      inp.dispatchEvent(new Event('blur', { bubbles: true }));
      return inp.value;
    })()`);
    await sleep(400);
    await evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"])');
      var bs = dlg.querySelectorAll('.el-dialog__footer button');
      for (var i = 0; i < bs.length; i++) {
        if (bs[i].innerText.trim() === '保存') { bs[i].click(); return 'clicked'; }
      }
      return 'not-found';
    })()`);
    await sleep(1800);
    const afterChange = await evaluate(`(function(){
      var panel = null;
      Array.prototype.forEach.call(document.querySelectorAll('.section-panel'), function(p){
        var title = p.querySelector('.section-title');
        if (title && title.innerText.trim() === '需求项') { panel = p; }
      });
      var hint = panel ? (panel.querySelector('.table-hint') || {innerText:''}).innerText.replace(/\\s+/g,' ').trim() : '';
      var first = panel ? (panel.querySelector('.el-table__body-wrapper tbody tr') || {innerText:''}).innerText.replace(/\\s+/g,' ').trim() : '';
      return { hint: hint, first: first };
    })()`);
    check('成员改工作量后总工作量合计变为 17 人天、开发工作量仍 10 人天',
      afterChange.hint.indexOf('17 人天') > -1 && afterChange.hint.indexOf('10 人天') > -1, afterChange.hint);
    check('成员改工作量后该需求项总工作量 12.0，开发工作量不变', afterChange.first.indexOf('烟测需求项A') > -1 && afterChange.first.indexOf('12') > -1, afterChange.first);

    const apiAfter = await postJson(API + '/udp-aplt/team/task/detail', { taskId: tempTaskId }, managerToken);
    const taskAfter = apiAfter.data || {};
    check('接口回读：任务总工作量 17.0、开发工作量仍 10.0',
      Number(taskAfter.workload) === 17 && Number(taskAfter.devWorkload) === 10,
      'workload=' + taskAfter.workload + ',dev=' + taskAfter.devWorkload);

    report.problems = problems;
    const fatal = problems.filter(p => p.indexOf('sockjs') === -1);
    check('页面控制台无报错', fatal.length === 0, fatal.join(' | ').slice(0, 300));

    const failed = report.checks.filter(c => !c.pass);
    report.verdict = failed.length === 0 ? 'PASS' : 'FAIL';
    fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify(report, null, 2));
    console.log('=== verdict: ' + report.verdict + ' (' + report.checks.length + ' checks, ' + failed.length + ' failed)');
    if (failed.length > 0) {
      throw new Error('存在 ' + failed.length + ' 项未通过');
    }
  } finally {
    // 清理临时任务及其需求项、参与人
    try {
      if (tempTaskId) {
        const del = await postJson(API + '/udp-aplt/team/task/delete', { taskId: tempTaskId }, managerToken);
        const remain = await postJson(API + '/udp-aplt/team/task/list',
          { pageNo: 1, pageSize: 10, keyword: TEMP_TASK_NO }, managerToken);
        report.cleanup = {
          deleteCode: del.code,
          remaining: (remain.data && remain.data.total) || 0
        };
        fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify(report, null, 2));
        console.log('清理临时任务：deleteCode=' + del.code + '，剩余=' + report.cleanup.remaining);
      }
    } catch (e) {
      console.log('清理失败：' + e.message);
    }
    if (cdp && target) {
      await cdp.send('Target.closeTarget', { targetId: target.targetId }).catch(() => {});
    }
    if (browser) {
      browser.kill();
    }
    try {
      fs.rmSync(profile, { recursive: true, force: true });
    } catch (e) {
      // 忽略
    }
  }
}

/** 按任务编号删除遗留的临时烟测任务（幂等） */
async function removeTaskByNo(token, taskNo) {
  const list = await postJson(API + '/udp-aplt/team/task/list', { pageNo: 1, pageSize: 10, keyword: taskNo }, token);
  const rows = (list.data && list.data.list) || [];
  for (const row of rows) {
    if (row.taskNo === taskNo) {
      await postJson(API + '/udp-aplt/team/task/delete', { taskId: row.taskId }, token);
    }
  }
}

main().then(() => process.exit(0), err => {
  console.error('UI 冒烟失败：' + err.message);
  process.exit(1);
});
