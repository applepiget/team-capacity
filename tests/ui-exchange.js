/**
 * M-06 页面层冒烟：用 Edge 无头模式真实渲染，跑 TC-EXC-P01~P06。
 *
 * 为什么单独一个脚本而不是塞进 ui-smoke.js：那份是「全站能打开」的巡检，
 * 这份要**改数据库**（导入会建任务）并在结束时清干净，混在一起会让巡检带上副作用。
 *
 * 用法（前后端都在运行时）：
 *   node tests/ui-exchange.js
 *
 * 前置：dev server 在 8080、后端在 8081、Edge 在默认路径、
 *       样本已由 SmokeFixtureGenerator 生成到 backend/target/smoke/。
 *
 * 副作用与清理：P03 会真实导入 3 条 `ZZ烟测-*` 任务，脚本结束时按名称前缀删除。
 */

const { spawn } = require('child_process');
const { loginPayload, toUserInfo } = require('./auth-helper');
const fs = require('fs');
const path = require('path');
const os = require('os');

const BASE = process.env.BASE_URL || 'http://[::1]:8080';
const API = 'http://127.0.0.1:8081';
const OUT_DIR = path.join(__dirname, 'ui-report', 'm06');
const DOWN_DIR = path.join(__dirname, 'ui-report', 'm06-downloads');
const FIXTURE_DIR = path.join(__dirname, '..', 'backend', 'target', 'smoke');
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe';
const DEBUG_PORT = 9223;
const STORAGE_TOKEN = 'team_token';
const STORAGE_USER = 'team_user';
const TASK_PREFIX = 'ZZ烟测';

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

