/**
 * 前端页面冒烟：用 Edge/Chrome 无头模式真实渲染，抓运行时报错 + 截图。
 *
 * 为什么不用单元测试：本次要验证的是「页面能打开、表格有数据、弹窗能弹出、按钮按角色显示」，
 * 这些只有真渲染才知道。jsdom 跑不了 element-ui 的完整布局，也抓不到懒加载 chunk 的加载失败。
 *
 * 用法（前后端都在运行时）：
 *   node tests/ui-smoke.js
 *
 * 前置：dev server 在 8080、后端在 8081、Edge 装在默认路径。
 * 只读取数据，不改任何业务数据；唯一副作用是本地拉起一个无头浏览器。
 */

const { spawn } = require('child_process');
const { loginPayload, toUserInfo } = require('./auth-helper');
const fs = require('fs');
const path = require('path');
const os = require('os');

// dev server 只监听 ::1（webpack-dev-server 2 的默认行为），写 localhost 在部分环境会解析到
// IPv4 而连不上，所以这里显式用 IPv6 字面量
const BASE = 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const OUT_DIR = path.join(__dirname, 'ui-report');
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const DEBUG_PORT = 9222;
const STORAGE_TOKEN = 'team_token';
const STORAGE_USER = 'team_user';

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

function httpJson(url, method) {
  return new Promise((resolve, reject) => {
    const mod = url.startsWith('https') ? require('https') : require('http');
    const req = mod.request(url, { method: method || 'GET' }, res => {
      let body = '';
      res.on('data', chunk => (body += chunk));
      res.on('end', () => {
        try {
          resolve(JSON.parse(body));
        } catch (e) {
          reject(new Error('非 JSON 响应：' + body.slice(0, 200)));
        }
      });
    });
    req.on('error', reject);
    req.end();
  });
}

function postJson(url, payload, headers) {
  return new Promise((resolve, reject) => {
    const mod = url.startsWith('https') ? require('https') : require('http');
    const data = JSON.stringify(payload);
    const req = mod.request(
      url,
      {
        method: 'POST',
        headers: Object.assign(
          { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) },
          headers || {}
        )
      },
      res => {
        let body = '';
        res.on('data', chunk => (body += chunk));
        res.on('end', () => {
          try {
            resolve(JSON.parse(body));
          } catch (e) {
            reject(new Error('非 JSON 响应：' + body.slice(0, 200)));
          }
        });
      }
    );
    req.on('error', reject);
    req.write(data);
    req.end();
  });
}

/** 极简 CDP 客户端：只实现本脚本要用的命令，避免引第三方依赖 */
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

async function connect(url) {
  const ws = new WebSocket(url);
  await new Promise((resolve, reject) => {
    ws.addEventListener('open', resolve);
    ws.addEventListener('error', reject);
  });
  return new Cdp(ws);
}

async function waitDevServer() {
  for (let i = 0; i < 60; i++) {
    const ok = await new Promise(resolve => {
      const mod = BASE.startsWith('https') ? require('https') : require('http');
      const req = mod.get(BASE + '/', res => {
        res.resume();
        // 首页是 HTML，不能按 JSON 解析，只看状态码
        resolve(res.statusCode === 200);
      });
      req.on('error', () => resolve(false));
      req.setTimeout(3000, () => {
        req.destroy();
        resolve(false);
      });
    });
    if (ok) {
      return;
    }
    await sleep(1000);
  }
  throw new Error('8080 未就绪，请先 npm run dev:api:modern');
}

