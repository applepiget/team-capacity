/**
 * 账号密码登录 + 多角色 + 角色权限配置 UI 冒烟（M-05）。
 *
 * 用法（前后端都在运行时）：node tests/ui-auth-role.js
 * 前置：测试库已按 auth-helper.js 约定预置 admin（系统管理员）账号。
 *
 * 验证内容：
 *  1) 未登录访问受保护页面跳登录页；错误密码提示「账号或密码错误」；
 *  2) 管理员访问 /role、/account 页面正常渲染，manager 角色权限区置灰并提示锁定；
 *  3) 自定义角色（uitester：3 个权限点）+ 新账号 uitest01：首次登录强制改密；改密后菜单只显示
 *     对应模块、无「新建任务」按钮；直接访问无权路由被重定向回首页；
 *  4) 角色权限页配置生效：管理员给 uitester 增加 person:view 后，uitest01 同一令牌下一次请求即生效；
 *  5) 全程控制台 0 报错；
 *  6) 结束清理：uitest01 改绑 viewer 并停用，删除 uitester 角色（无绑定后允许删除）。
 *
 * 副作用：创建 uitester 角色与 uitest01 账号并在结束时清理（账号停用保留，不物理删除）。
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
const DEBUG_PORT = 9232;
const STORAGE_TOKEN = 'team_token';
const STORAGE_USER = 'team_user';
const OUT_DIR = path.join(__dirname, 'ui-report', 'auth-role');
const IGNORED = ['sockjs', 'webpack-hot-middleware'];

const UITEST_USERNAME = 'uitest01';
const UITEST_INIT_PWD = 'Init@12345';
const UITEST_PWD = 'UiTest@1234';
const TEST_ROLE_CODE = 'uitester';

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

  // ---------- 1. API 准备：管理员登录、清理遗留、建角色与账号 ----------
  const adminLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  if (adminLogin.code !== 200) {
    throw new Error('管理员登录失败：' + JSON.stringify(adminLogin));
  }
  const adminToken = adminLogin.data.token;

  // 清理上次遗留：先解绑测试账号（账号不可删除，停用保留），再删遗留角色
  const oldUsers = await postJson(API + '/udp-aplt/team/user/list', { keyword: UITEST_USERNAME, pageNo: 1, pageSize: 10 }, adminToken);
  const oldUserRow = oldUsers.code === 200 && oldUsers.data.list.length ? oldUsers.data.list[0] : null;
  if (oldUserRow) {
    await postJson(API + '/udp-aplt/team/user/updateRoles', { userId: oldUserRow.userId, roleIds: ['role_viewer'] }, adminToken);
    await postJson(API + '/udp-aplt/team/user/setStatus', { userId: oldUserRow.userId, status: 0 }, adminToken);
  }
  const oldRoles = await postJson(API + '/udp-aplt/team/role/list', {}, adminToken);
  const oldRole = oldRoles.code === 200 ? oldRoles.data.filter(r => r.roleCode === TEST_ROLE_CODE)[0] : null;
  if (oldRole) {
    await postJson(API + '/udp-aplt/team/role/delete', { roleId: oldRole.roleId }, adminToken);
  }

  const roleRes = await postJson(API + '/udp-aplt/team/role/create', {
    roleCode: TEST_ROLE_CODE,
    roleName: '测试角色',
    description: 'UI 冒烟临时角色',
    dataScope: 'OWN',
    permissionCodes: ['task:view', 'milestone:view', 'delivery:view']
  }, adminToken);
  if (roleRes.code !== 200) {
    throw new Error('创建测试角色失败：' + JSON.stringify(roleRes));
  }
  const roleId = roleRes.data.roleId;

  // 账号：首次运行新建；重复运行复用已停用的同名账号（重置密码 → 首次登录强制改密）
  let firstLogin;
  let firstPassword;
  if (oldUserRow) {
    await postJson(API + '/udp-aplt/team/user/updateRoles', { userId: oldUserRow.userId, roleIds: [roleId] }, adminToken);
    await postJson(API + '/udp-aplt/team/user/setStatus', { userId: oldUserRow.userId, status: 1 }, adminToken);
    const reset = await postJson(API + '/udp-aplt/team/user/resetPassword', { userId: oldUserRow.userId }, adminToken);
    if (reset.code !== 200) {
      throw new Error('重置测试账号密码失败：' + JSON.stringify(reset));
    }
    firstPassword = reset.data.tempPassword;
    firstLogin = await postJson(API + '/udp-aplt/team/auth/login', { username: UITEST_USERNAME, password: firstPassword });
  } else {
    const userRes = await postJson(API + '/udp-aplt/team/user/create', {
      username: UITEST_USERNAME,
      password: UITEST_INIT_PWD,
      personId: null,
      roleIds: [roleId],
      remark: 'UI 冒烟临时账号'
    }, adminToken);
    if (userRes.code !== 200) {
      throw new Error('创建测试账号失败：' + JSON.stringify(userRes));
    }
    firstPassword = UITEST_INIT_PWD;
    firstLogin = await postJson(API + '/udp-aplt/team/auth/login', { username: UITEST_USERNAME, password: firstPassword });
  }

  // 首次登录强制改密
  check('A01', '新账号首次登录 mustChangePwd=true', firstLogin.code === 200 && firstLogin.data.mustChangePwd === true,
    JSON.stringify({ code: firstLogin.code, mustChangePwd: firstLogin.data && firstLogin.data.mustChangePwd }));
  const chg = await postJson(API + '/udp-aplt/team/auth/changePassword', {
    oldPassword: firstPassword,
    newPassword: UITEST_PWD
  }, firstLogin.data.token);
  check('A02', '首次改密成功', chg.code === 200, chg.msg);

  const uiLogin = await postJson(API + '/udp-aplt/team/auth/login', { username: UITEST_USERNAME, password: UITEST_PWD });
  if (uiLogin.code !== 200) {
    throw new Error('测试账号改密后登录失败：' + JSON.stringify(uiLogin));
  }
  const uiToken = uiLogin.data.token;
  const uiUser = uiLogin.data;
  check('A03', '自定义角色权限生效：仅 3 个权限点、无 task:create / person:view',
    uiUser.permissions.length === 3 && uiUser.permissions.indexOf('task:create') < 0 && uiUser.permissions.indexOf('person:view') < 0,
    JSON.stringify(uiUser.permissions));
  const noPerson = await postJson(API + '/udp-aplt/team/person/list', { pageNo: 1, pageSize: 5 }, uiToken);
  check('A04', '自定义角色调用无权接口返回 1003', noPerson.code === 1003, JSON.stringify(noPerson.code));
  const taskList = await postJson(API + '/udp-aplt/team/task/list', { pageNo: 1, pageSize: 5 }, uiToken);
  check('A05', '自定义角色调用有权接口返回 200', taskList.code === 200, JSON.stringify(taskList.code));

  // ---------- 2. 浏览器验证 ----------
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-auth-role-'));
  const browser = spawn(EDGE, [
    '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--remote-debugging-port=' + DEBUG_PORT, '--user-data-dir=' + profile,
    '--window-size=1440,900', 'about:blank'
  ], { stdio: 'ignore' });

  let problems = [];
  try {
    let version = null;
    for (let i = 0; i < 40; i++) {
      try {
        version = await new Promise((resolve, reject) => {
          http.get('http://127.0.0.1:' + DEBUG_PORT + '/json/version', res => {
            let body = '';
            res.on('data', c => (body += c));
            res.on('end', () => {
              try { resolve(JSON.parse(body)); } catch (e) { reject(e); }
            });
          }).on('error', reject);
        });
        break;
      } catch (e) { await sleep(500); }
    }
    if (!version) { throw new Error('浏览器调试端口未就绪'); }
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
      if (msg.sessionId !== sid) { return; }
      if (msg.method === 'Runtime.exceptionThrown') {
        const d = msg.params.exceptionDetails;
        problems.push('异常:' + ((d.exception && d.exception.description) || d.text || ''));
      }
      if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
        problems.push('console.error:' + msg.params.args.map(a => a.value || a.description || '').join(' '));
      }
    });
    await cdp.send('Page.enable', {}, sid);
    await cdp.send('Runtime.enable', {}, sid);
    await cdp.send('Log.enable', {}, sid);
    await cdp.send('Network.enable', {}, sid);
    cdp.listeners.push(msg => {
      if (msg.sessionId !== sid) { return; }
      if (msg.method === 'Log.entryAdded' && msg.params.entry.level === 'error') {
        problems.push('log.error:' + msg.params.entry.text + ' ' + (msg.params.entry.url || ''));
      }
    });

    async function evaluate(expression) {
      const result = await cdp.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true }, sid);
      if (result.exceptionDetails) {
        throw new Error('页面脚本报错：' + JSON.stringify(result.exceptionDetails));
      }
      return result.result.value;
    }
    async function shot(name) {
      await sleep(300);
      const s = await cdp.send('Page.captureScreenshot', { format: 'png' }, sid);
      fs.writeFileSync(path.join(OUT_DIR, name + '.png'), Buffer.from(s.data, 'base64'));
    }
    async function goto(url, waitMs) {
      await cdp.send('Page.navigate', { url }, sid);
      await sleep(waitMs || 3000);
    }
    async function injectLogin(token, userInfo) {
      await evaluate('localStorage.setItem(' + JSON.stringify(STORAGE_TOKEN) + ', ' + JSON.stringify(token) + ');' +
        'localStorage.setItem(' + JSON.stringify(STORAGE_USER) + ', ' + JSON.stringify(JSON.stringify(userInfo)) + '); "ok"');
    }

    // B01 未登录访问受保护页面 → 跳登录页
    await goto(BASE + '/login', 2200);
    await evaluate('localStorage.clear(); "ok"');
    await goto(BASE + '/task', 3000);
    const anonPath = await evaluate('location.pathname + location.search');
    check('B01', '未登录访问 /task 跳转登录页', anonPath.indexOf('/login') === 0, anonPath);
    await shot('01-login-redirect');

    // B02 错误密码登录提示
    await evaluate(`(function(){
      var inputs = document.querySelectorAll('.login-card input');
      function setVal(el, v) { el.value = v; el.dispatchEvent(new Event('input', { bubbles: true })); }
      setVal(inputs[0], 'admin');
      setVal(inputs[1], 'Wrong@9999');
      var btn = document.querySelector('.login-submit-btn');
      if (btn) { btn.click(); }
      return 'clicked';
    })()`);
    await sleep(1500);
    const errMsg = await evaluate(`(function(){ var el = document.querySelector('.el-message'); return el ? el.innerText.trim() : ''; })()`);
    check('B02', '错误密码提示账号或密码错误', errMsg.indexOf('账号或密码错误') > -1, errMsg);
    await shot('02-login-error');

    // B03 管理员访问 /role：渲染角色权限页，manager 权限锁定置灰
    await evaluate('localStorage.clear(); "ok"');
    await injectLogin(adminLogin.data.token, toUserInfo(adminLogin.data));
    await goto(BASE + '/role', 3200);
    const rolePage = await evaluate(`(function(){
      var text = document.body.innerText;
      var disabled = document.querySelectorAll('.perm-tree .el-checkbox.is-disabled').length;
      var total = document.querySelectorAll('.perm-tree .el-checkbox').length;
      var items = document.querySelectorAll('.role-item').length;
      return { text: text.slice(0, 1200), disabled: disabled, total: total, items: items };
    })()`);
    check('B03', '角色权限页正常渲染（角色列表 + 权限树）', rolePage.items >= 4 && rolePage.total >= 20, 'items=' + rolePage.items + ', total=' + rolePage.total);
    check('B04', 'manager 角色权限区置灰并提示锁定', rolePage.disabled > 0 && rolePage.text.indexOf('系统管理员为内置全权角色') > -1,
      'disabled=' + rolePage.disabled + ', hasTip=' + (rolePage.text.indexOf('系统管理员为内置全权角色') > -1));
    await shot('03-role-page');

    // B05 账号管理页渲染
    await goto(BASE + '/account', 3200);
    const accountPage = await evaluate(`(function(){
      var text = document.body.innerText;
      var rows = document.querySelectorAll('.el-table__body-wrapper tbody tr').length;
      return { text: text.slice(0, 900), rows: rows };
    })()`);
    check('B05', '账号管理页渲染且列出账号', accountPage.text.indexOf('账号管理') > -1 && accountPage.text.indexOf(UITEST_USERNAME) > -1 && accountPage.rows >= 4,
      'rows=' + accountPage.rows + ' hasUser=' + (accountPage.text.indexOf(UITEST_USERNAME) > -1));
    await shot('04-account-page');

    // B06 自定义角色账号登录：菜单仅显示授权模块，无新建任务按钮
    await evaluate('localStorage.clear(); "ok"');
    await injectLogin(uiToken, toUserInfo(uiUser));
    await goto(BASE + '/task', 3200);
    const uiPage = await evaluate(`(function(){
      var nav = document.querySelector('.app-nav');
      var navText = nav ? nav.innerText : '';
      var toolbar = document.querySelector('.toolbar');
      var buttons = toolbar ? Array.prototype.map.call(toolbar.querySelectorAll('button'), function(b){ return b.innerText.trim(); }).filter(Boolean) : [];
      return { navText: navText, buttons: buttons, path: location.pathname };
    })()`);
    check('B06', '自定义角色账号仅见产能管理下的任务/版本/里程碑相关菜单',
      uiPage.navText.indexOf('产能管理') > -1 && uiPage.navText.indexOf('任务列表') > -1
        && uiPage.navText.indexOf('人员管理') < 0 && uiPage.navText.indexOf('人员负载') < 0
        && uiPage.navText.indexOf('系统配置') < 0,
      uiPage.navText.replace(/\s+/g, ' '));
    check('B07', '无 task:create 权限时不显示「新建任务」', uiPage.buttons.indexOf('新建任务') < 0, uiPage.buttons.join(' | '));
    await shot('05-uitest-task');

    // B08 直接访问无权路由被守卫重定向回首页
    await goto(BASE + '/account', 3000);
    const redirected = await evaluate('location.pathname');
    check('B08', '直接访问无权路由 /account 被重定向回首页', redirected !== '/account', redirected);

    // ---------- 3. 权限配置即时生效 ----------
    const updRole = await postJson(API + '/udp-aplt/team/role/update', {
      roleId: roleId,
      roleName: '测试角色',
      description: 'UI 冒烟临时角色',
      dataScope: 'OWN',
      permissionCodes: ['task:view', 'milestone:view', 'delivery:view', 'person:view']
    }, adminToken);
    check('C01', '管理员在角色权限保存（新增 person:view）', updRole.code === 200, updRole.msg);
    const afterAdd = await postJson(API + '/udp-aplt/team/person/list', { pageNo: 1, pageSize: 5 }, uiToken);
    check('C02', '同一令牌下一次请求即获得新权限（person/list 200）', afterAdd.code === 200, JSON.stringify(afterAdd.code));

    // 刷新页面：Layout 的 fetchMe 会同步最新权限，人员管理菜单出现且可访问
    await goto(BASE + '/task', 3200);
    const navAfter = await evaluate(`(function(){ var nav = document.querySelector('.app-nav'); return nav ? nav.innerText : ''; })()`);
    check('C03', '刷新后菜单出现人员管理', navAfter.indexOf('人员管理') > -1, navAfter.replace(/\s+/g, ' '));
    await goto(BASE + '/person', 3000);
    const personPath = await evaluate('location.pathname');
    check('C04', '新增权限后可直接访问 /person', personPath === '/person', personPath);
    await shot('06-uitest-person');

    // B09 全程控制台无报错
    const fatal = problems.filter(p => !IGNORED.some(k => p.indexOf(k) > -1));
    check('D01', '页面控制台无报错', fatal.length === 0, fatal.join(' | '));
  } finally {
    try { browser.kill(); } catch (e) { /* ignore */ }
  }

  // ---------- 4. 清理 ----------
  const users = await postJson(API + '/udp-aplt/team/user/list', { keyword: UITEST_USERNAME, pageNo: 1, pageSize: 10 }, adminToken);
  const testUser = users.code === 200 && users.data.list.length ? users.data.list[0] : null;
  if (testUser) {
    await postJson(API + '/udp-aplt/team/user/updateRoles', { userId: testUser.userId, roleIds: ['role_viewer'] }, adminToken);
    await postJson(API + '/udp-aplt/team/user/setStatus', { userId: testUser.userId, status: 0 }, adminToken);
  }
  const delRole = await postJson(API + '/udp-aplt/team/role/delete', { roleId: roleId }, adminToken);
  check('E01', '清理：测试账号改绑 viewer 并停用，自定义角色删除成功', delRole.code === 200, delRole.msg);

  const failed = checks.filter(c => !c.pass);
  console.log('\n=== verdict: ' + (failed.length ? 'FAIL' : 'PASS') + ' (' + checks.length + ' checks, ' + failed.length + ' failed)');
  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify({ checks: checks, verdict: failed.length ? 'FAIL' : 'PASS' }, null, 2));
  if (failed.length) {
    process.exitCode = 1;
  }
}

main().catch(err => {
  console.error('冒烟失败：' + (err && err.message));
  process.exit(1);
});