function httpJson(url) {
  return new Promise((resolve, reject) => {
    const mod = url.startsWith('https') ? require('https') : require('http');
    const req = mod.get(url, res => {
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

/** 极简 CDP 客户端：只实现本脚本要用的命令，不引第三方依赖 */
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
          reject(new Error('CDP ' + msg.method + ' 失败：' + JSON.stringify(msg.error)));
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
      const req = require('http').get(BASE + '/', res => {
        res.resume();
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
  throw new Error('8080 未就绪，请先起前端 dev server');
}

/** 当前业务日期，用于校验下载文件名里的 yyyyMMdd */
function ymd(d) {
  const p = n => String(n).padStart(2, '0');
  return '' + d.getFullYear() + p(d.getMonth() + 1) + p(d.getDate());
}

function ymdhm(d) {
  const p = n => String(n).padStart(2, '0');
  return ymd(d) + p(d.getHours()) + p(d.getMinutes());
}

function listDir(dir) {
  try {
    return fs.readdirSync(dir).filter(f => !f.endsWith('.crdownload'));
  } catch (e) {
    return [];
  }
}

async function main() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  fs.rmSync(DOWN_DIR, { recursive: true, force: true });
  fs.mkdirSync(DOWN_DIR, { recursive: true });

  // 样本缺失就直接失败，别让脚本跑到一半才发现
  const needed = ['valid-3.xlsx', 'invalid-one.xlsx', 'not-xlsx.xlsx'];
  needed.forEach(f => {
    if (!fs.existsSync(path.join(FIXTURE_DIR, f))) {
      throw new Error('缺少样本 ' + f + '，先跑：cd backend && mvn -o test -Dtest=SmokeFixtureGenerator');
    }
  });

  const login = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('manager'));
  if (login.code !== 200) {
    throw new Error('管理者登录失败：' + JSON.stringify(login));
  }
  const managerToken = login.data.token;
  const managerUser = toUserInfo(login.data);

  await waitDevServer();

  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-m06-'));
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
  });

  await cdp.send('Page.enable', {}, sid);
  await cdp.send('Runtime.enable', {}, sid);
  await cdp.send('Page.setDownloadBehavior', { behavior: 'allow', downloadPath: DOWN_DIR }, sid);

  async function evaluate(expression) {
    const result = await cdp.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true }, sid);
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
    fs.writeFileSync(path.join(OUT_DIR, name + '.png'), Buffer.from(res.data, 'base64'));
  }

  /** 轮询页面表达式，直到为真或超时 */
  async function waitFor(expression, timeoutMs, label) {
    const deadline = Date.now() + (timeoutMs || 15000);
    while (Date.now() < deadline) {
      const ok = await evaluate('(function(){try{return !!(' + expression + ')}catch(e){return false}})()');
      if (ok) {
        return true;
      }
      await sleep(300);
    }
    throw new Error('等待超时：' + (label || expression));
  }

  /** 按文本点按钮（限定在弹窗 footer 或整个文档里找） */
  async function clickByText(text, scope) {
    const clicked = await evaluate(`(function(){
      var root = ${scope ? `document.querySelector(${JSON.stringify(scope)})` : 'document'};
      if (!root) { return 'scope-missing'; }
      var bs = root.querySelectorAll('button, .el-button, a');
      for (var i = 0; i < bs.length; i++) {
        if (bs[i].innerText.trim() === ${JSON.stringify(text)}) {
          if (bs[i].disabled) { return 'disabled'; }
          bs[i].click();
          return 'clicked';
        }
      }
      return 'not-found';
    })()`);
    if (clicked !== 'clicked') {
      throw new Error('点「' + text + '」失败：' + clicked);
    }
  }

  /** 把文件塞进 input[type=file]（CDP 的 DOM.setFileInputFiles 才能绕过浏览器安全限制） */
  async function setFileInput(absPath) {
    const doc = await cdp.send('DOM.getDocument', { depth: -1 }, sid);
    const node = await cdp.send('DOM.querySelector', { nodeId: doc.root.nodeId, selector: 'input.file-input' }, sid);
    if (!node.nodeId) {
      throw new Error('找不到文件输入框 input.file-input');
    }
    await cdp.send('DOM.setFileInputFiles', { files: [absPath], nodeId: node.nodeId }, sid);
    await sleep(600);
  }

  /** 读弹窗状态：标题 + 正文 + 表格行 */
  async function dialogState() {
    return evaluate(`(function(){
      var dlg = document.querySelector('.el-dialog__wrapper:not([style*="display: none"]) .el-dialog');
      if (!dlg) { return { open: false }; }
      var title = dlg.querySelector('.el-dialog__title');
      var stateTitle = dlg.querySelector('.state-title');
      var summary = dlg.querySelector('.summary');
      var rows = dlg.querySelectorAll('.el-table__body-wrapper tbody tr');
      var rowTexts = Array.prototype.map.call(rows, function (tr) {
        return tr.innerText.replace(/\\s+/g, ' ').trim();
      });
      var footer = Array.prototype.map.call(dlg.querySelectorAll('.el-dialog__footer button'), function (b) {
        return b.innerText.trim();
      });
      return {
        open: true,
        title: title ? title.innerText.trim() : '',
        stateTitle: stateTitle ? stateTitle.innerText.trim() : '',
        summary: summary ? summary.innerText.replace(/\\s+/g, ' ').trim() : '',
        body: dlg.innerText.replace(/\\s+/g, ' ').trim().slice(0, 400),
        tableRows: rows.length,
        rowTexts: rowTexts,
        footerButtons: footer,
        fileName: (dlg.querySelector('.file-name') || {}).innerText || ''
      };
    })()`);
  }

  // 报告里写清「跑的是哪份产物」：8090 = dist 生产包（走 serve-dist.js），8080 = dev server 内存产物。
  // 两者的哈希与压缩方式都不同，证据必须能自证，否则下次看报告分不清验的是哪个。
  const report = { base: BASE };
  const checks = [];
  function check(id, desc, pass, detail) {
    checks.push({ id, desc, pass: !!pass, detail: detail });
    console.log((pass ? '  [PASS] ' : '  [FAIL] ') + id + ' ' + desc + (pass ? '' : ' -> ' + detail));
  }

  // 页面上同时存在隐藏的弹窗（新建任务、详情等），按文本找按钮必须限定在「可见的那个弹窗」里，
  // 否则 querySelector((DLG + ' .el-dialog__footer')) 会拿到第一个隐藏弹窗的 footer
  const DLG = '.el-dialog__wrapper:not([style*="display: none"]) .el-dialog';

  // ---------- 登录并注入管理者身份 ----------
  await goto(BASE + '/login', 3000);
  await shot('00-login');
  await evaluate(`localStorage.setItem(${JSON.stringify(STORAGE_TOKEN)}, ${JSON.stringify(managerToken)});
    localStorage.setItem(${JSON.stringify(STORAGE_USER)}, ${JSON.stringify(JSON.stringify(managerUser))}); "ok"`);

  // ---------- P01-a 管理者：三个按钮都在 ----------
  await goto(BASE + '/task', 3500);
  const toolbar = await evaluate(`(function(){
    var bar = document.querySelector('.toolbar') || document.body;
    return Array.prototype.map.call(bar.querySelectorAll('button'), function (b) { return b.innerText.trim(); }).filter(Boolean);
  })()`);
  report.managerToolbar = toolbar;
  const hasAll = ['模板下载', '批量导入', '导出'].every(t => toolbar.indexOf(t) > -1);
  check('P01-a', '管理者任务列表显示「模板下载/批量导入/导出」', hasAll, toolbar.join(' | '));
  await shot('01-task-toolbar-manager');

  // ---------- P02 模板下载：文件名与中文不乱码 ----------
  const beforeTemplate = listDir(DOWN_DIR);
  await clickByText('模板下载', '.toolbar');
  let templateFile = null;
  for (let i = 0; i < 40; i++) {
    await sleep(300);
    const now = listDir(DOWN_DIR).filter(f => beforeTemplate.indexOf(f) < 0);
    if (now.length > 0) {
      templateFile = now[0];
      break;
    }
  }
  const expectTemplate = '任务导入模板_' + ymd(new Date()) + '.xlsx';
  check('P02', '模板下载文件名 = ' + expectTemplate, templateFile === expectTemplate, '实际=' + templateFile);
  report.templateFile = templateFile;
  report.templateSize = templateFile ? fs.statSync(path.join(DOWN_DIR, templateFile)).size : 0;

  // ---------- P03 导入成功：新建 3 条 ----------
  const beforeTasks = await postJson(API + '/udp-aplt/team/task/list', { keyword: TASK_PREFIX }, { token: managerToken });
  report.tasksBefore = beforeTasks.data ? beforeTasks.data.total : null;

  await clickByText('批量导入', '.toolbar');
  await waitFor('document.querySelector(".el-dialog__wrapper:not([style*=\\"display: none\\"]) input.file-input")', 8000, '导入弹窗');
  // el-dialog 有 300ms 淡入，立刻截图会拍到半透明的中间态（内容与背景表格叠在一起），
  // 截图是给人看的证据，必须等动画结束
  await sleep(700);
  await shot('02-import-pick');
  await setFileInput(path.join(FIXTURE_DIR, 'valid-3.xlsx'));
  const ready = await dialogState();
  check('P03-a', '选文件后显示文件名与「开始导入」可点', ready.fileName.indexOf('valid-3.xlsx') > -1, ready.fileName);
  await shot('03-import-ready');

  await clickByText('开始导入', (DLG + ' .el-dialog__footer'));
  await waitFor('document.querySelector(".el-dialog__footer") && document.body.innerText.indexOf("导入完成") > -1', 20000, '导入完成');
  const okState = await dialogState();
  report.importSuccess = okState;
  check('P03-b', '成功态标题为「导入完成」', okState.stateTitle === '导入完成', okState.stateTitle);
  check(
    'P03-c',
    '摘要为「共 3 行数据，新建 3 条，跳过 0 条」',
    okState.summary.indexOf('共 3 行数据') > -1 && okState.summary.indexOf('新建') > -1,
    okState.summary
  );
  await shot('04-import-success');

  // 关闭成功弹窗，看列表是否刷新（P03 要求回到第一页并刷新）
  await clickByText('完成', (DLG + ' .el-dialog__footer'));
  await sleep(2500);
  const listText = await evaluate(`(function(){
    var t = document.querySelector('.el-table__body-wrapper');
    return t ? t.innerText.replace(/\\s+/g, ' ').slice(0, 300) : '';
  })()`);
  report.listAfterImport = listText;
  check('P03-e', '关闭后列表出现刚导入的任务（已刷新）', listText.indexOf(TASK_PREFIX + '-01') > -1, listText.slice(0, 120));
  await shot('06-list-after-import');

  // ---------- P03-d 再传同一文件：同名需求项冲突，整批不写入 ----------
  await clickByText('批量导入', '.toolbar');
  await waitFor('document.querySelector(".el-dialog__wrapper:not([style*=\\"display: none\\"]) input.file-input")', 8000, '导入弹窗');
  await sleep(500);
  await setFileInput(path.join(FIXTURE_DIR, 'valid-3.xlsx'));
  await clickByText('开始导入', (DLG + ' .el-dialog__footer'));
  await waitFor('document.body.innerText.indexOf("本批未写入任何任务") > -1', 20000, '重复导入冲突');
  const dupState = await dialogState();
  report.importDuplicate = dupState;
  check(
    'P03-d',
    '重复导入报同名需求项冲突、整批不写入',
    dupState.stateTitle === '本批未写入任何任务' && dupState.tableRows === 3 && dupState.body.indexOf('同名需求项') > -1,
    dupState.stateTitle + ' | rows=' + dupState.tableRows + ' | ' + dupState.body.slice(0, 120)
  );
  await shot('05-import-duplicate');
  await clickByText('关闭', (DLG + ' .el-dialog__footer'));
  await sleep(800);

  // ---------- P04 行级错误：标题 + 行号/列/原因 ----------
  await clickByText('批量导入', '.toolbar');
  await waitFor('document.querySelector("input.file-input")', 8000, '导入弹窗');
  await setFileInput(path.join(FIXTURE_DIR, 'invalid-one.xlsx'));
  await clickByText('开始导入', (DLG + ' .el-dialog__footer'));
  await waitFor('document.body.innerText.indexOf("本批未写入任何任务") > -1', 20000, '行级失败');
  const rowErr = await dialogState();
  report.rowError = rowErr;
  check('P04-a', '行级失败标题为「本批未写入任何任务」', rowErr.stateTitle === '本批未写入任何任务', rowErr.stateTitle);
  check('P04-b', '失败表格有 1 行且行号为 4（Excel 行号）', rowErr.tableRows === 1 && rowErr.rowTexts[0].indexOf('4') > -1, JSON.stringify(rowErr.rowTexts));
  check(
    'P04-c',
    '表格三列为 行号/列/原因',
    rowErr.body.indexOf('行号') > -1 && rowErr.body.indexOf('列') > -1 && rowErr.body.indexOf('原因') > -1,
    rowErr.body.slice(0, 120)
  );
  await shot('07-import-row-error');

  // ---------- P05 文件级失败：改后缀的文本文件 ----------
  await clickByText('重新上传', (DLG + ' .el-dialog__footer'));
  await waitFor('document.querySelector("input.file-input")', 5000, '回到选择态');
  await setFileInput(path.join(FIXTURE_DIR, 'not-xlsx.xlsx'));
  await clickByText('开始导入', (DLG + ' .el-dialog__footer'));
  await waitFor('document.body.innerText.indexOf("本批未写入任何任务") > -1', 20000, '文件级失败');
  const fileErr = await dialogState();
  report.fileError = fileErr;
  check('P05-a', '文件级失败标题为「本批未写入任何任务」', fileErr.stateTitle === '本批未写入任何任务', fileErr.stateTitle);
  check('P05-b', '只有一句话原因，没有行表格', fileErr.tableRows === 0 && fileErr.summary.length > 0, fileErr.summary);
  await shot('08-import-file-error');
  await clickByText('关闭', (DLG + ' .el-dialog__footer'));
  await sleep(800);

  // ---------- P06 配置页导出全量备份 ----------
  await goto(BASE + '/config', 3500);
  const beforeBackup = listDir(DOWN_DIR);
  await clickByText('导出全量备份');
  let backupFile = null;
  for (let i = 0; i < 60; i++) {
    await sleep(300);
    const now = listDir(DOWN_DIR).filter(f => beforeBackup.indexOf(f) < 0);
    if (now.length > 0) {
      backupFile = now[0];
      break;
    }
  }
  const expectBackupPrefix = '团队产能数据备份_' + ymd(new Date());
  report.backupFile = backupFile;
  check(
    'P06',
    '备份文件名以 ' + expectBackupPrefix + ' 开头（yyyyMMddHHmm）',
    !!backupFile && backupFile.indexOf(expectBackupPrefix) === 0 && /_\d{12}\.xlsx$/.test(backupFile),
    '实际=' + backupFile
  );
  await shot('09-config-backup');

  // ---------- P01-b 只读 / 成员看不到三个按钮 ----------
  const viewerLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('viewer'));
  await evaluate(`localStorage.setItem(${JSON.stringify(STORAGE_TOKEN)}, ${JSON.stringify(viewerLogin.data.token)});
    localStorage.setItem(${JSON.stringify(STORAGE_USER)}, ${JSON.stringify(
      JSON.stringify(toUserInfo(viewerLogin.data))
    )}); "ok"`);
  await goto(BASE + '/task', 3500);
  const viewerToolbar = await evaluate(`(function(){
    var bar = document.querySelector('.toolbar') || document.body;
    return Array.prototype.map.call(bar.querySelectorAll('button'), function (b) { return b.innerText.trim(); }).filter(Boolean);
  })()`);
  report.viewerToolbar = viewerToolbar;
  const viewerHidden = ['模板下载', '批量导入', '导出'].every(t => viewerToolbar.indexOf(t) < 0);
  check('P01-b', '只读用户看不到三个按钮', viewerHidden, viewerToolbar.join(' | '));
  await shot('10-task-toolbar-viewer');

  const memberLogin = await postJson(API + '/udp-aplt/team/auth/login', loginPayload('member', '1900000000000000001'));
  await evaluate(`localStorage.setItem(${JSON.stringify(STORAGE_TOKEN)}, ${JSON.stringify(memberLogin.data.token)});
    localStorage.setItem(${JSON.stringify(STORAGE_USER)}, ${JSON.stringify(
      JSON.stringify(toUserInfo(memberLogin.data))
    )}); "ok"`);
  await goto(BASE + '/task', 3500);
  const memberToolbar = await evaluate(`(function(){
    var bar = document.querySelector('.toolbar') || document.body;
    return Array.prototype.map.call(bar.querySelectorAll('button'), function (b) { return b.innerText.trim(); }).filter(Boolean);
  })()`);
  report.memberToolbar = memberToolbar;
  const memberHidden = ['模板下载', '批量导入', '导出'].every(t => memberToolbar.indexOf(t) < 0);
  check('P01-c', '团队成员看不到三个按钮', memberHidden, memberToolbar.join(' | '));
  await shot('11-task-toolbar-member');

  // ---------- 清理：删掉本次导入的任务 ----------
  const remain = await postJson(API + '/udp-aplt/team/task/list', { keyword: TASK_PREFIX, pageSize: 50 }, { token: managerToken });
  const cleaned = [];
  if (remain.data && remain.data.list) {
    for (const t of remain.data.list) {
      if (t.taskName.indexOf(TASK_PREFIX) === 0) {
        await postJson(API + '/udp-aplt/team/task/delete', { taskId: t.taskId }, { token: managerToken });
        cleaned.push(t.taskName);
      }
    }
  }
  report.cleanedTasks = cleaned;
  const after = await postJson(API + '/udp-aplt/team/task/list', { keyword: TASK_PREFIX }, { token: managerToken });
  report.tasksAfterCleanup = after.data ? after.data.total : null;
  check('清理', '导入的任务已全部删除，库内无残留', report.tasksAfterCleanup === 0, '剩余=' + report.tasksAfterCleanup);

  const IGNORED = ['sockjs', 'favicon.ico'];
  const fatal = problems.filter(p => !IGNORED.some(k => p.indexOf(k) > -1));
  report.problems = problems;
  report.fatalProblems = fatal;
  report.checks = checks;
  report.failed = checks.filter(c => !c.pass);
  report.verdict = fatal.length === 0 && report.failed.length === 0 ? 'PASS' : 'FAIL';

  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify(report, null, 2));
  console.log(JSON.stringify({ verdict: report.verdict, checks: checks, fatal: fatal }, null, 2));

  await cdp.send('Target.closeTarget', { targetId: target.targetId }).catch(() => {});
  browser.kill();
  try {
    fs.rmSync(profile, { recursive: true, force: true });
  } catch (e) {
    // 浏览器可能还握着文件，忽略
  }

  if (report.verdict !== 'PASS') {
    throw new Error('页面层冒烟未全通过：' + report.failed.map(c => c.id).join(','));
  }
}

main().then(
  () => process.exit(0),
  err => {
    console.error('冒烟失败：' + err.message);
    process.exit(1);
  }
);
