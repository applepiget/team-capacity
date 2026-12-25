# UI 设计稿目录

> 本目录存放 **S4 界面化** 的静态交付物：点击即开的 HTML 设计稿（编码前的评审基线）。
> 视觉规则来自 `.ai/specs/ui.md`，页面结构来自模块设计方案的「界面规格」一节。

## 1. 它是什么

| 项 | 说明 |
|---|---|
| 形态 | 单文件 HTML，CSS 内联，无外链、无构建、无后端依赖，双击浏览器直接打开 |
| 性质 | **静态设计稿**：只表达结构与状态，不接真实接口、不写业务逻辑 |
| 用途 | ① 编码前评审确认；② 前端实现的视觉对照；③ 测试用例中「界面预期」的依据 |
| 不是 | 不是原型工具文件、不是可交付产品、不是组件库 |

## 2. 命名与版本

```text
docs/design/ui/<模块>-UI设计稿.html      如：M-01-人员档案-UI设计稿.html
docs/design/ui/_template.html            空白稿骨架（复制后改）
```

- 一模块一稿；多页面用区块分区（`<section>` + 锚点），不拆多个文件。
- 版本写在页面顶部 `.doc-meta`：`v0.x` 评审中、`v1.0` 随方案定稿冻结。
- 方案升版导致界面变化时，同版本号一起升，并在 `.doc-meta` 注明关联方案版本。

## 3. 必须覆盖的内容

1. **页面清单**：本稿覆盖哪些页面/区块，路由、可见角色、数据来源接口。
2. **默认态**：真实字段名（与 api-contract 一致）+ 业务示例数据，禁止 lorem。
3. **四态**：空、错误、加载、无权限——各一版，缺一不合格。
4. **关键弹窗/抽屉**：含校验错误态与提交中态。
5. **字段落点**：每个接口字段能看到「展示 / 可编辑 / 隐藏」的结论（可用标注说明）。
6. **组件映射**：关键区域标注对应 element-ui 组件（如 `el-table`、`el-dialog`）。
7. **验收勾选**：稿末列 `ui.md` §16 的自查项，勾选后作为评审依据。

## 4. 取值纪律

- 颜色、字号、行高、间距、圆角、阴影只取 `ui.md` 的 token；模板顶部 `:root` 已内置一份，**改值只改这一处**。
- 禁止出现 token 之外的数值（如 `13px`、`#333`、`18px` 圆角）。
- 主色已定稿（`.ai/memory/decisions.md` Q-008，2026-12-07）：`#D21F3E / #B01A34 / #8E152A`，来自 `ui.md` §2。稿中 `:root`、`tokens.css`、`element-theme.css` 三处取值一致，**不再是待确认项**；后续改主色只能走 `ui.md` 版本号，不允许在业务样式里写死红值。

## 5. 使用流程

```text
S3 契约冻结
   ↓
复制 _template.html → <模块>-UI设计稿.html
   ↓
填页面清单 / 字段落点 / 四态 → 自检（ui.md §16）
   ↓
评审（产品看覆盖、设计看一致性、前端看可实现性、测试看可预期性）
   ↓
定稿 v1.0 → 进入 S5/S6 编码；页面实现与稿不一致时，先改稿或说明偏差理由
```

## 6. 与其它文档的边界

| 文档 | 管什么 | 不管什么 |
|---|---|---|
| `ui.md` | 视觉语言：token、组件行为、状态、无障碍 | 具体页面长什么样 |
| 模块方案 §界面规格 | 信息要件：页面清单、字段落点、状态矩阵（文字） | 视觉呈现 |
| 本目录 HTML 稿 | 视觉呈现与可评审的具体页面 | 业务规则、接口定义 |
| 前端代码 | 真实交互与数据绑定 | 设计决策（须回写稿或方案） |

## 7. 当前已产出的稿

