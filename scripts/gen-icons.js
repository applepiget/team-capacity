#!/usr/bin/env node
/**
 * 图标库构建：从唯一数据源 icons.json 生成两份产物。
 *
 *   源      frontend/team-capacity/src/assets/icons/icons.json
 *   产物 1  frontend/team-capacity/src/assets/icons/sprite.svg   symbol sprite（非 Vue 场景 / 静态页引用）
 *   产物 2  docs/design/ui/icons.html                            设计端总览页（自包含，双击即开，可搜可复制）
 *
 * 为什么用脚本生成而不是手写三遍：图标一改，三处必漂移。这里只有 json 能改。
 *
 * 用法：
 *   node scripts/gen-icons.js           生成
 *   node scripts/gen-icons.js --check   只校验产物是否与 json 同步（不一致退出码 1，用于回归）
 */

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const SOURCE = path.join(ROOT, 'frontend/team-capacity/src/assets/icons/icons.json');
const SPRITE = path.join(ROOT, 'frontend/team-capacity/src/assets/icons/sprite.svg');
const PREVIEW = path.join(ROOT, 'docs/design/ui/icons.html');

const data = JSON.parse(fs.readFileSync(SOURCE, 'utf8'));
const grid = data.grid;
const stroke = data.strokeWidth;
const names = Object.keys(data.icons);

function svgOpenAttrs() {
  return (
    "viewBox='0 0 " + grid + ' ' + grid +
    "' fill='none' stroke='currentColor' stroke-width='" + stroke +
    "' stroke-linecap='round' stroke-linejoin='round'"
  );
}

function buildSprite() {
  const lines = [
    '<!-- 由 scripts/gen-icons.js 从 icons.json 生成，不要手改；改图标请改 icons.json 后重跑脚本 -->',
    "<svg xmlns='http://www.w3.org/2000/svg' style='display:none' aria-hidden='true'>"
  ];
  names.forEach(name => {
    lines.push(
      "  <symbol id='i-" + name + "' " + svgOpenAttrs() + '>' + data.icons[name].body + '</symbol>'
    );
  });
  lines.push('</svg>', '');
  return lines.join('\n');
}

