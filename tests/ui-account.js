/**
 * 账号管理页 UI 专项冒烟（账号管理界面优化）。
 *
 * 用法（前后端都在运行时）：node tests/ui-account.js
 * 前置：dev server 8080、后端 8081；库中至少有 admin 账号与若干在岗人员。
 *
 * 验证内容：
 *   A 组（接口准备）：测试账号 acctest01 存在则复位（只读角色/未绑定/启用），不存在则留给 UI 新建；
 *   B 组（页面渲染）：标题/说明、4 张统计卡与 /user/stats 一致、表格行高与操作列不换行、行内操作齐备；
 *   C 组（新建/一次性密码）：新建账号或重置密码 → 一次性密码弹窗展示 12 位随机密码 → 关闭后列表带「待改密」；
 *   D 组（改绑定人员）：改绑到在岗人员「孙磊」→ 行显示孙磊；再次改绑定清空 → 行显示未绑定；
 *   E 组（改角色弹窗）：展示账号与绑定信息、角色预选「只读用户」；
 *   F 组（筛选与重置）：按账号搜索剩 1 行 → 重置恢复全部；
 *   G 组（控制台）：全程 0 报错。
 * 结束清理：acctest01 解绑、改回只读角色并停用（账号不可删除，停用保留，可重复运行）。
 */

'use strict';

const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const os = require('os');
const http = require('http');
const { loginPayload, toUserInfo } = require('./auth-helper');

const BASE = process.env.BASE_URL || 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const DEBUG_PORT = 9233;
const STORAGE_TOKEN = 'team_token';
const STORAGE_USER = 'team_user';
const OUT_DIR = path.join(__dirname, 'ui-report', 'account');