| 文件 | 模块 | 版本 | 覆盖页面 | 实现对照 |
|---|---|---|---|---|
| `M-05-身份与权限-UI设计稿.html` | M-05 | v1.1 | 登录页、框架骨架（三角色菜单）、模块占位页、无权限拦截、**账号管理（删除账号与角色清空）** | `views/login/Login.vue`、`views/Layout.vue`、`components/AppNav.vue`、`views/common/ModulePlaceholder.vue`、`views/account/AccountList.vue` |
| `M-01-人员档案-UI设计稿.html` | M-01 | v1.0 | 人员列表、新增·编辑弹窗、删除确认、引用受限引导 | `views/person/PersonList.vue`、`views/person/PersonFormDialog.vue` |
| `M-02-任务与参与人-UI设计稿.html` | M-02 | v1.2 | 任务列表（含编号列、文字链 hover）、任务详情、新建·编辑任务弹窗、调整工作量弹窗、状态流转下拉、**P1 版本交付**、**P1 里程碑提醒** | `views/task/TaskList.vue`、`TaskDetail.vue`、`TaskFormDialog.vue`、`WorkloadDialog.vue`、`DeliveryPage.vue`、`MilestonePage.vue`、`components/MemberSelector.vue` |
| `M-04-配置与日历-UI设计稿.html` | M-04 | v1.0 | 系统配置（参数表单 + 工作日历网格 + 三态点选）、校验与反馈、四态 | 待实现 `views/config/ConfigPage.vue`、`SettingForm.vue`、`CalendarGrid.vue` |
| `M-03-产能管理-UI设计稿.html` | M-03 | v1.1 | 产能总览（四数字卡 + 对比条 + 核算明细）、预警三档与无计产能人员、人员负载、**月度趋势（v1.1 由占位改为可实现设计）**、四态 | `views/capacity/CapacityPage.vue`、`CapacityCompareBar.vue`、`CapacityRangeBar.vue`、`PersonLoadPage.vue`、`TrendPage.vue` |
| `M-06-数据交换-UI设计稿.html` | M-06 | v1.0 | 任务工具栏入口（导入/导出）、导入弹窗五态（选文件·上传中·全成功·校验失败·文件级失败）、导出（无弹窗）、配置页备份区块、四态 | 待实现 `views/task/TaskImportDialog.vue`、改 `TaskList.vue`、改 `views/config/ConfigPage.vue`、`utils/download.js` |

三份已实现稿与当前前端实现是一一对照关系：页面结构、字段落点、弹窗档位（lg 800 / sm 480）、四态文案均一致。
若后续改代码，须同步改稿或在本表「实现对照」栏注明偏差理由。M-03 / M-04 两稿对应代码已于 2026-12-08 全部落地（`views/capacity/*`、`views/config/ConfigPage.vue`）；其中 M-03 第 4 节原为「P2 占位」，同日在落 `/capacity/trend` 前先补成可实现设计并升 v1.1 —— **先出稿、再写页**，占位稿不得直接开工。

> **M-06 稿的两处特殊**：① 它没有独立路由，是一段「工具栏 + 弹窗」，因此稿内以弹窗状态分区而非页面分区；② 弹窗宽度固定 640px（`el-dialog width="640px"`），比 M-02 的 lg(800) 窄，因为内容只有拖拽区与一张错误表——过宽会让「行号 / 列 / 原因」三列之间的空白显得没做完。

## 7.1 交付时序：稿与方案同批

**规约（2026-12-07 定）**：模块设计方案交付评审时，`ui/<模块>-UI设计稿.html` 必须**同时**存在并一并送审，不允许「方案先过关、稿后补」。

- 依据：`.ai/specs/solution-design.md` §4.4「四条纪律」第 2 条与 §10 门禁；`docs/design/00-总体设计方案.md` §1.1 交付时序、§10.1 S4 门禁、§10.2 DoD。
- 判据：方案里写「关联设计稿」，稿里写「关联方案」并标注方案版本；两者版本号在同一次提交里齐备。
- 为什么不能拆：稿是契约的验证手段。字段画不出→契约缺字段、四态画不全→规则没定清，这些问题要在**评方案**时暴露；晚一批就等于把返工挪到「已通过」之后。
- 已发生的实例：M-03 个人负载原定复用团队「缺口率」，画到表格上才暴露「89.4% 却标红」的矛盾，当场回改契约（`loadRatio` 取代 `ratio`），详见方案 §2.3 R-14。

## 8. 与前端样式的落地约定

设计稿里的 token 在代码侧有两处对应物，改稿时两边要一起改：