function buildPreview() {
  const counts = {};
  data.groups.forEach(g => {
    counts[g.key] = names.filter(n => data.icons[n].group === g.key).length;
  });

  const sections = data.groups
    .map(group => {
      const cards = names
        .filter(n => data.icons[n].group === group.key)
        .map(n => {
          const icon = data.icons[n];
          const search = (n + ' ' + icon.label + ' ' + (icon.tags || '')).toLowerCase();
          return (
            '        <div class="card" role="button" tabindex="0" data-name="' + n +
            '" data-search="' + search.replace(/"/g, '&quot;') + '">\n' +
            '          <span class="art"><svg><use href="#i-' + n + '"></use></svg></span>\n' +
            '          <span class="name">' + n + '</span>\n' +
            '          <span class="label">' + icon.label + '</span>\n' +
            '          <span class="svg-btn" role="button" tabindex="0" title="复制 inline SVG 片段">svg</span>\n' +
            '        </div>'
          );
        })
        .join('\n');
      return (
        '      <section class="group" data-group="' + group.key + '">\n' +
        '        <h2>' + group.title +
        ' <span class="note">' + group.note + '</span>' +
        ' <span class="count">' + counts[group.key] + '</span></h2>\n' +
        '        <div class="grid">\n' + cards + '\n        </div>\n' +
        '      </section>'
      );
    })
    .join('\n');

  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>图标库 · 团队开发任务与产能管理系统</title>
<!--
  本文件由 scripts/gen-icons.js 生成，不要手改。
  改图标：编辑 src/assets/icons/icons.json → node scripts/gen-icons.js
-->
<style>
  :root {
    --c-primary-50: #FEF3F5;  --c-primary-100: #FCE4E8; --c-primary-600: #B01A34;
    --c-neutral-0: #FFFFFF;   --c-neutral-25: #FAFAFB;  --c-neutral-50: #F7F8FA;
    --c-neutral-100: #F1F3F5; --c-neutral-200: #E5E7EB; --c-neutral-300: #D1D5DB;
    --c-neutral-400: #9CA3AF; --c-neutral-500: #6B7280; --c-neutral-600: #4B5563;
    --c-neutral-700: #374151; --c-neutral-900: #111827;
    --c-success: #15803D; --c-warning: #B45309; --c-danger: #B42318; --c-info: #1D4ED8;
    --font: "Inter", -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif;
    --mono: "Roboto Mono", ui-monospace, Consolas, monospace;
    --preview-size: 24px;
    --preview-color: #374151;
  }
  * { box-sizing: border-box; }
  body {
    margin: 0; padding: 0 0 80px;
    font-family: var(--font); font-size: 14px; line-height: 22px;
    color: var(--c-neutral-700); background: var(--c-neutral-25);
  }

  /* ---------- 顶部工具条：搜索 + 尺寸 + 颜色 ---------- */
  .bar {
    position: sticky; top: 0; z-index: 10;
    display: flex; flex-wrap: wrap; gap: 12px 16px; align-items: center; justify-content: space-between;
    padding: 12px 24px; background: rgba(255,255,255,.94);
    border-bottom: 1px solid var(--c-neutral-200); backdrop-filter: blur(6px);
  }
  .bar-main { display: flex; align-items: baseline; gap: 10px; }
  h1 { margin: 0; font-size: 20px; line-height: 28px; color: var(--c-neutral-900); }
  .meta { font-size: 12px; color: var(--c-neutral-500); font-family: var(--mono); }
  .bar-tools { display: flex; align-items: center; gap: 12px; }
  .q {
    width: 300px; height: 32px; padding: 0 10px;
    font-family: inherit; font-size: 13px; color: var(--c-neutral-900);
    background: var(--c-neutral-50); border: 1px solid var(--c-neutral-200); border-radius: 6px;
  }
  .q:focus { outline: none; border-color: var(--c-primary-600); box-shadow: 0 0 0 3px rgba(210,31,62,.16); }
  .seg { display: inline-flex; border: 1px solid var(--c-neutral-200); border-radius: 6px; overflow: hidden; }
  .seg button {
    min-width: 34px; height: 30px; padding: 0 8px;
    font-family: var(--mono); font-size: 12px; color: var(--c-neutral-600);
    background: var(--c-neutral-0); border: 0; border-right: 1px solid var(--c-neutral-200); cursor: pointer;
  }
  .seg button:last-child { border-right: 0; }
  .seg button:hover { background: var(--c-neutral-50); }
  .seg button.on { color: #fff; background: var(--c-primary-600); }
  .sw { width: 22px; height: 22px; padding: 0; border: 1px solid var(--c-neutral-300); border-radius: 50%; cursor: pointer; }
  .sw.on { box-shadow: 0 0 0 2px #fff, 0 0 0 4px var(--c-neutral-400); }

  /* ---------- 分组 ---------- */
  main { padding: 8px 24px 0; }
  .group { margin-top: 24px; }
  .group h2 {
    display: flex; align-items: baseline; gap: 8px;
    margin: 0 0 12px; padding-bottom: 8px;
    font-size: 16px; line-height: 24px; color: var(--c-neutral-900);
    border-bottom: 1px solid var(--c-neutral-200);
  }
  .group .note { font-size: 12px; font-weight: 400; color: var(--c-neutral-500); }
  .group .count {
    margin-left: auto; padding: 0 6px;
    font-family: var(--mono); font-size: 12px; color: var(--c-neutral-500);
    background: var(--c-neutral-100); border-radius: 2px;
  }
  .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: 8px; }

  /* ---------- 卡片 ---------- */
  .card {
    position: relative; display: flex; flex-direction: column; align-items: center; gap: 2px;
    padding: 14px 8px 10px;
    background: var(--c-neutral-0); border: 1px solid var(--c-neutral-200); border-radius: 8px;
    cursor: pointer; transition: border-color 120ms ease, background-color 120ms ease;
  }
  .card:hover, .card:focus { border-color: var(--c-primary-600); background: var(--c-primary-50); outline: none; }
  .card .art {
    display: flex; align-items: center; justify-content: center;
    width: 44px; height: 44px; color: var(--preview-color);
  }
  .card .art svg { width: var(--preview-size); height: var(--preview-size); display: block; }
  .card .name { font-family: var(--mono); font-size: 12px; color: var(--c-neutral-900); }
  .card .label { font-size: 12px; color: var(--c-neutral-500); }
  .card .svg-btn {
    position: absolute; top: 6px; right: 6px;
    padding: 1px 5px; font-family: var(--mono); font-size: 10px; line-height: 16px;
    color: var(--c-neutral-500); background: var(--c-neutral-0);
    border: 1px solid var(--c-neutral-200); border-radius: 4px;
    opacity: 0; transition: opacity 120ms ease;
  }
  .card:hover .svg-btn, .card:focus-within .svg-btn { opacity: 1; }
  .card .svg-btn:hover { color: var(--c-primary-600); border-color: var(--c-primary-600); }

  .empty { padding: 48px 0; text-align: center; color: var(--c-neutral-500); }

  /* ---------- 用法说明 ---------- */
  .usage { margin: 32px 24px 0; padding: 16px; background: var(--c-neutral-0); border: 1px solid var(--c-neutral-200); border-radius: 8px; }
  .usage h2 { margin: 0 0 8px; font-size: 14px; color: var(--c-neutral-900); }
  .usage p { margin: 0 0 8px; font-size: 13px; color: var(--c-neutral-600); }
  .usage pre {
    margin: 0 0 12px; padding: 10px 12px; overflow-x: auto;
    font-family: var(--mono); font-size: 12px; line-height: 20px; color: var(--c-neutral-700);
    background: var(--c-neutral-50); border: 1px solid var(--c-neutral-200); border-radius: 6px;
  }

  .toast {
    position: fixed; left: 50%; bottom: 32px; transform: translate(-50%, 8px);
    padding: 8px 16px; font-size: 13px; color: #fff;
    background: var(--c-neutral-900); border-radius: 6px;
    opacity: 0; pointer-events: none; transition: opacity 160ms ease, transform 160ms ease;
  }
  .toast.on { opacity: 1; transform: translate(-50%, 0); }
</style>
</head>
<body>
  <!-- sprite 内联：预览页单文件自包含，file:// 直接打开也能显示 -->
  <svg xmlns="http://www.w3.org/2000/svg" style="display:none" aria-hidden="true">
${names.map(n => "    <symbol id='i-" + n + "' " + svgOpenAttrs() + '>' + data.icons[n].body + '</symbol>').join('\n')}
  </svg>

  <header class="bar">
    <div class="bar-main">
      <h1>图标库</h1>
      <span class="meta">v${data.version} · ${names.length} 个 · ${grid} 网格 · stroke ${stroke} · ${data.updatedAt}</span>
    </div>
    <div class="bar-tools">
      <input id="q" class="q" type="search" placeholder="搜索：名称 / 中文 / 关键词，如 任务、delete、箭头" autocomplete="off">
      <div class="seg" id="sizes" role="group" aria-label="预览尺寸">
        <button type="button" data-size="16">16</button>
        <button type="button" data-size="20">20</button>
        <button type="button" data-size="24" class="on">24</button>
        <button type="button" data-size="32">32</button>
      </div>
      <div class="seg" id="colors" role="group" aria-label="预览颜色" style="border:0">
        <button type="button" class="sw on" data-color="#374151" style="background:#374151" title="正文灰 neutral-700"></button>
        <button type="button" class="sw" data-color="#B01A34" style="background:#B01A34" title="主色 primary-600"></button>
        <button type="button" class="sw" data-color="#15803D" style="background:#15803D" title="成功 success"></button>
        <button type="button" class="sw" data-color="#B45309" style="background:#B45309" title="警告 warning"></button>
        <button type="button" class="sw" data-color="#B42318" style="background:#B42318" title="危险 danger"></button>
        <button type="button" class="sw" data-color="#1D4ED8" style="background:#1D4ED8" title="信息 info"></button>
      </div>
    </div>
  </header>

  <main>
${sections}
    <p class="empty" id="empty" hidden>没有匹配的图标，换个关键词试试</p>
  </main>

  <section class="usage">
    <h2>怎么用</h2>
    <p>Vue 里（<code>AppIcon</code> 已全局注册，不用 import）：</p>
    <pre>&lt;app-icon name="task" /&gt;                行内 16px，颜色继承文字
&lt;app-icon name="task" size="md" /&gt;      20px，导航用
&lt;app-icon name="alert" label="超期" /&gt;   有语义时给 label，读屏可念
&lt;app-icon name="spin" :spin="true" /&gt;   旋转，用于加载</pre>
    <p>HTML 设计稿里：点卡片复制 <code>&lt;app-icon … /&gt;</code>，点右上角 <code>svg</code> 复制可直接粘贴的 inline SVG（不依赖任何外部文件）。</p>
    <p>静态页/sprite 形态：引入 <code>src/assets/icons/sprite.svg</code> 后写 <code>&lt;svg width="16" height="16"&gt;&lt;use href="#i-task"&gt;&lt;/use&gt;&lt;/svg&gt;</code>。</p>
  </section>

  <div class="toast" id="toast" role="status" aria-live="polite"></div>

  <script>
    var ICONS = ${JSON.stringify({ grid: grid, strokeWidth: stroke, icons: data.icons })};

    var toastTimer = null;
    function toast(msg) {
      var el = document.getElementById('toast');
      el.textContent = msg;
      el.className = 'toast on';
      clearTimeout(toastTimer);
      toastTimer = setTimeout(function () { el.className = 'toast'; }, 1600);
    }

    function copyText(text) {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function () { toast('已复制'); }, legacyCopy.bind(null, text));
      } else {
        legacyCopy(text);
      }
    }
    /* file:// 或旧浏览器里 clipboard API 可能被拒，退化到选中 textarea 再 execCommand */
    function legacyCopy(text) {
      var ta = document.createElement('textarea');
      ta.value = text;
      ta.style.position = 'fixed';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
      ta.select();
      try {
        document.execCommand('copy');
        toast('已复制');
      } catch (e) {
        toast('复制失败，请手动选择');
      }
      document.body.removeChild(ta);
    }

    function snippet(name) {
      var i = ICONS.icons[name];
      return "<svg width='16' height='16' viewBox='0 0 " + ICONS.grid + ' ' + ICONS.grid +
        "' fill='none' stroke='currentColor' stroke-width='" + ICONS.strokeWidth +
        "' stroke-linecap='round' stroke-linejoin='round' aria-hidden='true'>" + i.body + '</svg>';
    }

    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.svg-btn');
      if (btn) {
        e.stopPropagation();
        copyText(snippet(btn.parentNode.getAttribute('data-name')));
        return;
      }
      var card = e.target.closest('.card');
      if (card) {
        copyText('<app-icon name="' + card.getAttribute('data-name') + '" />');
      }
    });

    document.addEventListener('keydown', function (e) {
      if (e.key !== 'Enter' && e.key !== ' ') return;
      var el = document.activeElement;
      if (!el || el.id === 'q' || el.tagName === 'INPUT') return;
      if (el.classList.contains('card') || el.classList.contains('svg-btn')) {
        e.preventDefault();
        el.click();
      }
    });

    /* 尺寸切换 */
    document.getElementById('sizes').addEventListener('click', function (e) {
      var b = e.target.closest('button');
      if (!b) return;
      [].forEach.call(this.querySelectorAll('button'), function (x) { x.classList.remove('on'); });
      b.classList.add('on');
      document.documentElement.style.setProperty('--preview-size', b.getAttribute('data-size') + 'px');
    });

    /* 颜色切换 */
    document.getElementById('colors').addEventListener('click', function (e) {
      var b = e.target.closest('button');
      if (!b) return;
      [].forEach.call(this.querySelectorAll('button'), function (x) { x.classList.remove('on'); });
      b.classList.add('on');
      document.documentElement.style.setProperty('--preview-color', b.getAttribute('data-color'));
    });

    /* 搜索：按名称 + 中文 + 关键词过滤，同时收起空分组 */
    document.getElementById('q').addEventListener('input', function () {
      var q = this.value.trim().toLowerCase();
      var hit = 0;
      [].forEach.call(document.querySelectorAll('.group'), function (group) {
        var shown = 0;
        [].forEach.call(group.querySelectorAll('.card'), function (card) {
          var ok = !q || card.getAttribute('data-search').indexOf(q) !== -1;
          card.hidden = !ok;
          if (ok) shown++;
        });
        group.hidden = shown === 0;
        hit += shown;
      });
      document.getElementById('empty').hidden = hit !== 0;
    });
  </script>
</body>
</html>
`;
}

function writeOrCheck(target, content, checkOnly) {
  const rel = path.relative(ROOT, target).replace(/\\/g, '/');
  if (checkOnly) {
    const current = fs.existsSync(target) ? fs.readFileSync(target, 'utf8') : null;
    const same = current === content;
    console.log((same ? 'OK   ' : 'DRIFT') + '  ' + rel);
    return same;
  }
  fs.writeFileSync(target, content, 'utf8');
  console.log('写入    ' + rel);
  return true;
}

const checkOnly = process.argv.includes('--check');
console.log('图标库：' + names.length + ' 个图标 / ' + data.groups.length + ' 组（源：' +
  path.relative(ROOT, SOURCE).replace(/\\/g, '/') + '）');

const okSprite = writeOrCheck(SPRITE, buildSprite(), checkOnly);
const okPreview = writeOrCheck(PREVIEW, buildPreview(), checkOnly);

if (checkOnly && !(okSprite && okPreview)) {
  console.error('\n产物与 icons.json 不同步，请执行 node scripts/gen-icons.js 重新生成');
  process.exit(1);
}