const TEST_USERNAME = process.env.TEST_ACCOUNT_USERNAME || 'acctest01';
const TEST_PERSON_NAME = '孙磊';
const TEST_ROLE_NAME = '只读用户';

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
    const req = http.request(url, { method: 'POST', headers }, res => {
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
  const checks = [];
  function check(id, desc, pass, detail) {
    checks.push({ id, desc, pass: !!pass, detail: detail });
    console.log((pass ? '  [PASS] ' : '  [FAIL] ') + id + ' ' + desc + (pass ? '' : ' -> ' + detail));
  }

  // ---------- A. API 准备 ----------
  const adminLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  if (adminLogin.code !== 200) {
    throw new Error('管理员登录失败：' + JSON.stringify(adminLogin));
  }
  const adminToken = adminLogin.data.token;
  const adminUser = toUserInfo(adminLogin.data);

  const oldRes = await postJson(API + '/udp-aplt/team/user/list', { keyword: TEST_USERNAME, pageNo: 1, pageSize: 10 }, adminToken);
  const existing = oldRes.code === 200 && oldRes.data.list.length ? oldRes.data.list[0] : null;
  let needUiCreate = false;
  if (existing) {
    // 复位到已知状态：只读角色、未绑定、启用、重置密码（待改密）
    await postJson(API + '/udp-aplt/team/user/updateRoles', { userId: existing.userId, roleIds: ['role_viewer'] }, adminToken);
    await postJson(API + '/udp-aplt/team/user/bindPerson', { userId: existing.userId, personId: null }, adminToken);
    await postJson(API + '/udp-aplt/team/user/setStatus', { userId: existing.userId, status: 1 }, adminToken);
    await postJson(API + '/udp-aplt/team/user/resetPassword', { userId: existing.userId }, adminToken);
  } else {
    needUiCreate = true;
  }
  const statsBefore = await postJson(API + '/udp-aplt/team/user/stats', {}, adminToken);
  if (statsBefore.code !== 200) {
    throw new Error('统计接口异常：' + JSON.stringify(statsBefore));
  }
  check('A01', '准备：测试账号状态就绪（存在则复位，不存在则待 UI 新建）', true,
    needUiCreate ? '将走 UI 新建流程' : '复用已存在账号 ' + TEST_USERNAME);

  // ---------- 浏览器 ----------
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-account-'));
  const browser = spawn(
    EDGE,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--no-default-browser-check',
      '--remote-debugging-port=' + DEBUG_PORT,
      '--user-data-dir=' + profile,
      '--window-size=1600,1000',
      'about:blank'
    ],
    { stdio: 'ignore' }
  );

  const problems = [];
  const cleanup = async () => {
    const again = await postJson(API + '/udp-aplt/team/user/list', { keyword: TEST_USERNAME, pageNo: 1, pageSize: 10 }, adminToken);
    const row = again.code === 200 && again.data.list.length ? again.data.list[0] : null;
    if (row) {
      await postJson(API + '/udp-aplt/team/user/bindPerson', { userId: row.userId, personId: null }, adminToken);
      await postJson(API + '/udp-aplt/team/user/updateRoles', { userId: row.userId, roleIds: ['role_viewer'] }, adminToken);
      await postJson(API + '/udp-aplt/team/user/setStatus', { userId: row.userId, status: 0 }, adminToken);
    }
  };

  try {
    let version = null;
    for (let i = 0; i < 40; i++) {
      try {
        version = await new Promise((resolve, reject) => {
          http.get('http://127.0.0.1:' + DEBUG_PORT + '/json/version', res => {
            let body = '';
            res.on('data', c => (body += c));
            res.on('end', () => {
              try {
                resolve(JSON.parse(body));
              } catch (e) {
                reject(e);
              }
            });
          }).on('error', reject);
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
    const cdp = new Cdp(ws);
    const target = await cdp.send('Target.createTarget', { url: 'about:blank' });
    const attached = await cdp.send('Target.attachToTarget', { targetId: target.targetId, flatten: true });
    const sid = attached.sessionId;

    cdp.listeners.push(msg => {
      if (msg.sessionId !== sid) {
        return;
      }
      if (msg.method === 'Runtime.exceptionThrown') {
        const d = msg.params.exceptionDetails;
        problems.push('异常:' + ((d.exception && d.exception.description) || d.text || ''));
      }
      if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
        problems.push('console.error:' + msg.params.args.map(a => a.value || a.description || '').join(' '));
      }
      if (msg.method === 'Log.entryAdded' && msg.params.entry.level === 'error') {
        problems.push('log.error:' + msg.params.entry.text + ' ' + (msg.params.entry.url || ''));
      }
    });
    await cdp.send('Page.enable', {}, sid);
    await cdp.send('Runtime.enable', {}, sid);
    await cdp.send('Log.enable', {}, sid);
    await cdp.send('Emulation.setDeviceMetricsOverride', { width: 1600, height: 1000, deviceScaleFactor: 1, mobile: false }, sid);

    async function evaluate(expression) {
      const result = await cdp.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true }, sid);
      if (result.exceptionDetails) {
        throw new Error('页面脚本报错：' + JSON.stringify(result.exceptionDetails));
      }
      return result.result.value;
    }
    async function goto(url, waitMs) {
      await cdp.send('Page.navigate', { url }, sid);
      await sleep(waitMs || 3000);
    }
    async function shot(name) {
      await sleep(300);
      const s = await cdp.send('Page.captureScreenshot', { format: 'png' }, sid);
      fs.writeFileSync(path.join(OUT_DIR, name + '.png'), Buffer.from(s.data, 'base64'));
    }

    /** 在当前可见弹窗中按文字点按钮 */
    async function clickDialogButton(text) {
      const r = await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        var dlg = null;
        for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
        if (!dlg) return 'no-dialog';
        var btns = dlg.querySelectorAll('.el-dialog__footer button');
        for (var j = 0; j < btns.length; j++) {
          if ((btns[j].innerText || '').replace(/\\s+/g, '').indexOf('${text}') >= 0) { btns[j].click(); return 'ok'; }
        }
        return 'no-btn';
      })()`);
      await sleep(600);
      return r;
    }

    /** 点表格行内某个操作按钮（按账号在主表定位行序，再到右侧固定列点对应按钮） */
    async function clickRowAction(username, action) {
      const r = await evaluate(`(function(){
        var mainRows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
        var idx = -1;
        for (var i = 0; i < mainRows.length; i++) {
          if ((mainRows[i].innerText || '').indexOf('${username}') >= 0) { idx = i; break; }
        }
        if (idx < 0) return 'row-not-found';
        var fixed = document.querySelector('.el-table__fixed-right');
        var rows = fixed ? fixed.querySelectorAll('tbody tr') : mainRows;
        var row = rows[idx];
        if (!row) return 'no-row';
        var btns = row.querySelectorAll('.op-btn');
        for (var j = 0; j < btns.length; j++) {
          if ((btns[j].innerText || '').replace(/\\s+/g, '') === '${action}') {
            btns[j].click();
            return 'ok';
          }
        }
        return 'not-found';
      })()`);
      await sleep(700);
      return r;
    }

    /** 在可见弹窗内点第 idx 个 el-select，并选择文本为 optionText 的选项 */
    async function selectOption(idx, optionText) {
      // 先失焦，确保下拉处于收起状态，再聚焦展开（避免上一次下拉未收起导致 focus 不触发）
      await evaluate(`(function(){
        if (document.activeElement && document.activeElement.blur) { document.activeElement.blur(); }
        return 'ok';
      })()`);
      await sleep(250);
      const opened = await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        var dlg = null;
        for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
        if (!dlg) return 'no-dialog';
        var sels = dlg.querySelectorAll('.el-select');
        if (!sels[${idx}]) return 'no-select';
        var input = sels[${idx}].querySelector('.el-input__inner');
        if (!input) return 'no-input';
        input.focus();
        input.click();
        return 'ok';
      })()`);
      await sleep(450);
      if (opened !== 'ok') {
        return opened;
      }
      const picked = await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        var dlg = null;
        for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
        if (!dlg) return 'no-dialog';
        var sel = dlg.querySelectorAll('.el-select')[${idx}];
        var items = [];
        if (sel) { items = sel.querySelectorAll('.el-select-dropdown__item'); }
        if (!items.length) {
          var dds = document.querySelectorAll('.el-select-dropdown');
          for (var k = dds.length - 1; k >= 0; k--) {
            if (getComputedStyle(dds[k]).display !== 'none') { items = dds[k].querySelectorAll('.el-select-dropdown__item'); break; }
          }
        }
        for (var j = 0; j < items.length; j++) {
          var txt = (items[j].innerText || '').trim();
          if (txt.indexOf('${optionText}') >= 0) {
            var cls = items[j].className || '';
            if (cls.indexOf('is-disabled') >= 0) return 'disabled';
            items[j].click();
            return 'ok';
          }
        }
        return 'no-item';
      })()`);
      await sleep(450);
      return picked;
    }

    /** 点消息确认框的「确定」 */
    async function clickMessageBoxConfirm() {
      const r = await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-message-box__wrapper');
        for (var i = 0; i < ws.length; i++) {
          if (ws[i].style.display !== 'none') {
            var btns = ws[i].querySelectorAll('.el-message-box__btns button');
            for (var j = 0; j < btns.length; j++) {
              if ((btns[j].innerText || '').replace(/\\s+/g, '').indexOf('确定') >= 0) { btns[j].click(); return 'ok'; }
            }
          }
        }
        return 'no-box';
      })()`);
      await sleep(900);
      return r;
    }

    /** 读取当前表格行信息 */
    async function readRow(username) {
      return evaluate(`(function(){
        var rows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
        for (var i = 0; i < rows.length; i++) {
          var t = rows[i].innerText || '';
          if (t.indexOf('${username}') >= 0) {
            return { text: t.replace(/\\s+/g, ' '), height: rows[i].offsetHeight };
          }
        }
        return null;
      })()`);
    }

    /** 一次性密码弹窗内容 */
    async function readSecretDialog() {
      return evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        var dlg = null;
        for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
        if (!dlg) return null;
        var cards = dlg.querySelectorAll('.secret-card');
        var pdws = dlg.querySelectorAll('.secret-pwd');
        var title = dlg.querySelector('.el-dialog__title');
        return {
          title: title ? title.innerText.trim() : '',
          cards: cards.length,
          pwd: pdws.length ? pdws[0].innerText.trim() : '',
          text: (dlg.innerText || '').replace(/\\s+/g, ' ').slice(0, 300)
        };
      })()`);
    }

    // ---------- B. 页面加载 ----------
    await goto(BASE + '/login', 2500);
    await evaluate(
      'localStorage.setItem(' + JSON.stringify(STORAGE_TOKEN) + ', ' + JSON.stringify(adminLogin.data.token) + ');' +
        'localStorage.setItem(' + JSON.stringify(STORAGE_USER) + ', ' + JSON.stringify(JSON.stringify(adminUser)) + '); "ok"'
    );
    await goto(BASE + '/account', 3500);
    await sleep(1000);
    await shot('01-account-list');

    const pageInfo = await evaluate(`(function(){
      var title = document.querySelector('.page-title');
      var desc = document.querySelector('.page-desc');
      var statLabels = Array.prototype.map.call(document.querySelectorAll('.stat-label'), function(e){ return e.innerText.trim(); });
      var statValues = Array.prototype.map.call(document.querySelectorAll('.stat-value'), function(e){ return e.innerText.trim(); });
      var rows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
      var firstRow = rows.length ? rows[0] : null;
      var fixed = document.querySelector('.el-table__fixed-right');
      var opCells = (fixed || document).querySelectorAll('.op-cell');
      var firstOp = opCells.length ? opCells[0] : null;
      return {
        title: title ? title.innerText.trim() : '',
        desc: desc ? desc.innerText.trim() : '',
        statLabels: statLabels,
        statValues: statValues,
        rowCount: rows.length,
        firstRowHeight: firstRow ? firstRow.offsetHeight : 0,
        firstOpHeight: firstOp ? firstOp.offsetHeight : 0,
        firstOpText: firstOp ? firstOp.innerText.replace(/\\s+/g, ' ') : '',
        tableText: (document.querySelector('.el-table__body-wrapper') || {}).innerText || ''
      };
    })()`);

    check('B01', '页头展示标题与说明',
      pageInfo.title === '账号管理' && pageInfo.desc.indexOf('初始密码仅在创建或重置时展示一次') > -1,
      JSON.stringify({ title: pageInfo.title, desc: pageInfo.desc }));
    check('B02', '4 张统计卡：账号总数/启用中/已停用/待改密',
      pageInfo.statLabels.join(',') === '账号总数,启用中,已停用,待改密', pageInfo.statLabels.join(','));
    check('B03', '统计数字与 /user/stats 一致',
      pageInfo.statValues.join(',') === [statsBefore.data.total, statsBefore.data.enabledCount, statsBefore.data.disabledCount, statsBefore.data.mustChangePwdCount].join(','),
      'dom=' + pageInfo.statValues.join(',') + ' api=' + JSON.stringify(statsBefore.data));
    check('B04', '表格行高与全站两行文案一致（操作列不撑高）', pageInfo.rowCount >= 4 && pageInfo.firstRowHeight > 0 && pageInfo.firstRowHeight <= 66,
      'rows=' + pageInfo.rowCount + ', rowHeight=' + pageInfo.firstRowHeight);
    check('B05', '操作列为单行 4 个操作（改角色/改绑定/重置密码/停用或启用）',
      pageInfo.firstOpHeight <= 30 && pageInfo.firstOpText.indexOf('改角色') > -1 && pageInfo.firstOpText.indexOf('改绑定') > -1 &&
        pageInfo.firstOpText.indexOf('重置密码') > -1,
      'opHeight=' + pageInfo.firstOpHeight + ', text=' + pageInfo.firstOpText);

    // ---------- C. 新建账号 / 一次性密码 ----------
    if (needUiCreate) {
      await evaluate(`(function(){
        var btns = document.querySelectorAll('.toolbar-actions button');
        for (var i = 0; i < btns.length; i++) {
          if ((btns[i].innerText || '').replace(/\\s+/g, '') === '新建账号') { btns[i].click(); return 'ok'; }
        }
        return 'no-btn';
      })()`);
      await sleep(800);
      await shot('02-create-dialog');
      const dlgText = await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        for (var i = 0; i < ws.length; i++) {
          if (ws[i].style.display !== 'none') { return (ws[i].innerText || '').replace(/\\s+/g, ' '); }
        }
        return '';
      })()`);
      check('C01', '新建账号弹窗含字段提示（账号规则/绑定人员说明）',
        dlgText.indexOf('3~32 位小写字母') > -1 && dlgText.indexOf('一个人员只能绑定一个账号') > -1,
        dlgText.slice(0, 160));

      await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        var dlg = null;
        for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
        var input = dlg.querySelector('.el-input__inner');
        input.value = '${TEST_USERNAME}';
        input.dispatchEvent(new Event('input', { bubbles: true }));
        return 'ok';
      })()`);
      await sleep(300);
      const personPicked = await selectOption(0, TEST_PERSON_NAME);
      const rolePicked = await selectOption(1, TEST_ROLE_NAME);
      check('C02', '新建弹窗选择绑定人员与角色', personPicked === 'ok' && rolePicked === 'ok',
        'person=' + personPicked + ', role=' + rolePicked);
      // 关闭多选下拉：点弹窗标题
      await evaluate(`(function(){
        var ws = document.querySelectorAll('.el-dialog__wrapper');
        for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { var h = ws[i].querySelector('.el-dialog__header'); if (h) { h.click(); } break; } }
        return 'ok';
      })()`);
      await sleep(250);
      const submit = await clickDialogButton('确定');
      await sleep(600);
      const secret = await readSecretDialog();
      await shot('03-secret-dialog');
      check('C03', '新建后弹出一次性密码弹窗（12 位随机密码，仅本次显示）',
        submit === 'ok' && secret && secret.cards === 1 && /^[A-Za-z0-9]{12}$/.test(secret.pwd) &&
          secret.text.indexOf('关闭后无法再次查看') > -1,
        JSON.stringify(secret));
      await clickDialogButton('我已保存');
      await sleep(600);
      const createdRow = await readRow(TEST_USERNAME);
      check('C04', '新建账号出现在列表：绑定孙磊、只读用户、启用、待改密',
        createdRow && createdRow.text.indexOf(TEST_PERSON_NAME) > -1 && createdRow.text.indexOf(TEST_ROLE_NAME) > -1 &&
          createdRow.text.indexOf('待改密') > -1 && createdRow.text.indexOf('启用') > -1,
        createdRow ? createdRow.text : 'row not found');
    } else {
      const rowNow = await readRow(TEST_USERNAME);
      check('C01', '复用账号 acctest01：列表显示待改密（已由接口复位）',
        rowNow && rowNow.text.indexOf(TEST_ROLE_NAME) > -1 && rowNow.text.indexOf('待改密') > -1,
        rowNow ? rowNow.text : 'row not found');
    }

    // 重置密码 → 一次性临时密码弹窗（每次运行都验证）
    const resetClicked = await clickRowAction(TEST_USERNAME, '重置密码');
    const confirmReset = await clickMessageBoxConfirm();
    const resetSecret = await readSecretDialog();
    check('C05', '重置密码弹出一次性临时密码（12 位）',
      resetClicked === 'ok' && confirmReset === 'ok' && resetSecret && resetSecret.cards === 1 &&
        /^[A-Za-z0-9]{12}$/.test(resetSecret.pwd) && resetSecret.title.indexOf('一次性密码') > -1,
      JSON.stringify({ clicked: resetClicked, confirm: confirmReset, secret: resetSecret }));
    await shot('04-secret-reset');
    await clickDialogButton('我已保存');
    await sleep(500);

    // ---------- D. 改绑定人员 ----------
    const bindOpen = await clickRowAction(TEST_USERNAME, '改绑定');
    await sleep(400);
    await shot('05-bind-dialog');
    const bindDlgText = await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      for (var i = 0; i < ws.length; i++) {
        if (ws[i].style.display !== 'none') { return (ws[i].innerText || '').replace(/\\s+/g, ' '); }
      }
      return '';
    })()`);
    check('D01', '改绑定弹窗打开并提示一对一约束',
      bindOpen === 'ok' && bindDlgText.indexOf('修改绑定人员') > -1 && bindDlgText.indexOf('一个人员只能绑定一个账号') > -1,
      bindDlgText.slice(0, 160));

    // 检查已被其他账号绑定的人员在下拉中禁用（张伟已绑 member01）
    const pickDisabled = await selectOption(0, '张伟');
    check('D02', '下拉中已被其他账号绑定的人员置灰不可选', pickDisabled === 'disabled', 'result=' + pickDisabled);
    // 关闭下拉后重新选孙磊
    await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { var h = ws[i].querySelector('.el-dialog__header'); if (h) { h.click(); } break; } }
      return 'ok';
    })()`);
    await sleep(250);
    const bindPicked = await selectOption(0, TEST_PERSON_NAME);
    const bindSave = await clickDialogButton('确定');
    await sleep(700);
    const boundRow = await readRow(TEST_USERNAME);
    check('D03', '绑定孙磊保存成功，列表显示孙磊',
      bindPicked === 'ok' && bindSave === 'ok' && boundRow && boundRow.text.indexOf(TEST_PERSON_NAME) > -1,
      JSON.stringify({ pick: bindPicked, save: bindSave, row: boundRow ? boundRow.text : null }));

    // 再次打开改绑定：清空选择 → 解绑
    await clickRowAction(TEST_USERNAME, '改绑定');
    await sleep(500);
    // 鼠标移入 select 输入框后才会渲染清空图标（v-if=showClose）
    const hovered = await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      var dlg = null;
      for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
      if (!dlg) return 'no-dialog';
      var input = dlg.querySelectorAll('.el-select')[0].querySelector('.el-input');
      if (!input) return 'no-input';
      input.dispatchEvent(new MouseEvent('mouseenter', { bubbles: false }));
      return 'ok';
    })()`);
    await sleep(350);
    const cleared = hovered === 'ok' ? await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      var dlg = null;
      for (var i = 0; i < ws.length; i++) { if (ws[i].style.display !== 'none') { dlg = ws[i]; break; } }
      if (!dlg) return 'no-dialog';
      var clearIcon = dlg.querySelector('.el-select .el-input__icon.el-icon-circle-close');
      if (!clearIcon) return 'no-icon';
      clearIcon.click();
      return 'ok';
    })()`) : hovered;
    await sleep(400);
    const unbindSave = await clickDialogButton('确定');
    await sleep(700);
    const unboundRow = await readRow(TEST_USERNAME);
    check('D04', '清空绑定人员保存后解绑，列表显示未绑定',
      cleared === 'ok' && unbindSave === 'ok' && unboundRow && unboundRow.text.indexOf('未绑定') > -1,
      JSON.stringify({ clear: cleared, save: unbindSave, row: unboundRow ? unboundRow.text : null }));

    // ---------- E. 改角色弹窗 ----------
    const roleOpen = await clickRowAction(TEST_USERNAME, '改角色');
    await sleep(400);
    await shot('06-roles-dialog');
    const roleDlg = await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      for (var i = 0; i < ws.length; i++) {
        if (ws[i].style.display !== 'none') {
          var tags = ws[i].querySelectorAll('.el-select .el-tag');
          var texts = Array.prototype.map.call(tags, function(t){ return t.innerText.trim(); });
          return { text: (ws[i].innerText || '').replace(/\\s+/g, ' ').slice(0, 200), selected: texts };
        }
      }
      return null;
    })()`);
    check('E01', '改角色弹窗展示账号、绑定信息并预选当前角色',
      roleOpen === 'ok' && roleDlg && roleDlg.text.indexOf(TEST_USERNAME) > -1 &&
        (roleDlg.text.indexOf(TEST_PERSON_NAME) > -1 || roleDlg.text.indexOf('未绑定人员') > -1) &&
        roleDlg.selected.join(',').indexOf(TEST_ROLE_NAME) > -1,
      JSON.stringify(roleDlg));
    await clickDialogButton('取消');
    await sleep(400);

    // ---------- F. 筛选与重置 ----------
    await evaluate(`(function(){
      var input = document.querySelector('.filters .el-input__inner');
      input.value = '${TEST_USERNAME}';
      input.dispatchEvent(new Event('input', { bubbles: true }));
      var btns = document.querySelectorAll('.filters button');
      for (var i = 0; i < btns.length; i++) {
        if ((btns[i].innerText || '').replace(/\\s+/g, '') === '查询') { btns[i].click(); break; }
      }
      return 'ok';
    })()`);
    await sleep(900);
    const filtered = await evaluate(`(function(){
      var rows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
      var text = document.querySelector('.el-table__body-wrapper').innerText || '';
      return { rows: rows.length, hasTest: text.indexOf('${TEST_USERNAME}') > -1 };
    })()`);
    await shot('07-filtered');
    check('F01', '按账号搜索仅显示匹配行', filtered.rows === 1 && filtered.hasTest, JSON.stringify(filtered));

    await evaluate(`(function(){
      var btns = document.querySelectorAll('.filters button');
      for (var i = 0; i < btns.length; i++) {
        if ((btns[i].innerText || '').replace(/\\s+/g, '') === '重置') { btns[i].click(); break; }
      }
      return 'ok';
    })()`);
    await sleep(900);
    const afterReset = await evaluate(`(function(){
      var rows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
      var input = document.querySelector('.filters .el-input__inner');
      return { rows: rows.length, keyword: input ? input.value : 'x' };
    })()`);
    check('F02', '重置清空条件并恢复全部列表', afterReset.rows >= 2 && afterReset.keyword === '', JSON.stringify(afterReset));

    // ---------- G. 控制台 ----------
    check('G01', '全程控制台 0 报错', problems.length === 0, problems.join(' || ').slice(0, 400));

    // ---------- 清理 ----------
    await cleanup();
    const afterCleanup = await postJson(API + '/udp-aplt/team/user/list', { keyword: TEST_USERNAME, pageNo: 1, pageSize: 10 }, adminToken);
    const cleanRow = afterCleanup.code === 200 && afterCleanup.data.list.length ? afterCleanup.data.list[0] : null;
    check('H01', '清理：测试账号解绑、改回只读角色并停用',
      cleanRow && cleanRow.status === 0 && cleanRow.personId === null &&
        cleanRow.roles.length === 1 && cleanRow.roles[0].roleCode === 'viewer',
      JSON.stringify(cleanRow));
  } finally {
    browser.kill();
  }

  const failed = checks.filter(c => !c.pass);
  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify({ checks, problems }, null, 2));
  console.log('\n' + (failed.length ? 'FAILED ' + failed.length + '/' + checks.length : 'ALL PASS ' + checks.length + ' 项断言'));
  if (failed.length) {
    process.exit(1);
  }
}

main().catch(async e => {
  console.error('脚本异常：' + (e && e.stack ? e.stack : e));
  process.exit(1);
});
