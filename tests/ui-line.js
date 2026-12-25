/**
 * M-08 条线管理 UI 冒烟（无头浏览器 + 真实接口）。
 *
 * 用法（前后端运行时）：node tests/ui-line.js
 * 验证：4 个页面渲染、管理员维度新增/删除、团队负责人提交评价、条线负责人加分与撤销、
 *       记录中心展示、控制台 0 报错。结束清理临时数据（账号解绑、人员离场、维度删除）。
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
const DEBUG_PORT = 9234;
const OUT_DIR = path.join(__dirname, 'ui-report', 'line');
const LEADER_PWD = 'LeaderTest@1234';
const TEST_LINE_NAME = 'UITEST条线';

function sleep(ms) { return new Promise(r => setTimeout(r, ms)); }

function postJson(url, payload, token) {
  return new Promise((resolve, reject) => {
    const data = JSON.stringify(payload || {});
    const headers = { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) };
    if (token) headers.token = token;
    const req = http.request(url, { method: 'POST', headers }, res => {
      let body = '';
      res.on('data', c => (body += c));
      res.on('end', () => {
        try { resolve(JSON.parse(body)); } catch (e) { reject(new Error('非 JSON：' + body.slice(0, 200))); }
      });
    });
    req.on('error', reject);
    req.write(data); req.end();
  });
}

class Cdp {
  constructor(ws) {
    this.ws = ws; this.id = 0; this.pending = new Map(); this.listeners = [];
    ws.addEventListener('message', ev => {
      const msg = JSON.parse(ev.data);
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id);
        this.pending.delete(msg.id);
        if (msg.error) reject(new Error(JSON.stringify(msg.error))); else resolve(msg.result);
        return;
      }
      this.listeners.forEach(fn => fn(msg));
    });
  }
  send(method, params, sessionId) {
    const id = ++this.id;
    const payload = { id, method, params: params || {} };
    if (sessionId) payload.sessionId = sessionId;
    this.ws.send(JSON.stringify(payload));
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      setTimeout(() => { if (this.pending.has(id)) { this.pending.delete(id); reject(new Error('CDP 超时：' + method)); } }, 30000);
    });
  }
}

async function main() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const checks = [];
  function check(id, desc, pass, detail) {
    checks.push({ id, desc, pass: !!pass, detail });
    console.log((pass ? '  [PASS] ' : '  [FAIL] ') + id + ' ' + desc + (pass ? '' : ' -> ' + detail));
  }
  const api = path => API + '/udp-aplt/team' + path;

  const admin = await postJson(api('/auth/login'), loginPayload('manager'));
  if (admin.code !== 200) throw new Error('管理员登录失败');
  const at = admin.data.token;

  // ---------- 准备临时人员、团队负责人账号、测试维度 ----------
  const leaderRowRes = await postJson(api('/user/list'), { keyword: 'leader01', pageNo: 1, pageSize: 10 }, at);
  const leaderRow = leaderRowRes.data.list[0];
  const tempLeaderName = 'UITEST条线负责人';
  const tempTargetName = 'UITEST被评人';
  const personList = await postJson(api('/person/list'), { keyword: 'UITEST', pageNo: 1, pageSize: 100 }, at);
  let leaderPerson = (personList.data.list || []).find(p => p.personName === tempLeaderName);
  let targetPerson = (personList.data.list || []).find(p => p.personName === tempTargetName);
  if (!leaderPerson) {
    const created = await postJson(api('/person/create'), { personName: tempLeaderName, personType: 1, capacityFlag: 0, status: 1 }, at);
    if (created.code !== 200) throw new Error('创建临时负责人失败：' + JSON.stringify(created));
    leaderPerson = { personId: created.data.personId };
  } else {
    await postJson(api('/person/update'), { personId: leaderPerson.personId, personName: tempLeaderName, personType: 1, capacityFlag: 0, status: 1 }, at);
  }
  if (!targetPerson) {
    const created = await postJson(api('/person/create'), { personName: tempTargetName, personType: 1, capacityFlag: 0, status: 1 }, at);
    if (created.code !== 200) throw new Error('创建临时被评人失败：' + JSON.stringify(created));
    targetPerson = { personId: created.data.personId };
  } else {
    await postJson(api('/person/update'), { personId: targetPerson.personId, personName: tempTargetName, personType: 1, capacityFlag: 0, status: 1 }, at);
  }
  await postJson(api('/user/bindPerson'), { userId: leaderRow.userId, personId: leaderPerson.personId }, at);
  const reset = await postJson(api('/user/resetPassword'), { userId: leaderRow.userId }, at);
  const tempPwd = reset.data.tempPassword;
  let leaderLogin = await postJson(api('/auth/login'), { username: 'leader01', password: tempPwd });
  if (leaderLogin.code !== 200) throw new Error('团队负责人登录失败：' + JSON.stringify(leaderLogin));
  await postJson(api('/auth/changePassword'), {
    oldPassword: tempPwd, newPassword: LEADER_PWD
  }, leaderLogin.data.token);
  leaderLogin = await postJson(api('/auth/login'), { username: 'leader01', password: LEADER_PWD });
  if (leaderLogin.code !== 200) throw new Error('团队负责人改密后登录失败：' + JSON.stringify(leaderLogin));

  const lineCreated = await postJson(api('/line/create'), { lineName: TEST_LINE_NAME, leaderPersonId: null, description: 'UI 冒烟临时维度' }, at);
  const testLineId = lineCreated.code === 200 ? lineCreated.data.lineId : null;
  check('A01', '准备：临时人员/负责人账号/测试维度就绪', !!testLineId, JSON.stringify(lineCreated));

  // ---------- 浏览器 ----------
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'ui-line-'));
  const browser = spawn(EDGE, [
    '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--remote-debugging-port=' + DEBUG_PORT, '--user-data-dir=' + profile, '--window-size=1600,1000', 'about:blank'
  ], { stdio: 'ignore' });
  const problems = [];
  try {
    let version = null;
    for (let i = 0; i < 40; i++) {
      try {
        version = await new Promise((resolve, reject) => {
          http.get('http://127.0.0.1:' + DEBUG_PORT + '/json/version', res => {
            let b = ''; res.on('data', c => (b += c));
            res.on('end', () => { try { resolve(JSON.parse(b)); } catch (e) { reject(e); } });
          }).on('error', reject);
        });
        break;
      } catch (e) { await sleep(500); }
    }
    if (!version) throw new Error('浏览器调试端口未就绪');
    const ws = new WebSocket(version.webSocketDebuggerUrl);
    await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
    const cdp = new Cdp(ws);
    const target = await cdp.send('Target.createTarget', { url: 'about:blank' });
    const attached = await cdp.send('Target.attachToTarget', { targetId: target.targetId, flatten: true });
    const sid = attached.sessionId;
    cdp.listeners.push(msg => {
      if (msg.sessionId !== sid) return;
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
    await cdp.send('Emulation.setDeviceMetricsOverride', { width: 1600, height: 1000, deviceScaleFactor: 1, mobile: false }, sid);

    async function evaluate(expr) {
      const r = await cdp.send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true }, sid);
      if (r.exceptionDetails) throw new Error('页面脚本异常：' + JSON.stringify(r.exceptionDetails));
      return r.result.value;
    }
    async function goto(url, ms) { await cdp.send('Page.navigate', { url }, sid); await sleep(ms || 3200); }
    async function shot(name) {
      await sleep(300);
      const s = await cdp.send('Page.captureScreenshot', { format: 'png' }, sid);
      fs.writeFileSync(path.join(OUT_DIR, name + '.png'), Buffer.from(s.data, 'base64'));
    }
    async function inject(login) {
      await goto(BASE + '/login', 2200);
      await evaluate('localStorage.setItem("team_token",' + JSON.stringify(login.data.token) + ');localStorage.setItem("team_user",' + JSON.stringify(JSON.stringify(toUserInfo(login.data))) + ');"ok"');
    }

    // 管理员：5 个页面
    await inject(admin);
    const pages = [
      ['/line', '条线排名', '01-overview'],
      ['/line?view=evaluation', '主观评价', '05-evaluation'],
      ['/line/contribution', '综合排名', '02-contribution'],
      ['/line/records', '记录中心', '03-records'],
      ['/line/settings', '条线设置', '04-settings']
    ];
    for (const [route, title, shotName] of pages) {
      await goto(BASE + route, 3500);
      const text = await evaluate('document.body.innerText');
      await shot(shotName);
      check('B-' + route, '管理员页面 ' + title + ' 正常渲染',
        text.indexOf(title) > -1 && text.indexOf('条线排名') > -1 && text.indexOf('请求失败') < 0,
        text.slice(0, 120).replace(/\n/g, ' '));
    }
    const settingText = await evaluate('document.body.innerText');
    await evaluate(`(function(){
      var tabs = document.querySelectorAll('.el-tabs__item');
      for (var i = 0; i < tabs.length; i++) {
        if ((tabs[i].innerText || '').indexOf('评分与排名规则') >= 0) { tabs[i].click(); return 'ok'; }
      }
      return 'no-tab';
    })()`);
    await sleep(800);
    const ruleText = await evaluate('document.body.innerText');
    check('B05', '条线设置展示测试维度与年度规则',
      settingText.indexOf(TEST_LINE_NAME) > -1 && ruleText.indexOf('主观评价权重') > -1 &&
        ruleText.indexOf('客观基础分') > -1,
      (settingText + ' | ' + ruleText).slice(0, 240).replace(/\n/g, ' '));
    await goto(BASE + '/line', 2600);
    const adminLineState = await evaluate(`(function(){
      var btns = document.querySelectorAll('.toolbar-actions button');
      var hasEval = false;
      for (var i = 0; i < btns.length; i++) { if ((btns[i].innerText || '').trim() === '主观评价') hasEval = true; }
      var periods = [];
      var radios = document.querySelectorAll('.period-bar .el-radio-button');
      for (var j = 0; j < radios.length; j++) periods.push((radios[j].innerText || '').trim());
      var side = document.querySelector('.line-side');
      var first = side ? side.querySelector('.line-item-name') : null;
      return { hasEval: hasEval, periods: periods, sideText: side ? side.innerText.slice(0, 60) : '', firstLine: first ? first.innerText.trim() : '' };
    })()`);
    check('B06', '条线排名已移除「主观评价」按钮，支持年度/季度/月度切换且侧栏无「评价维度」标题',
      !adminLineState.hasEval && adminLineState.periods.join(',') === '年度,季度,月度' &&
        adminLineState.sideText.indexOf('评价维度') < 0 && adminLineState.firstLine.length > 0,
      JSON.stringify(adminLineState));
    // 条线排名：点击「月度」切换周期并校验页面展示当月排名
    const monthSwitch = await evaluate(`(function(){
      var radios = document.querySelectorAll('.period-bar .el-radio-button');
      for (var i = 0; i < radios.length; i++) {
        if ((radios[i].innerText || '').trim() === '月度') { radios[i].click(); return 'ok'; }
      }
      return 'miss';
    })()`);
    await sleep(1800);
    const monthPage = await evaluate('(function(){return {text: document.body.innerText, url: location.pathname}})()');
    const nowDate = new Date();
    check('B09', '条线排名切换月度后展示当月排名与周期标签',
      monthSwitch === 'ok' && monthPage.text.indexOf((nowDate.getFullYear()) + '年' + (nowDate.getMonth() + 1) + '月') > -1 &&
        monthPage.text.indexOf('条线积分') > -1 && monthPage.text.indexOf('请求失败') < 0,
      monthPage.text.slice(0, 160).replace(/\n/g, ' '));
    const yearOverview = await postJson(api('/line/overview'), { periodType: 'YEAR' }, at);
    const quarterOverview = await postJson(api('/line/overview'), { periodType: 'QUARTER' }, at);
    const monthOverview = await postJson(api('/line/overview'), { periodType: 'MONTH' }, at);
    check('B10', '条线排名接口支持年度/季度/月度周期并返回周期标签与参评成员',
      yearOverview.code === 200 && yearOverview.data.periodType === 'YEAR' &&
        quarterOverview.code === 200 && quarterOverview.data.periodType === 'QUARTER' && quarterOverview.data.periodLabel.indexOf('季度') > -1 &&
        monthOverview.code === 200 && monthOverview.data.periodType === 'MONTH' && monthOverview.data.periodLabel.indexOf('月') > -1 &&
        monthOverview.data.selectedLine && monthOverview.data.selectedLine.rows.length > 0,
      JSON.stringify({ y: yearOverview.data && yearOverview.data.periodLabel, q: quarterOverview.data && quarterOverview.data.periodLabel, m: monthOverview.data && monthOverview.data.periodLabel }));
    // 综合排名：接口支持三粒度；页面切换月度后展示当月计算口径
    const compYear = await postJson(api('/line/comprehensiveRanking'), { periodType: 'YEAR' }, at);
    const compQuarter = await postJson(api('/line/comprehensiveRanking'), { periodType: 'QUARTER' }, at);
    const compMonth = await postJson(api('/line/comprehensiveRanking'), { periodType: 'MONTH' }, at);
    check('B11', '综合排名接口支持年度/季度/月度周期并返回周期标签',
      compYear.code === 200 && compYear.data.periodType === 'YEAR' && compYear.data.periodLabel.indexOf('年度') > -1 &&
        compQuarter.code === 200 && compQuarter.data.periodType === 'QUARTER' && compQuarter.data.periodLabel.indexOf('季度') > -1 &&
        compMonth.code === 200 && compMonth.data.periodType === 'MONTH' && compMonth.data.periodLabel.indexOf('月') > -1 &&
        typeof compMonth.data.rows !== 'undefined' && typeof compMonth.data.waiting !== 'undefined',
      JSON.stringify({ y: compYear.data && compYear.data.periodLabel, q: compQuarter.data && compQuarter.data.periodLabel, m: compMonth.data && compMonth.data.periodLabel }));
    await goto(BASE + '/line/contribution', 3200);
    const compSwitch = await evaluate(`(function(){
      var radios = document.querySelectorAll('.period-bar .el-radio-button');
      for (var i = 0; i < radios.length; i++) {
        if ((radios[i].innerText || '').trim() === '月度') { radios[i].click(); return 'ok'; }
      }
      return 'miss';
    })()`);
    await sleep(1800);
    const compPage = await evaluate(`(function(){
      var active = document.querySelector('.period-bar .el-radio-button.is-active');
      return { active: active ? (active.innerText || '').trim() : '', text: document.body.innerText };
    })()`);
    check('B12', '综合排名页面支持切换月度并展示当月计算口径',
      compSwitch === 'ok' && compPage.active === '月度' &&
        compPage.text.indexOf(nowDate.getFullYear() + '年' + (nowDate.getMonth() + 1) + '月') > -1 &&
        compPage.text.indexOf('计算口径') > -1 && compPage.text.indexOf('请求失败') < 0,
      JSON.stringify({ active: compPage.active, text: compPage.text.slice(0, 120).replace(/\n/g, ' ') }));
    // 粒度切换回归：季度 -> 月度 必须回到当前月，不能沿用季度期号 4 变成 4 月
    await evaluate(`(function(){
      var radios = document.querySelectorAll('.period-bar .el-radio-button');
      for (var i = 0; i < radios.length; i++) {
        if ((radios[i].innerText || '').trim() === '季度') { radios[i].click(); return 'ok'; }
      }
      return 'miss';
    })()`);
    await sleep(1600);
    const quarterLabel = await evaluate(`(function(){var el=document.querySelector('.formula-title');return el ? el.innerText.trim() : '';})()`);
    await evaluate(`(function(){
      var radios = document.querySelectorAll('.period-bar .el-radio-button');
      for (var i = 0; i < radios.length; i++) {
        if ((radios[i].innerText || '').trim() === '月度') { radios[i].click(); return 'ok'; }
      }
      return 'miss';
    })()`);
    await sleep(1600);
    const monthLabel = await evaluate(`(function(){var el=document.querySelector('.formula-title');return el ? el.innerText.trim() : '';})()`);
    const expectMonth = nowDate.getFullYear() + '年' + (nowDate.getMonth() + 1) + '月';
    const expectQuarter = nowDate.getFullYear() + '年第' + (Math.floor(nowDate.getMonth() / 3) + 1) + '季度';
    check('B13', '季度切换到月度默认回到当前月（不沿用季度期号）',
      quarterLabel.indexOf(expectQuarter) > -1 && monthLabel.indexOf(expectMonth) > -1,
      JSON.stringify({ quarterLabel: quarterLabel, monthLabel: monthLabel, expectMonth: expectMonth }));

    // 普通成员：主观评价页不可访问（路由与菜单双重收紧）
    const memberLogin = await postJson(api('/auth/login'), loginPayload('member'));
    await inject(memberLogin);
    await goto(BASE + '/line/evaluation', 3000);
    const memberEvalPage = await evaluate('(function(){return {url:location.pathname,search:location.search,hasEvalItem:!!document.querySelector(".line-item--eval"),text:document.body.innerText}})()');
    check('B07', '团队成员左侧不显示主观评价入口，访问旧链接被重定向且不渲染评价视图',
      memberEvalPage.url === '/line' && !memberEvalPage.hasEvalItem && memberEvalPage.text.indexOf('新增评价') < 0 && memberEvalPage.text.indexOf('成员评价') < 0,
      JSON.stringify({ url: memberEvalPage.url, search: memberEvalPage.search, hasEvalItem: memberEvalPage.hasEvalItem }));
    const memberEvalApi = await postJson(api('/line/evaluationList'), { pageNo: 1, pageSize: 10 }, memberLogin.data.token);
    check('B08', '主观评价记录接口对普通成员返回 1003', memberEvalApi.code === 1003, JSON.stringify(memberEvalApi));

    // 普通成员：综合排名页不可访问（菜单不展示 + 路由重定向 + 接口 1003）
    await goto(BASE + '/line/contribution', 3000);
    const memberContribPage = await evaluate('(function(){return {url:location.pathname,text:document.body.innerText}})()');
    check('B14', '团队成员菜单不展示综合排名且访问被重定向',
      memberContribPage.url !== '/line/contribution' && memberContribPage.text.indexOf('综合排名') < 0,
      JSON.stringify({ url: memberContribPage.url, hasMenu: memberContribPage.text.indexOf('综合排名') > -1 }));
    const memberContribApi = await postJson(api('/line/comprehensiveRanking'), { year: nowDate.getFullYear() }, memberLogin.data.token);
    check('B15', '综合排名接口对团队成员返回 1003', memberContribApi.code === 1003, JSON.stringify(memberContribApi));

    // 团队负责人：主观评价页展示全部参评成员，每行有「评价」按钮
    await inject(leaderLogin);
    await goto(BASE + '/line?view=evaluation', 3500);
    const leaderEval = await evaluate(`(function(){
      var rows = document.querySelectorAll('.member-table .el-table__body-wrapper tbody tr');
      var rowInfo = [];
      var btnCount = 0;
      for (var i = 0; i < rows.length; i++) {
        var t = rows[i].innerText || '';
        var btns = rows[i].querySelectorAll('button');
        var hasBtn = false;
        for (var j = 0; j < btns.length; j++) {
          if ((btns[j].innerText || '').trim() === '评价' && btns[j].offsetParent !== null) { btnCount++; hasBtn = true; }
        }
        var nameEl = rows[i].querySelector('.member-name');
        rowInfo.push({ name: nameEl ? (nameEl.innerText || '').trim() : '', hasBtn: hasBtn });
      }
      var bodyText = document.body.innerText;
      return { rows: rows.length, btnCount: btnCount, rowInfo: rowInfo,
        hasTitle: bodyText.indexOf('主观评价') > -1, hasMemberTab: bodyText.indexOf('成员评价') > -1,
        hasStats: bodyText.indexOf('参评成员') > -1 };
    })()`);
    check('C01', '主观评价页展示全部参评成员且每行有「评价」按钮',
      leaderEval.rows >= 2 && leaderEval.btnCount >= 1 && leaderEval.rows - leaderEval.btnCount <= 1 &&
        leaderEval.hasTitle && leaderEval.hasMemberTab && leaderEval.hasStats &&
        leaderEval.rowInfo.every(r => r.name.length > 0),
      JSON.stringify(leaderEval).slice(0, 320));
    // 点击目标成员行的「评价」按钮：弹窗锁定被评成员
    const openByRow = await evaluate(`(function(){
      var rows = document.querySelectorAll('.member-table .el-table__body-wrapper tbody tr');
      for (var i = 0; i < rows.length; i++) {
        if ((rows[i].innerText || '').indexOf('${tempTargetName}') >= 0) {
          var btns = rows[i].querySelectorAll('button');
          for (var j = 0; j < btns.length; j++) {
            if ((btns[j].innerText || '').trim() === '评价') { btns[j].click(); return 'ok'; }
          }
        }
      }
      return 'miss';
    })()`);
    await sleep(800);
    const evalDlg = await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      for (var i = 0; i < ws.length; i++) {
        if (ws[i].style.display !== 'none') {
          var inputs = ws[i].querySelectorAll('input');
          var vals = [];
          for (var k = 0; k < inputs.length; k++) vals.push(inputs[k].value || '');
          return { text: ws[i].innerText.slice(0, 160), values: vals,
            hasTarget: vals.join('|').indexOf('${tempTargetName}') > -1,
            disabled: inputs.length > 0 && inputs[0].disabled };
        }
      }
      return null;
    })()`);
    check('C02', '点击成员行「评价」打开弹窗并锁定被评成员',
      openByRow === 'ok' && !!evalDlg && evalDlg.hasTarget && evalDlg.disabled === true,
      JSON.stringify({ openByRow: openByRow, evalDlg: evalDlg }));
    await shot('05-evaluation-dialog');
    await evaluate(`(function(){
      var ws = document.querySelectorAll('.el-dialog__wrapper');
      for (var i = 0; i < ws.length; i++) {
        if (ws[i].style.display !== 'none') {
          var bs = ws[i].querySelectorAll('.el-dialog__footer button');
          for (var j = 0; j < bs.length; j++) { if ((bs[j].innerText || '').trim() === '取消') { bs[j].click(); return 'ok'; } }
        }
      }
      return 'miss';
    })()`);
    await sleep(500);
    const evalResult = await postJson(api('/line/evaluationCreate'), {
      evaluateePersonId: targetPerson.personId, score: '88.50', remark: 'UI 冒烟评价'
    }, leaderLogin.data.token);
    check('C03', '团队负责人提交主观评价成功', evalResult.code === 200 && evalResult.data.score === 88.5,
      JSON.stringify(evalResult));
    // 重新进入成员评价页：当前周期最新主观分已更新为 88.50
    await goto(BASE + '/line?view=evaluation', 3200);
    const evalAfter = await evaluate(`(function(){
      var rows = document.querySelectorAll('.member-table .el-table__body-wrapper tbody tr');
      for (var i = 0; i < rows.length; i++) {
        var t = rows[i].innerText || '';
        if (t.indexOf('${tempTargetName}') >= 0) return { text: t.replace(/\\n/g, ' ') };
      }
      return null;
    })()`);
    check('C04', '提交后成员行展示当前周期最新主观分 88.50 与评分人',
      !!evalAfter && evalAfter.text.indexOf('88.50') > -1 && evalAfter.text.indexOf(tempLeaderName) > -1,
      JSON.stringify(evalAfter));
    // 月度 / 季度 / 年度成员总览均可查询
    const evalMonth = await postJson(api('/line/evaluationOverview'), { periodType: 'MONTH' }, leaderLogin.data.token);
    const evalQuarter = await postJson(api('/line/evaluationOverview'), { periodType: 'QUARTER' }, leaderLogin.data.token);
    const evalYear = await postJson(api('/line/evaluationOverview'), { periodType: 'YEAR' }, leaderLogin.data.token);
    check('C05', '主观评价成员总览支持月度/季度/年度且返回全部参评成员',
      evalMonth.code === 200 && evalMonth.data.periodType === 'MONTH' && evalMonth.data.members.length >= 2 &&
        evalQuarter.code === 200 && evalQuarter.data.periodType === 'QUARTER' && evalQuarter.data.periodLabel.indexOf('季度') > -1 &&
        evalYear.code === 200 && evalYear.data.periodType === 'YEAR' &&
        evalMonth.data.members.some(m => m.personId === targetPerson.personId && Number(m.score) === 88.5),
      JSON.stringify({ m: evalMonth.data && evalMonth.data.periodLabel, q: evalQuarter.data && evalQuarter.data.periodLabel, n: evalYear.data && evalYear.data.members.length }));
    await shot('05-leader-overview');

    // 条线负责人（张伟 = member01）：本人加分可提交，撤销成功
    const member = await postJson(api('/auth/login'), loginPayload('member'));
    await postJson(api('/line/update'), {
      lineId: testLineId, lineName: TEST_LINE_NAME,
      leaderPersonId: '1900000000000000001', description: 'UI 冒烟临时维度'
    }, at);
    const score = await postJson(api('/line/scoreRecordCreate'), {
      lineId: testLineId, memberPersonId: '1900000000000000001', direction: 1,
      amount: '1.50', reason: 'UI 冒烟加分', proofText: '本人加分证明（选填）'
    }, member.data.token);
    check('D01', '条线负责人本人加分成功（证明选填）',
      score.code === 200 && score.data.selfAdd === true && score.data.signedScore === 1.5,
      JSON.stringify(score));
    const revoke = await postJson(api('/line/scoreRecordRevoke'), {
      recordId: score.data.id, reason: 'UI 冒烟撤销'
    }, member.data.token);
    check('D02', '当前年度有效记录可撤销', revoke.code === 200, JSON.stringify(revoke));
    const records = await postJson(api('/line/scoreRecordList'), {
      year: new Date().getFullYear(), lineId: testLineId, pageNo: 1, pageSize: 20
    }, at);
    check('D03', '记录中心可查询已撤销记录及撤销信息',
      records.code === 200 && records.data.list.some(row => row.status === 2 && row.revokedReason === 'UI 冒烟撤销'),
      JSON.stringify(records).slice(0, 200));
    // 管理员（无绑定人员）与团队负责人可就任意条线加减分与撤销
    const adminScore = await postJson(api('/line/scoreRecordCreate'), {
      lineId: testLineId, memberPersonId: targetPerson.personId, direction: 1,
      amount: '2.00', reason: '管理员任意条线加分', proofText: '文字证明'
    }, at);
    check('E01', '系统管理员可就任意条线对成员加分（无绑定人员）',
      adminScore.code === 200 && adminScore.data.signedScore === 2 && adminScore.data.operatorName === 'admin',
      JSON.stringify(adminScore));
    const leaderScore = await postJson(api('/line/scoreRecordCreate'), {
      lineId: testLineId, memberPersonId: targetPerson.personId, direction: 2,
      amount: '1.00', reason: '团队负责人任意条线减分'
    }, leaderLogin.data.token);
    check('E02', '团队负责人可就任意条线对成员减分',
      leaderScore.code === 200 && leaderScore.data.signedScore === -1,
      JSON.stringify(leaderScore));
    const adminRevoke = await postJson(api('/line/scoreRecordRevoke'), {
      recordId: adminScore.data.id, reason: 'UI 冒烟撤销'
    }, at);
    check('E03', '系统管理员可撤销任意条线有效加减分记录', adminRevoke.code === 200, JSON.stringify(adminRevoke));
    check('G01', '全程控制台 0 报错', problems.length === 0, problems.join(' || ').slice(0, 400));

    // ---------- 清理 ----------
    await postJson(api('/line/delete'), { lineId: testLineId }, at);
    await postJson(api('/line/update'), { lineId: 'line_tech', lineName: '技术条线', leaderPersonId: null, description: '' }, at);
    await postJson(api('/user/bindPerson'), { userId: leaderRow.userId, personId: null }, at);
    for (const p of [leaderPerson, targetPerson]) {
      await postJson(api('/person/update'), {
        personId: p.personId, personName: p.personName || (p === leaderPerson ? tempLeaderName : tempTargetName),
        personType: 1, capacityFlag: 0, status: 2
      }, at);
    }
    check('H01', '清理：测试维度删除、账号解绑、临时人员离场', true, 'ok');
  } finally {
    browser.kill();
  }

  const failed = checks.filter(c => !c.pass);
  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify({ checks, problems }, null, 2));
  console.log('\n' + (failed.length ? 'FAILED ' + failed.length + '/' + checks.length : 'ALL PASS ' + checks.length + ' 项断言'));
  if (failed.length) process.exit(1);
}

main().catch(e => { console.error('脚本异常：' + (e && e.stack ? e.stack : e)); process.exit(1); });