async function main() {
  fs.mkdirSync(OUT_DIR, { recursive: true });

  // 1. 拿一个真令牌，直接用后端登录接口，不硬编码
  const login = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  if (login.code !== 200) {
    throw new Error('登录失败：' + JSON.stringify(login));
  }
  const userInfo = toUserInfo(login.data);

  await waitDevServer();

  // 2. 拉无头浏览器
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-smoke-'));
  const browser = spawn(
    EDGE,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--no-default-browser-check',
      '--remote-debugging-port=' + DEBUG_PORT,
      '--user-data-dir=' + profile,
      '--window-size=1440,900',
      'about:blank'
    ],
    { stdio: 'ignore' }
  );

  let version = null;
  for (let i = 0; i < 40; i++) {
    try {
      version = await httpJson('http://127.0.0.1:' + DEBUG_PORT + '/json/version');
      break;
    } catch (e) {
      await sleep(500);
    }
  }
  if (!version) {
    browser.kill();
    throw new Error('浏览器调试端口未就绪');
  }

  const cdp = await connect(version.webSocketDebuggerUrl);
  const target = await cdp.send('Target.createTarget', { url: 'about:blank' });
  const attached = await cdp.send('Target.attachToTarget', { targetId: target.targetId, flatten: true });
  const sid = attached.sessionId;

  const problems = [];
  cdp.listeners.push(msg => {
    if (msg.sessionId !== sid) {
      return;
    }
    if (msg.method === 'Runtime.exceptionThrown') {
      const d = msg.params.exceptionDetails;
      problems.push('未捕获异常：' + (d.exception && d.exception.description ? d.exception.description : d.text));
    }
    if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
      problems.push('console.error：' + msg.params.args.map(a => a.value || a.description || '').join(' '));
    }
    if (msg.method === 'Log.entryAdded' && msg.params.entry.level === 'error') {
      problems.push('日志错误：' + msg.params.entry.text + ' ' + (msg.params.entry.url || ''));
    }
  });

  await cdp.send('Page.enable', {}, sid);
  await cdp.send('Runtime.enable', {}, sid);
  await cdp.send('Log.enable', {}, sid);

  async function evaluate(expression) {
    const result = await cdp.send(
      'Runtime.evaluate',
      { expression, returnByValue: true, awaitPromise: true },
      sid
    );
    if (result.exceptionDetails) {
      throw new Error('页面脚本报错：' + JSON.stringify(result.exceptionDetails));
    }
    return result.result.value;
  }

  async function goto(url, waitMs) {
    await cdp.send('Page.navigate', { url }, sid);
    await sleep(waitMs || 2500);
  }

  async function shot(name) {
    const res = await cdp.send('Page.captureScreenshot', { format: 'png' }, sid);
    const file = path.join(OUT_DIR, name + '.png');
    fs.writeFileSync(file, Buffer.from(res.data, 'base64'));
    return file;
  }

  const report = {};

  // 3. 先开一次首页，注入登录态；再按正式入口重新进，模拟真实流程
  await goto(BASE + '/login', 3000);
  report.loginText = await evaluate('document.body.innerText.replace(/\\n{2,}/g, "\\n").slice(0, 400)');
  report.loginShot = await shot('01-login');

  await evaluate(
    'localStorage.setItem(' +
      JSON.stringify(STORAGE_TOKEN) +
      ', ' +
      JSON.stringify(login.data.token) +
      '); localStorage.setItem(' +
      JSON.stringify(STORAGE_USER) +
      ', ' +
      JSON.stringify(JSON.stringify(userInfo)) +
      '); "ok"'
  );

  // 4. 任务列表
  await goto(BASE + '/task', 3500);
  report.taskUrl = await evaluate('location.hash || location.pathname');
  report.taskMenu = await evaluate(
    '(function(){var m=document.querySelectorAll(".el-menu-item, .el-submenu__title");return Array.prototype.map.call(m,function(n){return n.innerText.trim()}).join(" | ")})()'
  );
  report.taskRowCount = await evaluate('document.querySelectorAll(".el-table__body-wrapper tbody tr").length');
  report.taskFirstRow = await evaluate(
    '(function(){var r=document.querySelector(".el-table__body-wrapper tbody tr");return r?r.innerText.replace(/\\s+/g," ").trim():"<无数据行>"})()'
  );
  report.taskListShot = await shot('02-task-list');

  // 5. 点新建，看弹窗与人员下拉是否正常
  await evaluate(
    '(function(){var bs=document.querySelectorAll(".toolbar button, .panel button");for(var i=0;i<bs.length;i++){if(bs[i].innerText.trim()==="新建任务"){bs[i].click();return "clicked"}}return "按钮未找到"})()'
  );
  await sleep(1200);
  report.dialogVisible = await evaluate('!!document.querySelector(".el-dialog__wrapper:not([style*=\\"display: none\\"]) .el-form")');
  report.dialogTitle = await evaluate(
    '(function(){var t=document.querySelector(".el-dialog__title");return t?t.innerText:""})()'
  );
  report.dialogShot = await shot('03-task-dialog');

  // 里程碑一行三列是易碎布局：flex 一旦换行或收缩，「投产」会掉到第二行或日期框被压成方块。
  // 这里直接量几何尺寸，比肉眼看截图可靠，也能当回归断言。
  report.milestoneLayout = await evaluate(`(function(){
    var row = document.querySelector('.milestone-row');
    if (!row) { return null; }
    var picks = row.querySelectorAll('.el-date-editor');
    var rects = Array.prototype.map.call(picks, function (p) { return p.getBoundingClientRect(); });
    return {
      rowWidth: Math.round(row.getBoundingClientRect().width),
      rowHeight: Math.round(row.getBoundingClientRect().height),
      pickerCount: rects.length,
      pickerWidths: rects.map(function (r) { return Math.round(r.width); }),
      distinctTops: rects.map(function (r) { return Math.round(r.top); })
        .filter(function (v, i, a) { return a.indexOf(v) === i; }).length
    };
  })()`);

  // 关掉弹窗，避免影响后续
  await evaluate(
    '(function(){var bs=document.querySelectorAll(".el-dialog__footer button");for(var i=0;i<bs.length;i++){if(bs[i].innerText.trim()==="取消"){bs[i].click();return "cancel"}}return "无取消按钮"})()'
  );
  await sleep(600);

  // 6. 点第一行任务名进详情
  await evaluate(
    // 任务名已由 el-button--text 换成原生 .task-link（hover 放大变色），
    // 这里保留两种选择器兜底：元素换了但「点名称进详情」这条路径不能丢
    '(function(){var b=document.querySelector(".el-table__body-wrapper tbody tr .task-link")||document.querySelector(".el-table__body-wrapper tbody tr .el-button--text");if(b){b.click();return "clicked"}return "无任务名按钮"})()'
  );
  await sleep(2500);
  report.detailUrl = await evaluate('location.hash || location.pathname');
  report.detailText = await evaluate('document.body.innerText.replace(/\\n{2,}/g, "\\n").slice(0, 600)');
  report.detailMemberRows = await evaluate('document.querySelectorAll(".panel .el-table__body-wrapper tbody tr").length');
  report.detailShot = await shot('04-task-detail');

  // 7. 人员管理页回归，确认旧功能没被导航改造带坏
  await goto(BASE + '/person', 3000);
  report.personRowCount = await evaluate('document.querySelectorAll(".el-table__body-wrapper tbody tr").length');
  report.personShot = await shot('05-person');

  // 8. 成员视角：验证「改工作量」入口只出现在本人参与的任务上（Q-M02-04）
  //    换成吴强的身份重新进列表，他是「埋点改造」的负责人，不是「权限中心」的参与人
  const memberLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('member', '1900000000000000007'));
  await evaluate(
    'localStorage.setItem(' +
      JSON.stringify(STORAGE_TOKEN) +
      ', ' +
      JSON.stringify(memberLogin.data.token) +
      '); localStorage.setItem(' +
      JSON.stringify(STORAGE_USER) +
      ', ' +
      JSON.stringify(JSON.stringify(toUserInfo(memberLogin.data))) +
      '); "ok"'
  );
  await goto(BASE + '/task', 3500);
  report.memberView = await evaluate(`(function(){
    // fixed="right" 的列在 element-ui 里渲染到独立的 .el-table__fixed-right 容器，
    // 主表体那几行里操作列是隐藏的，只查 .el-table__body-wrapper 会永远数到 0
    var bodyRows = document.querySelectorAll('.el-table__body-wrapper tbody tr');
    var fixed = document.querySelector('.el-table__fixed-right');
    var fixedRows = fixed ? fixed.querySelectorAll('tbody tr') : [];
    var withWorkloadBtn = 0;
    Array.prototype.forEach.call(fixedRows, function (tr) {
      if (tr.innerText.indexOf('改工作量') > -1) { withWorkloadBtn++; }
    });
    return {
      totalRows: bodyRows.length,
      fixedRows: fixedRows.length,
      rowsWithWorkloadBtn: withWorkloadBtn,
      hasCreateBtn: document.body.innerText.indexOf('新建任务') > -1,
      roleLabel: (document.querySelector('.layout-header, header') || document.body).innerText.indexOf('团队成员') > -1
    };
  })()`);
  report.memberShot = await shot('06-task-list-member');

  report.problems = problems;

  // 业务级错误必须为 0 才能算通过。
  // 这条是补的：之前只看自己关心的字段，problems 里的渲染异常被漏掉了，
  // 结果「每次刷新弹页面出现异常」这种明显缺陷一路带到了用户手上。
  // 2026-12-18 起不再忽略 favicon 404：index.html 已内置内联 SVG favicon，
  // 再出现 favicon 报错说明站点图标被改坏，应与业务错误一样拦截。
  const IGNORED = ['sockjs'];
  const fatal = problems.filter(p => !IGNORED.some(k => p.indexOf(k) > -1));
  report.fatalProblems = fatal;
  report.verdict = fatal.length === 0 ? 'PASS' : 'FAIL';

  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify(report, null, 2));
  console.log(JSON.stringify(report, null, 2));

  await cdp.send('Target.closeTarget', { targetId: target.targetId }).catch(() => {});
  browser.kill();
  try {
    fs.rmSync(profile, { recursive: true, force: true });
  } catch (e) {
    // 浏览器可能还握着文件，忽略
  }

  if (fatal.length > 0) {
    throw new Error('存在 ' + fatal.length + ' 条业务级前端错误，见 report.json 的 fatalProblems');
  }
}

main().then(
  () => process.exit(0),
  err => {
    console.error('冒烟失败：' + err.message);
    process.exit(1);
  }
);
