/**
 * 全站控制台巡检：用 Edge 无头模式逐个打开业务页面，抓控制台报错、未捕获异常、失败请求。
 *
 * 和 ui-smoke.js 的区别：那份偏「业务断言 + 截图」，这份只看**控制台干不干净**，
 * 覆盖所有路由（含产能管理、月度趋势、版本交付、系统配置、任务详情），
 * 便于快速确认有没有新增的 console.error / 404 / 500。
 *
 * 用法（前后端都在运行时）：
 *   node tests/console-check.js
 *
 * 只读：只打开页面，不点提交类按钮，不改任何业务数据。
 */

const { spawn } = require('child_process');
const { loginPayload, toUserInfo } = require('./auth-helper');
const fs = require('fs');
const path = require('path');
const os = require('os');

const BASE = process.env.BASE_URL || 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const DEBUG_PORT = 9224;
const STORAGE_TOKEN = 'team_token';
const STORAGE_USER = 'team_user';
const OUT_DIR = path.join(__dirname, 'ui-report', 'console');

// dev-server 的心跳 / HMR 连接报错不算业务错误
const IGNORED = ['sockjs', 'webpack-hot-middleware', 'favicon.ico'];

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

function postJson(url, payload) {
  return new Promise((resolve, reject) => {
    const data = JSON.stringify(payload);
    const req = require('http').request(
      url,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) }
      },
      res => {
        let body = '';
        res.on('data', c => (body += c));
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

  const login = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  if (login.code !== 200) {
    throw new Error('登录失败：' + JSON.stringify(login));
  }
  const userInfo = toUserInfo(login.data);

  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'console-check-'));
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
      const mod = require('http');
      version = await new Promise((resolve, reject) => {
        const req = mod.get('http://127.0.0.1:' + DEBUG_PORT + '/json/version', res => {
          let body = '';
          res.on('data', c => (body += c));
          res.on('end', () => {
            try {
              resolve(JSON.parse(body));
            } catch (e) {
              reject(e);
            }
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
    browser.kill();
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

  let currentPage = 'init';
  let pageProblems = [];
  const report = { pages: {}, allProblems: [] };

  function push(kind, text) {
    const item = { page: currentPage, kind, text };
    pageProblems.push(item);
    report.allProblems.push(item);
  }

  const requestInfo = new Map();

  cdp.listeners.push(msg => {
    if (msg.sessionId !== sid) {
      return;
    }
    if (msg.method === 'Runtime.exceptionThrown') {
      const d = msg.params.exceptionDetails;
      const desc =
        (d.exception && d.exception.description) || d.text || '未知异常';
      push('exception', desc.split('\n').slice(0, 4).join(' | '));
    }
    if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
      const text = msg.params.args
        .map(a => a.value || a.description || (a.preview && a.preview.properties ? JSON.stringify(a.preview.properties) : ''))
        .join(' ');
      push('console.error', text.slice(0, 800));
    }
    if (msg.method === 'Log.entryAdded' && msg.params.entry.level === 'error') {
      const e = msg.params.entry;
      push('log.error', (e.text + ' ' + (e.url || '')).trim().slice(0, 500));
    }
    if (msg.method === 'Network.responseReceived') {
      const r = msg.params.response;
      const info = requestInfo.get(msg.params.requestId);
      if (r.status >= 400) {
        push('http', r.status + ' ' + requestInfo.get(msg.params.requestId) + ' → ' + r.url);
      }
      // 记录以便 loadingFailed 使用
      requestInfo.set(msg.params.requestId, r.url);
    }
    if (msg.method === 'Network.loadingFailed') {
      const url = requestInfo.get(msg.params.requestId) || '(未知请求)';
      if (!msg.params.canceled && msg.params.errorText !== 'net::ERR_ABORTED') {
        push('network', msg.params.errorText + ' ' + url);
      }
    }
  });

  await cdp.send('Page.enable', {}, sid);
  await cdp.send('Runtime.enable', {}, sid);
  await cdp.send('Log.enable', {}, sid);
  await cdp.send('Network.enable', {}, sid);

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

  async function visit(pageKey, url, waitMs) {
    currentPage = pageKey;
    pageProblems = [];
    const start = report.allProblems.length;
    await cdp.send('Page.navigate', { url }, sid);
    await sleep(waitMs || 2800);

    // 页面自身的错误态 / 全局提示
    const pageState = await evaluate(`(function(){
      var errMsg = document.querySelector('.el-message--error');
      var errText = errMsg ? errMsg.innerText.trim() : '';
      return {
        url: location.pathname + location.search + location.hash,
        title: document.title,
        errText: errText
      };
    })()`);
    if (pageState.errText) {
      push('ui', '页面错误提示：' + pageState.errText);
    }

    const added = report.allProblems.slice(start);
    const fatal = added.filter(p => !IGNORED.some(k => p.text.indexOf(k) > -1));
    report.pages[pageKey] = {
      url: url,
      actualUrl: pageState.url,
      title: pageState.title,
      fatalCount: fatal.length,
      problems: fatal
    };
  }

  // 先未登录访问登录页
  await visit('login', BASE + '/login', 2500);

  // 注入登录态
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

  // 逐个业务页面
  const pages = [
    ['person', '/person', 2600],
    ['task', '/task', 3200],
    ['delivery', '/delivery', 2600],
    ['milestone', '/milestone', 2600],
    ['capacity', '/capacity', 3000],
    ['capacity-trend', '/capacity/trend', 3200],
    ['config', '/config', 2800],
    ['role', '/role', 3200],
    ['account', '/account', 3000],
    ['line', '/line', 3200],
    ['line-evaluation', '/line?view=evaluation', 3200],
    ['line-contribution', '/line/contribution', 3000],
    ['line-records', '/line/records', 3000],
    ['line-settings', '/line/settings', 3000]
  ];
  for (const [key, p, wait] of pages) {
    await visit(key, BASE + p, wait);
  }

  // 任务详情：从列表页点第一行任务名进入
  await visit('task', BASE + '/task', 3200);
  currentPage = 'task-detail';
  pageProblems = [];
  const startDetail = report.allProblems.length;
  const clicked = await evaluate(
    '(function(){var b=document.querySelector(".el-table__body-wrapper tbody tr .task-link")||document.querySelector(".el-table__body-wrapper tbody tr .el-button--text");if(b){b.click();return "clicked"}return "no-task"})()'
  );
  await sleep(2800);
  const detailState = await evaluate('(function(){return {url:location.pathname+location.search+location.hash,title:document.title}})()');
  const addedDetail = report.allProblems.slice(startDetail);
  const fatalDetail = addedDetail.filter(p => !IGNORED.some(k => p.text.indexOf(k) > -1));
  report.pages['task-detail'] = {
    url: BASE + '/task -> click:' + clicked,
    actualUrl: detailState.url,
    title: detailState.title,
    fatalCount: fatalDetail.length,
    problems: fatalDetail
  };

  // 再回任务列表，打开「新建任务」弹窗后关闭，看弹窗内组件是否报错
  await visit('task', BASE + '/task', 3000);
  currentPage = 'task-dialog';
  const startDialog = report.allProblems.length;
  await evaluate(
    '(function(){var bs=document.querySelectorAll(".toolbar button, .panel button");for(var i=0;i<bs.length;i++){if(bs[i].innerText.trim()==="新建任务"){bs[i].click();return "clicked"}}return "no-btn"})()'
  );
  await sleep(1400);
  await evaluate(
    '(function(){var bs=document.querySelectorAll(".el-dialog__footer button");for(var i=0;i<bs.length;i++){if(bs[i].innerText.trim()==="取消"){bs[i].click();return "cancel"}}return "no-cancel"})()'
  );
  await sleep(500);
  const addedDialog = report.allProblems.slice(startDialog);
  const fatalDialog = addedDialog.filter(p => !IGNORED.some(k => k && p.text.indexOf(k) > -1));
  report.pages['task-dialog'] = {
    url: BASE + '/task (新建弹窗开关)',
    actualUrl: (await evaluate('location.pathname+location.hash')),
    title: '',
    fatalCount: fatalDialog.length,
    problems: fatalDialog
  };

  const fatalAll = report.allProblems.filter(p => !IGNORED.some(k => p.text.indexOf(k) > -1));
  report.summary = {
    pagesChecked: Object.keys(report.pages).length,
    totalFatal: fatalAll.length,
    verdict: fatalAll.length === 0 ? 'PASS' : 'FAIL'
  };

  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify(report, null, 2));

  console.log('=== 页面巡检汇总 ===');
  Object.keys(report.pages).forEach(k => {
    const p = report.pages[k];
    console.log(
      '[' + (p.fatalCount === 0 ? 'OK' : 'FAIL') + '] ' + k + '  (' + p.actualUrl + ')  问题数=' + p.fatalCount
    );
    p.problems.forEach(x => console.log('    - [' + x.kind + '] ' + x.text));
  });
  console.log('=== 汇总：' + JSON.stringify(report.summary));

  await cdp.send('Target.closeTarget', { targetId: target.targetId }).catch(() => {});
  browser.kill();
  try {
    fs.rmSync(profile, { recursive: true, force: true });
  } catch (e) {
    // 忽略
  }

  process.exit(fatalAll.length === 0 ? 0 : 1);
}

main().catch(err => {
  console.error('巡检失败：' + err.message);
  process.exit(1);
});