| 设计稿 | 代码 | 说明 |
|---|---|---|
| `:root` 中的主色 / 中性色 / 语义色 | `src/styles/tokens.css` | 全部变量的唯一来源，页面与组件只能引用变量 |
| 按钮 / 输入 / 表格 / 弹窗等组件外观 | `src/styles/element-theme.css` | 覆盖 element-ui 默认蓝色 `#409EFF` 与 Element 灰阶 |
| 页面级排版（`.page` / `.panel` / `.page-title`） | `src/styles/index.css` | 全局基础样式 |
| 稿中 `.rlabel` / `.rcontrol` 的 `line-height` | `element-theme.css` 的 `.el-form-item__label` / `__content` | 两侧都取 `--control-height`（32px），见下方对齐约定 |
| 稿中 `.cell-link` / `.cell-no` | `views/task/TaskList.vue` 的 `.task-link` / `.task-no` | 表格文字链 hover = 放大 1 档 + 加深，无边框无底色块（`ui.md` §7.3） |
| 稿中的图标 | `src/assets/icons/icons.json` + `components/AppIcon.vue` | 图标是受管资产，一份 json 生成 sprite 与总览页，见 §9 |
| 稿中统计卡的图标底（`.stat-icon`） | `views/person/PersonList.vue` 的 `.stat-icon` | 40×40 / `radius-md` / `primary-50` 底 / `primary-600` 图标 20px，见 §8.2 |

`main.js` 中的引入顺序不可调换：`tokens.css → element-theme.css → index.css`。
先有变量，再覆盖第三方默认值，最后才轮到项目自身的基础样式，否则覆盖会被反向覆盖回去。

### 8.1 表单标签与控件的对齐（`ui.md` §11.1）

单行控件的标签**行高必须等于控件高度**：稿中 `.rlabel` 与 `.rcontrol` 都是 `line-height: 32px`，
代码侧 `.el-form-item__label` 与 `.el-form-item__content` 都是 `line-height: var(--control-height)`。
高度相等即垂直居中，这是唯一做法。

两条禁止项，改稿和改代码时都适用：

- 不得让标签沿用正文行高（`--lh-body` 22px）配 32px 控件——会让标签比控件中心高约 5px，是表单最常见的错位来源。
- 不得用 `padding-top` / `margin-top` 去凑对齐——换个控件高度就再次错位，且无法在验收中复现。
  早期稿子里曾用 `padding-top: 5px` 补差，已全部清除，勿再引入。

textarea、多选面板等**多行控件**相反，标签顶对齐，与控件第一行文字基线对齐。

### 8.2 统计卡与面板的对齐（`ui.md` §7.4）

列表页顶部的统计条必须与下方面板**左右边界完全重合**。稿中写法与代码一致：

```css
.stat-row  { display: flex; gap: var(--space-4); margin-bottom: var(--space-4); }
.stat-item { display: flex; flex: 1 1 0; align-items: center; gap: var(--space-4); min-width: 0; }
```

- 两者都是 `.page`（`padding: 24px`）的直接子元素，`.stat-row` 撑满内容区、`.panel` 也是 100%，边界天然重合——**不需要负 margin 去凑对齐**。
- 禁止给 `.stat-item` 写 `flex: 0 0 200px` 这类固定宽：三卡总宽被钉死在 632px，1280 下右侧会空出 360px，与面板右边界完全对不上，窗口越宽差越多。
- 卡片内加图标时统一用 40×40 图标底（`radius-md` + `primary-50` 底 + `primary-600` 图标 20px），三张卡图标**同色**——颜色不承载语义，区分交给图形本身。

## 9. 图标库（`icons.html`）

`icons.html` 也是本目录的单文件页面，但不是模块设计稿——它是**图标的总览与取用页**，由脚本生成，不要手改。

| 项 | 说明 |
|---|---|
| 数据源 | `frontend/team-capacity/src/assets/icons/icons.json`（48 个 / 7 组 / 24 网格，`stroke-width: 1.5`） |
| 生成 | `node scripts/gen-icons.js` → 本页 + `src/assets/icons/sprite.svg` |
| 校验 | `node scripts/gen-icons.js --check`（产物与 json 不同步则退出码 1） |
| 怎么用 | 点卡片复制 `<app-icon name="task" />`；点卡片右上角 `svg` 复制可直接粘贴的 inline SVG |
| 规范 | `.ai/specs/ui.md` §14.2：三档尺寸、颜色跟随 `color`、无障碍写法、与 element 图标的边界 |

**为什么设计稿不直接引用 sprite**：本目录所有稿子都是「双击即开、无外链」的单文件。外部 `<use href="sprite.svg#i-task">` 在 `file://` 下会被浏览器按跨域拦掉，图标全变成空白。所以稿子里要么粘贴 inline SVG（推荐，无依赖），要么把 sprite 内联进 `<head>`。`icons.html` 自己用的是内联 sprite，可以照着复制那一段。

画稿时不要自己画图标，也不要用 emoji 或 `×`、`→` 之类的字符凑。缺哪个图标就去 `icons.json` 加——加完顺手重跑脚本，总览页会一起更新。

