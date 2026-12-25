# PC 端页面交互设计规范

> 主题色：中行红（Bank of China Red）｜ 基线：桌面优先（Desktop-first）｜ 无障碍：WCAG 2.2 AA

| 项目    | 内容                                          |
| ----- | ------------------------------------------- |
| 文档版本  | v1.5                                        |
| 适用范围  | 1280px 及以上桌面浏览器的 Web 系统（管理后台 / 业务系统 / 门户页面） |
| 设计基线  | 1440 × 900 设计稿，1280px 起最小可用，1920px 起增强      |
| 无障碍标准 | WCAG 2.2 Level AA（重点条款单列标注 AAA 建议）          |
| 技术落地  | CSS 自定义属性（Design Token）+ Tailwind CSS + 组件库 |
| 维护方式  | Token 变更走版本号，禁止在业务代码中写死色值/间距                |

---

## 目录

1. [设计原则](#1-设计原则)
2. [色彩系统](#2-色彩系统)
3. [字体系统](#3-字体系统)
4. [间距、圆角与阴影](#4-间距圆角与阴影)
5. [栅格与布局框架](#5-栅格与布局框架)
6. [断点与响应式策略](#6-断点与响应式策略)
7. [组件规范](#7-组件规范)
8. [状态与微交互](#8-状态与微交互)
9. [反馈与加载](#9-反馈与加载)
10. [导航与信息架构](#10-导航与信息架构)
11. [表单设计](#11-表单设计)
12. [数据表格与可视化](#12-数据表格与可视化)
13. [无障碍规范](#13-无障碍规范)
14. [文案与图标](#14-文案与图标)
15. [代码交付：Token 与组件示例](#15-代码交付token-与组件示例)
16. [设计验收清单](#16-设计验收清单)
17. [假设、风险与取舍](#17-假设风险与取舍)
18. [版本记录](#18-版本记录)

---

## 1. 设计原则

**1.1 品牌先行，克制表达**  
中行红是身份标识，不是装饰素材。红色只用在「品牌锚点（Logo 区、主标题强调）」「主操作（每屏 1 个主按钮）」「关键数据强调」三类位置，其余交给中性色。单页红色可见面积建议 ≤ 10%。

**1.2 信息密度服务于效率**  
PC 端用户的核心诉求是「一屏看到更多、少翻页」。默认 14px 正文 + 44px 表格行高，在 1440px 下保证 15~20 行数据可见；不为了"呼吸感"无谓拉大留白。

**1.3 状态可预期**  
任何可交互元素必须显式定义 6 态：默认 / 悬停 / 按下 / 聚焦 / 禁用 / 加载。任何异步动作必须有「进行中—成功—失败」三态反馈。

**1.4 不依赖颜色单一编码**  
颜色传达的信息（成功、失败、选中、涨跌）必须同时有图标、文案或形状作为第二编码。这是品牌红系统下的硬约束（原因见 [17.2](#172-主色与语义错误色同属红色系)）。

**1.5 键盘可达等同鼠标可达**  
所有功能必须可仅用键盘完成，焦点始终可见。不做"仅 hover 才出现"的关键操作。

---

## 2. 色彩系统

### 2.1 品牌主色定义

中行红标准色值为 **`#D21F3E`**（RGB 210, 31, 62）。以它为系统唯一主色，按"底 / 字 / 深"三档使用：

| 角色                 | 色值        | 用途                               | 白字对比度        | 白底文字对比       |
| ------------------ | --------- | -------------------------------- | ------------ | ------------ |
| 主色 `primary-500`   | `#D21F3E` | 主按钮底、导航选中底、Tab 指示条、Logo 配套、图表主系列 | 5.24:1 ✅ AA  | 5.24:1 ✅ AA  |
| 主色深 `primary-600`  | `#B01A34` | 按钮 hover、红色文字与链接、图标、选中态文字        | 6.90:1 ✅ AA  | 6.90:1 ✅ AA  |
| 主色更深 `primary-700` | `#8E152A` | 按钮 active、深色强调、深色底               | 9.17:1 ✅ AAA | 9.17:1 ✅ AAA |

**三条硬规则（由 5.24:1 这个数值推导）**：

1. `#D21F3E` 上**只能放白字**。黑字对比仅 4.0:1，`neutral-500` 灰字约 2.9:1，均不达标。
2. 承载 **≤ 16px 的红色文字**时用 `primary-600 (#B01A34)`，不要用 `#D21F3E`。5.24:1 只比 AA 线（4.5）高出 16%，在低亮屏、强光环境或不同面板色偏下容易跌破阈值；`#B01A34` 的 6.90:1 留有余量。
3. **hover 必须变深**（`500 → 600 → 700`），禁止提亮。禁止在 `#D21F3E` 底上放 12px 以下文字。

### 2.2 主色色阶（primary 50–900）

| Token         | 色值        | 典型用途                    |
| ------------- | --------- | ----------------------- |
| `primary-50`  | `#FEF3F5` | 页面浅色氛围底、选中行、Tag 背景      |
| `primary-100` | `#FCE4E8` | 表格选中行、次级按钮 hover 底、警告条底 |
| `primary-200` | `#F8C6CF` | 分隔强调线、进度条轨道、边框强调        |
| `primary-300` | `#F19AAB` | 图表浅色系列、禁用态主按钮边框         |
| `primary-400` | `#E75C77` | 图表系列色、悬停高亮描边            |
| `primary-500` | `#D21F3E` | **中行红主色**：主按钮、选中底、指示条   |
| `primary-600` | `#B01A34` | 按钮 hover、红色文字/链接、图标     |
| `primary-700` | `#8E152A` | 按钮 active、深色强调          |
| `primary-800` | `#6C1020` | 深色导航底、页脚                |
| `primary-900` | `#4A0B16` | 极深场景、深色模式主色（预留）         |

**主按钮状态映射（关键）**：默认 `500 (#D21F3E)` → hover `600 (#B01A34)` → active `700 (#8E152A)`。**不要**用更亮的色做 hover——`#D21F3E` 已是 5.24:1，任何提亮都会跌破 AA。

### 2.3 中性色（neutral）

| Token         | 色值        | 用途                               |
| ------------- | --------- | -------------------------------- |
| `neutral-0`   | `#FFFFFF` | 卡片、弹窗、内容区底                       |
| `neutral-25`  | `#FAFAFB` | 页面底（最浅）                          |
| `neutral-50`  | `#F7F8FA` | 表头底、页面底、分组底                      |
| `neutral-100` | `#F1F3F5` | 禁用按钮底、只读输入框底                     |
| `neutral-200` | `#E5E7EB` | 卡片边框、分割线、输入框边框                   |
| `neutral-300` | `#D1D5DB` | 输入框 hover 边框、禁用文字                |
| `neutral-400` | `#9CA3AF` | 占位符文字、图标弱化（**禁用作正文**，对比度 2.54:1） |
| `neutral-500` | `#6B7280` | 次要文字、辅助说明（白底 4.83:1 ✅ AA）        |
| `neutral-600` | `#4B5563` | 次级正文                             |
| `neutral-700` | `#374151` | 正文（白底 10.3:1 ✅ AAA）              |
| `neutral-800` | `#1F2937` | 小标题                              |
| `neutral-900` | `#111827` | 大标题、关键数字                         |

**层级用法**：页面底 `neutral-25` → 内容卡片 `neutral-0` + `neutral-200` 边框 → 表头/分组底 `neutral-50`。靠**底色差 + 边框**分层，不靠阴影堆叠。

### 2.4 语义色

| 语义         | 主色（文字/图标） | 浅背景       | 边框        | 说明          |
| ---------- | --------- | --------- | --------- | ----------- |
| 成功 Success | `#15803D` | `#F0FDF4` | `#BBF7D0` | 完成、通过、已生效   |
| 警告 Warning | `#B45309` | `#FFFBEB` | `#FDE68A` | 待处理、有风险、需注意 |
| 危险 Danger  | `#B42318` | `#FEF3F2` | `#FECDCA` | 删除、失败、不可逆操作 |
| 信息 Info    | `#1D4ED8` | `#EFF6FF` | `#BFDBFE` | 提示、说明、引导    |

**危险色为什么不用纯 `#DC2626`**：中行红 `#D21F3E` 色相约 350°，常规错误红约 0~5°，色弱用户（红色盲/绿色盲）几乎无法区分。因此危险色刻意向橙色相偏移（`#B42318`，色相约 8°，名义差 18°），并强制搭配图标与文案。

> 坦白说 18° 的色相差对重度色觉障碍者仍不够。所以本规范把"三重编码"（图标 + 文案 + 浅底）设为**强制项**，而不是建议项——颜色只承担"第一眼定位"的作用，语义由图标和文字承担。

### 2.5 图表与数据色板

按使用顺序取用，前 3 位必须包含主色：

```
series-1 #D21F3E   中行红主色，最重要系列
series-2 #2563EB   蓝
series-3 #0E9384   青绿
series-4 #B45309   橙棕
series-5 #7C3AED   紫
series-6 #4B5563   灰（"其他"类）
```

**涨跌色（中国习惯，与欧美相反）**：

| 含义      | 色值        | 说明 |
| ------- | --------- | -- |
| 涨 / 正增长 | `#D92D20` | 红涨 |
| 跌 / 负增长 | `#039855` | 绿跌 |
| 持平      | `#6B7280` | 中性 |

**规则**：涨跌必须同时带 `+/-` 符号与箭头（▲▼），不允许仅用颜色。涨色 `#D92D20` 偏橙（色相 6°），品牌红 `#D21F3E` 偏洋红（350°），两者在人眼下接近——因此**图表中的涨跌绝不使用 primary 色阶**，且必须带符号，避免把"上涨"误读为"品牌强调"。

### 2.6 色彩使用配比

- **60-30-10**：60% 中性浅色底 / 30% 深中性文字与结构 / 10% 品牌红强调。
- 禁止：整屏红色背景、红色大面积渐变、红色文字加粗后作为长段落正文（> 3 行）。
- 禁止：用 `primary-100/200` 作为文字颜色（对比度不足）。
- 深色底（`primary-800` 以上或 `neutral-800` 以上）上的文字用 `#FFFFFF` 或 `rgba(255,255,255,.72)`，后者仅用于非关键辅助文字。

---

## 3. 字体系统

### 3.1 字体族

```css
--font-sans: "Inter", -apple-system, "PingFang SC", "Microsoft YaHei",
             "Source Han Sans SC", "Noto Sans SC", sans-serif;
--font-num: "Inter", "Roboto Mono", ui-monospace, monospace; /* 金额、编号、代码 */
```

- 中文字体最多两套（正文 + 数字/等宽），不引入第三套装饰字体。
- 数字列（金额、数量、比率）统一 `font-variant-numeric: tabular-nums`，保证纵向对齐。
- 字体栈必须包含系统兜底，禁止只声明 Web 字体导致首屏 FOUT 空白。

### 3.2 字号刻度（8px 基线，PC 端）

| Token     | 字号 / 行高 | 字重  | 用途             |
| --------- | ------- | --- | -------------- |
| `display` | 32 / 44 | 600 | 门户页主视觉标题（仅门户用） |
| `h1`      | 28 / 40 | 600 | 页面主标题（一页一个）    |
| `h2`      | 24 / 34 | 600 | 区块标题、弹窗标题      |
| `h3`      | 20 / 28 | 600 | 卡片标题           |
| `h4`      | 16 / 24 | 600 | 表单分组标题、表头强调    |
| `body-lg` | 16 / 26 | 400 | 门户正文、详情页阅读内容   |
| `body`    | 14 / 22 | 400 | **后台系统默认正文**   |
| `body-sm` | 13 / 20 | 400 | 表格内文字、辅助说明     |
| `caption` | 12 / 18 | 400 | 标签、时间戳、单位      |

**硬约束**：最小字号 12px，禁止 < 12px；正文行高不低于字号的 1.5 倍；同一页面标题层级不跳级（h1 → h2 → h3）。

### 3.3 字重

仅使用 `400`（正文）/ `500`（小标题、表头、按钮）/ `600`（大标题、关键数字）。中文避免 `700` 以上，Windows 下易出现糊边。

### 3.4 字距与段落

- 中文标题 `letter-spacing: 0`；西文大写标签 `letter-spacing: 0.02em`。
- 长文本最大行宽 `72ch`（约 640–720px），超过则分栏或缩窄容器。
- 段落间距 `16px`，段落首行不缩进。

---

## 4. 间距、圆角与阴影

### 4.1 间距刻度（4px 基础，8px 主导）

| Token      | 值  | 典型场景                    |
| ---------- | -- | ----------------------- |
| `space-1`  | 4  | 图标与文字间距、Tag 内边距         |
| `space-2`  | 8  | 按钮内左右最小间距、表单行内间隔        |
| `space-3`  | 12 | 输入框内边距、紧凑列表间隔           |
| `space-4`  | 16 | **组件内部标准间距**、卡片内边距（紧凑）  |
| `space-5`  | 20 | 表单字段纵向间距                |
| `space-6`  | 24 | **卡片内边距（标准）**、栅格 gutter |
| `space-8`  | 32 | 区块间距、内容区左右边距            |
| `space-10` | 40 | 大区块分隔                   |
| `space-12` | 48 | 页面顶部留白（非数据页）            |
| `space-16` | 64 | 门户页大分区留白                |

**规则**：禁止出现 `13px`、`17px`、`22px` 等非刻度值。若视觉上"差一点"，改刻度而非硬填。

### 4.2 圆角

| Token         | 值    | 用途                 |
| ------------- | ---- | ------------------ |
| `radius-xs`   | 2    | Tag、徽标             |
| `radius-sm`   | 4    | 输入框内小元素、复选框        |
| `radius-md`   | 6    | **按钮、输入框、下拉框**（默认） |
| `radius-lg`   | 8    | **卡片、弹窗、抽屉**       |
| `radius-xl`   | 12   | 门户页大卡片、图片容器        |
| `radius-full` | 9999 | 头像、圆点状态、胶囊标签       |

### 4.3 阴影（仅浮层与悬停，平铺内容不用阴影）

```css
--shadow-sm: 0 1px 2px rgba(17, 24, 39, 0.06);
--shadow-md: 0 4px 12px rgba(17, 24, 39, 0.08);      /* 卡片 hover、下拉 */
--shadow-lg: 0 8px 24px rgba(17, 24, 39, 0.12);      /* 弹窗、抽屉 */
--shadow-focus: 0 0 0 3px rgba(210, 31, 62, 0.16);   /* 焦点光晕 */
```

阴影颜色统一取 `neutral-900` 的低透明度，不用纯黑，避免灰底发脏。

---

## 5. 栅格与布局框架

### 5.1 栅格

| 属性     | 规则                                              |
| ------ | ----------------------------------------------- |
| 列数     | 12 列（内容区），24 列（数据密集的表单/仪表盘场景可局部使用）              |
| gutter | 24px（< 1440px 时 16px）                           |
| 页面左右边距 | ≥1920: 40px ｜ 1440–1919: 32px ｜ 1280–1439: 24px |
| 内容最大宽度 | 门户/文档类 1200px 居中；后台列表/仪表盘 100% 流式（不设上限）         |

**取舍说明**：后台系统不做固定最大宽度居中，因为数据表格在宽屏下应尽量展开列宽；门户与阅读类页面必须限宽，否则行长超过 72ch 影响可读性。

### 5.2 页面框架（标准三段式）

```
┌──────────────────────────────────────────────┐
│ Header 64px（Logo 区用 primary-600 或白底+红字） │
├──────────┬───────────────────────────────────┤
│ Sidebar  │  Breadcrumb 48px                  │
│ 240px    ├───────────────────────────────────┤
│ (收起64) │  Page Header（标题 + 主操作）      │
│          ├───────────────────────────────────┤
│          │  内容区 padding 24px              │
│          │                                   │
└──────────┴───────────────────────────────────┘
```

| 区域        | 尺寸                                  | 关键规则                                                            |
| --------- | ----------------------------------- | --------------------------------------------------------------- |
| 顶栏 Header | 高 64px（紧凑 56px），固定吸顶，`z-index: 100` | Logo 距左 24px；主色仅用于 Logo 与选中标识，顶栏底色建议白底 + 1px `neutral-200` 下边线  |
| 侧边导航      | 展开 240px / 收起 64px；支持一键折叠并记忆        | 选中项：`primary-50` 底 + `primary-600` 文字 + 左侧 3px `primary-600` 竖条 |
| 面包屑       | 高 48px，随内容滚动                        | 层级 > 1 才显示；末级为当前页、不可点击                                          |
| 页头        | 标题 20–24px + 描述 13px + 右侧主操作        | 主按钮位于页头右侧最外，每页仅 1 个                                             |
| 内容区       | padding 24px；卡片间距 16px              | 内容区独立滚动，顶栏与侧栏不动                                                 |

### 5.3 滚动规则

- 页面级滚动（body）尽量不用；后台系统采用「内容区独立滚动 + 顶栏侧栏固定」。
- 表格横向滚动条必须常驻可见（`overflow-x: auto` + 自定义细滚动条 8px）。
- 弹窗打开时锁定 body 滚动，关闭后恢复原滚动位置。
- 回到顶部按钮：内容高度 > 3 屏时出现，右下 `24px` 定位。

---

## 6. 断点与响应式策略

### 6.1 断点表

| 断点    | 视口宽度      | 布局行为                                                          |
| ----- | --------- | ------------------------------------------------------------- |
| `2xl` | ≥ 1920    | 内容区边距 40px；卡片栅格最多 4 列；表格展示全部列                                 |
| `xl`  | 1440–1919 | **设计基准**；边距 32px；卡片 3–4 列                                     |
| `lg`  | 1280–1439 | 边距 24px；卡片 3 列；侧栏默认收起为 64px                                   |
| `md`  | 1024–1279 | 降级模式：侧栏改为抽屉（点击汉堡展开）；筛选区折叠为「更多筛选」；表格次要列隐藏（保留主键 + 3 列），可通过列设置开启 |
| `sm`  | < 1024    | **不作为支持范围**，展示提示页：「请在 1280px 以上宽度的设备访问」，或提供只读简化视图             |

### 6.2 响应式实现原则

- PC 端以 `min-width` 媒体查询向上增强，不写 `max-width` 逐级覆盖。
- 卡片网格用 `grid-template-columns: repeat(auto-fit, minmax(280px, 1fr))`，免媒体查询自适应。
- 表格在 `md` 以下不横向压缩字号，而是**隐藏次要列 + 提供详情抽屉**。
- 断点变量：`--bp-lg: 1280px; --bp-xl: 1440px; --bp-2xl: 1920px`。

---

## 7. 组件规范

> 通用要求：所有组件必须有 `<component>-<size>-<state>` 的完整定义；所有可点击元素在 PC 上最小点击区域 **32 × 32px**（主按钮高 40px 以满足触屏笔电）。


### 7.1 按钮 Button

| 类型           | 默认                                                    | Hover                            | Active                                  | 用途                   |
| ------------ | ----------------------------------------------------- | -------------------------------- | --------------------------------------- | -------------------- |
| Primary      | 底 `primary-500 #D21F3E`，字 `#FFF`                      | 底 `primary-600 #B01A34`          | 底 `primary-700 #8E152A` + `scale(0.98)` | 页面主操作，每屏/每弹窗仅 1 个    |
| Secondary    | 白底，边框 `neutral-200`，字 `neutral-700`                   | 边框 `primary-600`，字 `primary-600` | 底 `primary-50`                          | 次要操作、取消              |
| Ghost / Text | 透明底，字 `primary-600`                                   | 底 `primary-50`                   | 底 `primary-100`                         | 表格行内操作、链接式按钮         |
| Danger       | 底 `#B42318`，字 `#FFF`                                  | 底 `#912018`                      | 底 `#7A1A14`                             | 删除、停用等不可逆操作          |
| Disabled     | 底 `neutral-100`，字 `neutral-400`，`cursor: not-allowed` | 不变                               | 不变                                      | 禁用；必须提供 `title` 说明原因 |

| 尺寸       | 高度   | 左右内边距 | 字号       | 图标            |
| -------- | ---- | ----- | -------- | ------------- |
| `lg`     | 40px | 20px  | 14px/500 | 16px，与文字间 8px |
| `md`（默认） | 32px | 16px  | 14px/500 | 16px，间距 6px   |
| `sm`     | 24px | 10px  | 12px/500 | 14px，间距 4px   |

**规则**：

- 按钮文案 2–6 个汉字，动词开头（"新建""导出""提交审批"），禁止"确定/取消"以外无宾语的模糊词。
- 同一视觉区域最多 1 个 Primary；多个同级操作降级为 Secondary 或收进「更多」。
- Loading 态：图标位换 16px 旋转环，文字改为"处理中…"，按钮宽度不变（避免布局跳动），并设 `disabled`。
- 图标按钮（纯图标）必须带 `aria-label` 与 Tooltip。
- **垂直居中用 flex，不用「`line-height` = 高度」**：按钮有 1px 上下边框，内容盒比行盒矮 2px，行高法会让文字按字体度量落位，汉字墨迹偏下 1px（实测「查询」「新增人员」上留白 7、下留白 6）。实现为 `display: inline-flex; align-items: center; justify-content: center; line-height: 1`，再给 `padding-bottom: 2px` 作光学补偿——中文字体 ascent 大于 descent，墨迹中心天生比 em 盒中心低约 0.8px，不补就会「看着偏下」。补偿量对 32 / 24 两档都适用。
- 换字体栈时要重核这条补偿：微软雅黑与苹方、思源的 descent 比例不同，偏差约 ±0.3px，超过可感知范围才调数值。
- **文字按钮（Ghost / Text）hover 只换底色**：底 `primary-50`、`radius-sm`，**不加边框、不位移、不放大、不改字色**；
  Danger 型文字按钮 hover 用 `danger-bg`。表格行内操作与「流转」这类纯文字入口必须观感一致。
- 文字按钮的 `border-color` 必须在**默认态与 hover 态各写一次 `transparent`**：通用 `.el-button:hover`
  会把边框染成 `primary-600`，只在默认态写 transparent 挡不住 hover（默认态权重更低），
  结果鼠标一上去就冒出 1px 红框——这是文字按钮最典型的"看起来像描边按钮"缺陷。
- 文字按钮的高度与内边距固定 24px / 左右 4px，可点区 ≥ 24px 高度；不因 hover 改变尺寸。

### 7.2 输入框 Input / 选择器

| 状态       | 边框                                 | 底色            | 说明                        |
| -------- | ---------------------------------- | ------------- | ------------------------- |
| 默认       | 1px `neutral-200`                  | `#FFF`        | 高 32px（大 40px）            |
| Hover    | 1px `neutral-300`                  | `#FFF`        | —                         |
| Focus    | 1px `primary-600` + `shadow-focus` | `#FFF`        | 不使用 outline 单色描边，用 3px 光晕 |
| Error    | 1px `#B42318`                      | `#FEF3F2`     | 下方 12px 处显示错误文案 + 图标      |
| Disabled | 1px `neutral-200`                  | `neutral-100` | 文字 `neutral-400`          |
| Readonly | 1px 虚线 `neutral-300`               | `neutral-50`  | 可复制不可编辑                   |

- 占位符 `neutral-400`，仅示例值，不承载唯一说明信息。
- **`height` 与 `line-height` 必须同时改**：element 默认 `line-height: 40px` 对应它 40px 高的输入框；本项目统一改成 32px 时若只改 `height`，单行文字会在 30px 内容盒里按 40px 行盒落位，表现为文字偏上或被裁。取 `line-height: calc(高度 - 2px)`（扣掉上下边框）。
- 前缀/后缀（单位"元""%"）置于框内右侧，`neutral-500`，不占输入区。
- 清空按钮：内容非空且 hover/focus 时出现，22px 圆形，`aria-label="清空"`。
- 下拉选择：面板最大高 320px，超出滚动；支持键盘 ↑↓ 移动、Enter 选中、Esc 关闭；选中项显示 `primary-600` 文字 + 右侧对勾。

### 7.3 表格 Table

| 属性      | 规范                                                                      |
| ------- | ----------------------------------------------------------------------- |
| 行高      | 默认 44px ／ 紧凑 36px ／ 宽松 56px（三档由密度切换器控制，默认记忆）                            |
| 表头      | 高 44px，底 `neutral-50`，字 13px/500 `neutral-600`，下边线 1px `neutral-200`，吸顶 |
| 行分隔     | 1px `neutral-200` 横线，不用斑马纹（数据密集时斑马纹反而干扰）                                |
| 行 Hover | 底 `neutral-50`                                                          |
| 行选中     | 底 `primary-50`，左侧 3px `primary-600` 竖条                                  |
| 数字列     | 右对齐 + `tabular-nums`；文本列左对齐；状态列居中                                       |
| 操作列     | 固定右侧，最多 3 个文字按钮，超出收进「⋯」下拉                                               |
| 空态      | 居中插画（120px）+ 一行说明 + 主操作按钮，禁用"暂无数据"四字草率处理                                |
| 加载态     | 骨架屏 5 行，行高与真实行一致，避免高度跳动                                                 |
| 排序      | 表头右侧 12px 双箭头，激活时 `primary-600` 实心；同一时间仅一列排序                            |
| 批量操作    | 选中 ≥1 行后，表头区浮出操作条（`primary-50` 底 + "已选 3 项" + 操作），不用弹窗                  |
| 分页      | 右下角，展示 `共 1,284 条`，页码最多 7 个 + 省略号，支持每页 20/50/100                        |

**表格内文字链（点击进入详情）**：

- 形态是**纯文字**：`primary-600`，无底色块、无边框、无下划线，`cursor: pointer`。
  表格行内已经有 hover 底色（§7.3 行 Hover），再叠按钮底色或描边会变成「脏块」。
- Hover 与 Focus 同表现：**字号放大 1 档（14px → 16px）+ 字色加深到 `primary-700`**。
- 放大只改 `font-size`，**不改 `line-height`**（锁 `--lh-body` 22px）：行高不变，表格行高才不会跟着抖。
  这里的 16px/22px 不适用「正文行高 ≥ 1.5 倍」——那是长文本段落条款，表格单行由单元格 padding 撑高。
- **不得用 `transform: scale()` 放大**：非整像素缩放会让文字发虚，且验收时无法按像素核对。
- 放大不得改变列宽：表格 `table-layout: fixed`，列宽由 colgroup 定死，内容超出交给省略号 + tooltip。
- 禁止给文字链加 `1px` 边框或圆角底色——需要「像按钮」时应改用 Ghost 按钮并切到操作列，而不是留在文本列里。

### 7.4 卡片 Card

- 白底、`radius-lg`、1px `neutral-200` 边框、`padding 24px`。
- Hover（仅可点击卡片）：`shadow-md` + `translateY(-1px)`，150ms。
- 结构：标题行（h3 + 右上操作）→ 内容 → 底部元信息（12px `neutral-500`）。
- 卡片内不再套卡片；需分组时用分割线或 `neutral-50` 分组底。

**数据卡片（stat card）**——列表页顶部统计条，`12 / 4 / 15` 这类单值卡：

- 三卡等分整行：`flex: 1 1 0` + `gap: 16px`，**左右边界与下方 `.panel` 严格对齐**。禁止写死 `flex: 0 0 200px` 这类固定宽——窗口一宽，卡片行与面板右边界就差出几百像素，横看立刻能发现。等分而非按内容定宽，是因为三张卡本就同级同权。
- 单卡结构：`图标底` + `数值` + `标签`，`display: flex; align-items: center; gap: 16px`。
  - 图标底 40×40、`radius-md`、`primary-50` 底、`primary-600` 图标 20px（§14.2「图标底」）；
  - 数值 `--text-h2` / 600 / `primary-600` / `tabular-nums`；标签 `--text-sm` / `neutral-500`，距数值 4px。
- 三卡图标**同色**：图标只回答"这张卡讲的是哪类数据"，区分职责由图形承担，颜色不承载语义（§1.4）。若为某一张发明一套语义色，等于凭空多一个"外援=蓝色"的民间约定。
- 着色面积仅 40×40×3，不占用 §1.1 的 10% 红色面积预算。
- 统计卡不可点击时不给 hover / 手型，避免暗示可下钻。

### 7.5 弹窗 Modal

| 档位     | 宽度          | 场景           |
| ------ | ----------- | ------------ |
| `sm`   | 480px       | 确认、单字段编辑     |
| `md`   | 640px       | 标准表单（≤ 6 字段） |
| `lg`   | 800px       | 复杂表单、详情查看    |
| `full` | 90vw × 85vh | 富文本编辑、大表格选择  |

- 遮罩 `rgba(17,24,39,0.45)`；弹窗 `radius-lg` + `shadow-lg`，垂直居中偏上（距顶 15vh）。
- 头/身/脚三段：头部标题 16px/600 + 右上关闭；底部按钮右对齐，顺序为「取消（Secondary）→ 主操作（Primary）」。
- 入场：`opacity 0→1` + `scale(0.96→1)`，200ms `cubic-bezier(0.4,0,0.2,1)`。
- 关闭方式：Esc、点遮罩、关闭按钮。**有未保存内容时点遮罩不关闭**，改为提示确认。
- 焦点管理：打开时焦点移入弹窗首个可聚焦元素，Tab 循环锁定在弹窗内，关闭后焦点回到触发元素。

### 7.6 抽屉 Drawer

- 右侧滑入，宽 480 / 640 / 800px；`transform: translateX(100%) → 0`，250ms。
- 用于「查看详情」「多步表单」「不打断当前列表上下文的编辑」。
- 必须有明确标题与关闭按钮；内容区独立滚动，头部与底部操作条固定。

### 7.7 消息提示

| 类型          | 位置           | 时长            | 用法                     |
| ----------- | ------------ | ------------- | ---------------------- |
| Toast（轻提示）  | 顶部居中，距顶 24px | 3s 自动消失，可手动关闭 | 操作成功/失败的即时反馈，单条最多 1 行  |
| Alert（页内横幅） | 内容区顶部通栏      | 常驻            | 需用户知晓的持续状态（如"当前为只读模式"） |
| 二次确认        | 弹窗 `sm`      | 常驻            | 删除、发布、覆盖等不可逆操作         |

- 危险操作二次确认：标题写清后果（"删除后不可恢复"），主按钮用 Danger 色并写具体动词（"确认删除"），禁止用"是/否"。
- 高风险操作（批量删除 > 100 条、清空数据）需输入指定文字确认（如输入"删除"）。

### 7.8 其他组件速查

| 组件          | 关键规范                                                                              |
| ----------- | --------------------------------------------------------------------------------- |
| Tab         | 高 40px，选中项 `primary-600` 文字 + 2px 底部指示条（`primary-600`），指示条随切换平滑位移 200ms           |
| 面包屑         | 13px `neutral-500`，分隔符 `/`，末级 `neutral-800` 且不可点                                  |
| 分页          | 当前页 `primary-600` 实心圆角方块 + 白字（hover 加深至 `primary-700`）；其余页码白底 + 1px `neutral-200` 描边 + `neutral-600` 文字；前后箭头与页码同一套方块外观，禁用态 `neutral-300`；hover 只变色不变尺寸                                    |
| Tooltip     | 深底 `neutral-800` + 白字 12px，最大宽 240px，延迟 300ms 出现，不可含交互元素                          |
| Badge / Tag | 高 20–22px，`radius-xs`，语义色浅底 + 深字组合（见 2.4），不用纯色饱和底压白字                              |
| 步骤条 Steps   | 当前步 `primary-600` 实心圆 + 连接线；已完成打勾；未开始 `neutral-300`                               |
| 上传 Upload   | 拖拽区虚线 `neutral-300` 边框，hover 转 `primary-600` 虚线 + `primary-50` 底；单文件 ≤ 20MB 需前置说明 |
| 日期选择        | 双月面板；今天描边；选中范围 `primary-50` 底色 + 首尾 `primary-600` 实心；快捷选项（近 7 天 / 本月）置于左栏         |
| 骨架屏         | 底色 `neutral-100`，微光扫过 1.2s 循环；骨架形状与真实内容结构一致                                       |
| 空态          | 插画 120–160px + 标题 14px/500 + 说明 13px + 主操作按钮，垂直居中                                 |

---

## 8. 状态与微交互

### 8.1 动效参数（统一契约）

| 场景              | 属性                                           | 时长        | 缓动                             |
| --------------- | -------------------------------------------- | --------- | ------------------------------ |
| 颜色/边框/阴影变化      | `background-color, border-color, box-shadow` | 150ms     | `ease-out`                     |
| 位移、缩放（卡片 hover） | `transform`                                  | 150–200ms | `cubic-bezier(0.4, 0, 0.2, 1)` |
| 弹窗/抽屉入场         | `opacity, transform`                         | 200–250ms | `cubic-bezier(0.4, 0, 0.2, 1)` |
| 展开/折叠（手风琴、树）    | `height, opacity`                            | 200ms     | `ease-in-out`                  |
| Tab 指示条位移       | `transform: translateX`                      | 200ms     | `cubic-bezier(0.4, 0, 0.2, 1)` |

**只动画 `transform` 与 `opacity`**（GPU 合成层），禁止动画 `width/height/top/left`。高度动画用 `grid-template-rows: 0fr → 1fr` 或 `max-height` 折中。

### 8.2 交互反馈映射

| 动作                | 反馈                                                  |
| ----------------- | --------------------------------------------------- |
| Hover 按钮          | 底色加深一档（见 7.1），不做缩放                                  |
| Hover 可点击卡片       | `shadow-md` + `translateY(-1px)`                    |
| Hover 图标按钮        | 背景 `primary-50` 圆形底显形                               |
| 按下（Active）        | `scale(0.98)`（按钮）/ `scale(0.96)`（图标按钮），100ms        |
| 聚焦（Focus-visible） | 2px `primary-600` 外描边 + 2px 偏移；深色底用 2px `#FFF` 描边   |
| 拖拽排序              | 拖起项 `scale(1.02)` + `shadow-lg` + 透明度 0.95，落位 200ms |
| 复制成功              | 图标由复制变对勾 1.5s 后还原 + Toast「已复制」                      |

**克制原则**：不做悬浮跳动、不做 3D 翻转、不做无限循环装饰动画；同屏同时运行的动效不超过 2 处。

### 8.3 减弱动效

```css
@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
    scroll-behavior: auto !important;
  }
}
```

---

## 9. 反馈与加载

**9.1 加载分级**

| 等待时长     | 策略                    |
| -------- | --------------------- |
| < 300ms  | 不显示任何加载态（避免闪烁）        |
| 300ms–2s | 局部骨架屏或按钮 loading      |
| > 2s     | 骨架屏 + 文案「正在加载，请稍候」    |
| > 10s    | 进度说明 + 可取消入口 + 后台执行提示 |

**9.2 三态反馈文案**

- 成功：动作 + 结果，如「已保存 3 条记录」；不用"操作成功"。
- 失败：原因 + 下一步，如「保存失败：文件超过 20MB，请压缩后重试」；必须给出可执行建议。
- 部分成功：「12 条成功，3 条失败」+ 「查看失败明细」链接。

**9.3 错误呈现位置**

字段级错误贴字段下方（12px，`#B42318` + 警告图标）；表单级错误置于表单顶部 Alert；系统级错误用结果页（含错误码 + 重试按钮 + 联系支持）。

---

## 10. 导航与信息架构

- 菜单层级不超过 **3 级**；超过说明信息架构需要重组。
- 侧栏一级菜单配 16px 图标 + 14px 文字；二级缩进 40px，13px 文字，无图标。
- 当前路径必须同时体现于：侧栏选中态、面包屑、页面标题。三处文案保持一致。
- 菜单项数量 > 12 时提供搜索/过滤框（侧栏顶部）。
- 常用入口可收藏至「我的常用」，最多 8 个。
- 全局搜索：顶栏居中或右侧，宽 320px，`Ctrl/⌘ + K` 唤起，支持键盘上下选择结果。

**键盘快捷键**（需在帮助面板列出）：

| 按键                  | 功能               |
| ------------------- | ---------------- |
| `Tab` / `Shift+Tab` | 焦点前移/后移          |
| `Esc`               | 关闭弹窗/抽屉/下拉；取消编辑态 |
| `Enter`             | 提交当前表单 / 激活按钮    |
| `Ctrl/Cmd + Enter`  | 提交多行文本域          |
| `Ctrl/Cmd + K`      | 唤起全局搜索           |
| `↑ ↓`               | 列表/菜单/下拉项移动      |
| `Space`             | 切换复选框/开关         |

---

## 11. 表单设计

**11.1 布局**

- 标签位置：顶部对齐（推荐，长表单与窄容器）或右侧右对齐（短表单、字段名等长场景）。**同一系统内统一一种**。
- 标签与控件的**垂直对齐**：单行控件（输入框、选择器、日期）的标签**行高必须等于控件高度**（32px；大号 40px），使标签文字与控件文字在同一水平中心线上。**标签行高不得沿用正文行高**（`--lh-body` 22px）——22px 对 32px 控件会让标签比控件中心高约 5px，是表单最常见的错位来源。
- 多行控件（textarea、多选面板、开关 + 说明文字）标签**顶对齐**，与控件第一行文字基线对齐。
- 对齐靠"高度相等"实现，**不得用 `padding-top` / `margin-top` 微调去凑**：换个控件高度就再次错位，且无法在验收中复现。
- 单列优先；字段 > 8 个时按业务分组，每组带 16px/600 分组标题 + 24px 上间距。
- 字段纵向间距 20px；同行业务（如"省/市/区"）可并排，用 12 列栅格按 4-4-4 分配。
- 表单宽度：单列最大 640px；超过则在 12 列中占 8 列，留白不用来拉长输入框。

**11.2 校验**

| 时机       | 规则                       |
| -------- | ------------------------ |
| 实时（输入中）  | 仅做「格式提示」（如密码强度），不报错      |
| 失焦（blur） | 校验该字段，报错                 |
| 提交       | 全量校验，滚动并聚焦到第一个错误字段       |
| 异步校验     | 输入停止 500ms 后触发，期间显示"校验中" |

- 必填标记：标签后 `*`（`#B42318`），并在表单顶部说明「* 为必填项」。
- 错误文案：说清"错在哪 + 怎么改"，不超过 30 字，不带句号。
- 校验通过：可显示 `#15803D` 对勾，但不做绿色边框全亮（干扰）。
- 离开有未保存改动的页面/弹窗必须拦截提示。

**11.3 按钮位置**

主操作在表单右下（弹窗内）或页头右侧（页内表单）；「取消」在左、「保存」在右；长表单底部操作条吸底。

---

## 12. 数据表格与可视化

**12.1 表格**

见 [7.3](#73-表格-table)。补充：

- 列宽策略：主键列（名称/编号）自适应最大 320px，数字列固定 100–140px，操作列固定 120–160px。
- 列过多（> 8 列）提供「列设置」抽屉，支持拖拽排序、显示/隐藏、恢复默认，配置按用户持久化。
- 数值必须带单位（元/万元/%），单位在表头标注，不在每个单元格重复。
- 长文本单元格单行省略 + Tooltip 展示全文；可点击进入详情。

**12.2 图表**

- 主色 `#D21F3E` 用于最重要的一条系列；同图系列不超过 6 条。
- 坐标轴文字 12px `neutral-500`，网格线 `neutral-200` 虚线，不画外框。
- 图例置于图表上方或右侧，可点击切换显隐。
- 空数据：显示"暂无数据"占位 + 说明，不留空白坐标系。
- 图表必须提供数据表视图（`aria-label` 或"查看数据"入口），满足无障碍与精确读数需求。
- 涨跌遵循红涨绿跌，见 [2.5](#25-图表与数据色板)。

---

## 13. 无障碍规范

**13.1 对比度（WCAG 2.2 AA）**

| 内容                         | 最低要求      | 本规范取值                                                     |
| -------------------------- | --------- | --------------------------------------------------------- |
| 正文（< 18.66px / < 14px 粗体）  | 4.5:1     | `neutral-700` on `#FFF` = 10.3:1                          |
| 大文本（≥ 24px / ≥ 18.66px 粗体） | 3:1       | —                                                         |
| 图标、UI 组件边界（输入框、复选框、按钮描边）   | 3:1       | 边框统一 `#9CA3AF`（2.5:1）+ 浅底/内阴影补至 3:1，**不使用 `neutral-200`** |
| 焦点指示                       | 3:1 相对相邻色 | `primary-600` 2px 描边 = 7.9:1                              |
| 禁用态                        | 豁免        | —                                                         |

> ⚠️ **实现注意**：`neutral-200 (#E5E7EB)` 对白底仅 1.28:1，**不可**作为唯一的输入框边界。输入框默认边框统一使用 `#9CA3AF`（2.5:1，配合 `neutral-50` 底或内阴影达 3:1），或在边框外加 1px 深色描边。视觉上略重，但这是 AA 的硬要求。

**13.2 键盘**

- 所有交互元素可 Tab 到达，顺序与视觉顺序一致（禁止正数 `tabindex`）。
- 焦点样式统一 `:focus-visible`，禁止 `outline: none` 而无替代。
- 页面提供「跳到主内容」链接（首个 Tab 位，视觉隐藏、聚焦时显示）。
- 弹窗/抽屉具备焦点陷阱与 Esc 关闭；关闭后焦点回到触发源。

**13.3 语义与 ARIA**

- 优先语义化标签：`<button>`、`<nav>`、`<main>`、`<table>`、`<label for>`。
- 图标按钮必须有 `aria-label`；装饰性图标 `aria-hidden="true"`。
- 表单错误用 `aria-invalid="true"` + `aria-describedby` 关联错误文案。
- 动态提示（Toast、异步结果）用 `role="status"` / `aria-live="polite"`；错误用 `aria-live="assertive"` 但需克制（避免打断）。
- 标题层级严格 h1 → h2 → h3，一页仅 1 个 h1。

**13.4 缩放与适配**

- 200% 缩放（约等同 1280 视口宽）下无内容截断、无横向滚动（表格区域除外）。
- 正文不设固定像素高容器，允许文本放大后撑开。
- 不禁止用户缩放（`user-scalable=no` 禁用）。

**13.5 不使用颜色单编码**

状态、选中、涨跌、错误必须叠加图标/文字/形状。示例：错误提示 = 红色边框 + 警告图标 + 文案；表格选中 = 红底 + 左侧竖条 + 复选框勾选。

---

## 14. 文案与图标

**14.1 文案**

- 按钮/菜单用动词短语：「新建项目」「导出报表」「提交审批」。
- 标题用名词短语，不加句号；说明文字可含句号，单句不超过 40 字。
- 数字与单位间不加空格（10 元 → 10 元 保留，金额千分位 `1,284.50`）。
- 中英文混排自动加空格（"导出 PDF 文件"）。
- 空态不用"暂无数据"，用「还没有创建任何报表」+ 行动指引。

**14.2 图标**

图标不是"边做边找图"，是一份受管资产。唯一数据源：

```text
frontend/team-capacity/src/assets/icons/icons.json   48 个 / 7 组 / 24 网格
frontend/team-capacity/src/assets/icons/sprite.svg   生成物（symbol sprite，静态页用）
docs/design/ui/icons.html                            生成物（设计端总览页，双击即开）
scripts/gen-icons.js                                 生成脚本（唯一入口）
```

**尺寸与线宽**

| 场景 | 尺寸 | Token |
|---|---|---|
| 行内文字旁、按钮内、表格操作、表单前后缀 | 16px | `--icon-sm` |
| 侧栏一级菜单、提示条 | 20px | `--icon-md` |
| 空态、强调块、模块占位页 | 24px | `--icon-lg` |

- 全部图标在 24×24 网格上绘制，`stroke-width: 1.5`，`linecap/linejoin: round`。
- 16px 渲染时视觉线宽约 1px，**这是刻意的**（与 Feather / Lucide 同一算法）。不要因为"看起来细"把 stroke 调到 2 以上——放大到 24px 会变成粗黑块。
- 只用三档尺寸。出现 14 / 18 / 22px 这类中间值时，改回三档之一，不要新增档位。

**颜色**

- 图标内不写任何色值，一律 `stroke="currentColor"`，颜色由父级 `color` 决定。
- 正文图标继承 `neutral-700`；强调图标（如菜单选中、表头操作）用 `primary-600`；语义图标用对应语义色（`success` / `warning` / `danger` / `info`）。
- 同一行内多个图标必须同色；图标颜色与相邻文字颜色差异超过一档时，说明用错了层级。

**用法**

- Vue：`<app-icon name="arrow-down" :size="16" />`（已全局注册，不需要 import）。`size` 接受 `16/20/24` 或 `sm/md/lg`。
- 装饰性图标默认 `aria-hidden="true" focusable="false"`；图标本身承载语义时传 `label`（如 `<app-icon name="alert" label="已超期" />`），渲染成 `role="img"`，读屏可念。
- 加载用 `<app-icon name="spin" :spin="true" />`，不要在页面里另写旋转 keyframes。
- HTML 设计稿：打开 `docs/design/ui/icons.html`，点卡片复制 `<app-icon … />`，点卡片右上角 `svg` 复制可直接粘贴的 inline SVG（不依赖任何外部文件，稿子仍是单文件）。
- 静态页 / 非 Vue 场景：引入 `sprite.svg` 后写 `<svg width="16" height="16"><use href="#i-task"></use></svg>`。
- **图标底（icon tile）**：需要"一整块图标"时（统计卡、模块入口），用 40×40 圆角方块承载：`radius-md` + `primary-50` 底 + `primary-600` 图标（20px）。同一组图标底必须同色，不得按卡片各配一色。
- 图标与文字间距 6–8px，实现统一取 8px（`--space-2`）；仅图标按钮必须配 Tooltip + `aria-label`。

**与 element-ui 图标的边界**

- **业务图标一律用本项目图标库，不用 `el-icon-*`。** 导航、操作、状态、空态都在此列。
- element 组件**内部**渲染的图标（分页箭头、`el-select` 下拉箭头、日期面板、`el-message` 状态图标）**不改**：它们由组件内部产出，要改只能覆盖 `.el-icon-*` 的字体内容，成本高且随版本升级失效。
- 代价是同一屏可能出现两套图标（如表格分页箭头与业务图标并排）。这是有意接受的取舍：内部图标改动收益低、破碎风险高。**新写的业务界面不得再引入 `el-icon-*`**，存量替换按下表推进。

| 位置 | 原 | 现 |
|---|---|---|
| 侧栏四个一级菜单 | `el-icon-service` / `el-icon-tickets` / `el-icon-menu` / `el-icon-setting` | `person` / `task` / `capacity` / `config` |
| 顶栏退出登录 | 无图标（当时无合适图标） | `logout` |
| 任务列表「流转」下拉箭头 | `el-icon-arrow-down` | **暂留**。换成 `chevron-down` 会改变文字按钮的排版高度，而当前环境无真实数据时列表为空、截不到该按钮，改完无法目视回归。待有数据的环境下次改动时一并替换，替换时同步核对按钮总高仍为 24px。 |

**新增图标的流程**

1. 编辑 `icons.json`：选组、写 `label`（中文名）与 `tags`（中英文关键词，供总览页搜索）；
2. `node scripts/gen-icons.js` 生成 `sprite.svg` 与 `icons.html`；
3. `node scripts/gen-icons.js --check` 校验产物与 json 同步（不同步退出码 1）；
4. 打开 `icons.html` 目视确认形状——画歪、重心偏、轮廓糊的图标在这一步拦掉，不要留给实现阶段。

**禁止做法**

- 用 emoji 当图标；用文字符号（`×`、`+`、`→`）冒充图标（表格内单字符关闭按钮除外）。
- 从网上随手抓 SVG 塞进 json：网格不一致、来源与授权不明、线宽混乱。
- 在多色底（主色按钮、深色提示条）上使用 `fill` 图标的实心版本——本项目图标全是线性空心，实心会与其余界面割裂。
- 用图标替代关键文字说明（§14.1）。图标只做加速识别，不承担唯一信息载体。


---

## 15. 代码交付：Token 与组件示例


### 15.1 CSS 变量（`tokens.css`）

```css
:root {
  /* 品牌主色：中行红 */
  --color-primary-50:  #FEF3F5;
  --color-primary-100: #FCE4E8;
  --color-primary-200: #F8C6CF;
  --color-primary-300: #F19AAB;
  --color-primary-400: #E75C77;
  --color-primary-500: #D21F3E;  /* 中行红，主色 */
  --color-primary-600: #B01A34;  /* hover / 红色文字 */
  --color-primary-700: #8E152A;  /* active */
  --color-primary-800: #6C1020;
  --color-primary-900: #4A0B16;

  /* 中性 */
  --color-neutral-0:   #FFFFFF;
  --color-neutral-25:  #FAFAFB;
  --color-neutral-50:  #F7F8FA;
  --color-neutral-100: #F1F3F5;
  --color-neutral-200: #E5E7EB;
  --color-neutral-300: #D1D5DB;
  --color-neutral-400: #9CA3AF;
  --color-neutral-500: #6B7280;
  --color-neutral-600: #4B5563;
  --color-neutral-700: #374151;
  --color-neutral-800: #1F2937;
  --color-neutral-900: #111827;

  /* 语义 */
  --color-success: #15803D;
  --color-success-bg: #F0FDF4;
  --color-warning: #B45309;
  --color-warning-bg: #FFFBEB;
  --color-danger: #B42318;
  --color-danger-bg: #FEF3F2;
  --color-info: #1D4ED8;
  --color-info-bg: #EFF6FF;

  /* 涨跌（中国习惯：红涨绿跌） */
  --color-up: #D92D20;
  --color-down: #039855;
  --color-flat: #6B7280;

  /* 字体 */
  --font-sans: "Inter", -apple-system, "PingFang SC", "Microsoft YaHei",
               "Source Han Sans SC", "Noto Sans SC", sans-serif;
  --font-num: "Inter", "Roboto Mono", ui-monospace, monospace;

  /* 字号 / 行高 */
  --text-caption: 12px;  --lh-caption: 18px;
  --text-body-sm: 13px;  --lh-body-sm: 20px;
  --text-body:    14px;  --lh-body:    22px;
  --text-body-lg: 16px;  --lh-body-lg: 26px;
  --text-h4: 16px;  --lh-h4: 24px;
  --text-h3: 20px;  --lh-h3: 28px;
  --text-h2: 24px;  --lh-h2: 34px;
  --text-h1: 28px;  --lh-h1: 40px;

  /* 间距 */
  --space-1: 4px;  --space-2: 8px;  --space-3: 12px;
  --space-4: 16px; --space-5: 20px; --space-6: 24px;
  --space-8: 32px; --space-10: 40px; --space-12: 48px; --space-16: 64px;

  /* 圆角 */
  --radius-xs: 2px; --radius-sm: 4px; --radius-md: 6px;
  --radius-lg: 8px; --radius-xl: 12px; --radius-full: 9999px;

  /* 阴影 */
  --shadow-sm: 0 1px 2px rgba(17, 24, 39, 0.06);
  --shadow-md: 0 4px 12px rgba(17, 24, 39, 0.08);
  --shadow-lg: 0 8px 24px rgba(17, 24, 39, 0.12);
  --shadow-focus: 0 0 0 3px rgba(210, 31, 62, 0.16);

  /* 布局 */
  --layout-header-h: 64px;
  --layout-sidebar-w: 240px;
  --layout-sidebar-collapsed-w: 64px;
  --layout-breadcrumb-h: 48px;
  --layout-content-padding: var(--space-6);

  /* 图标（§14.2：行内 16 / 导航 20 / 空态与强调 24） */
  --icon-sm: 16px;
  --icon-md: 20px;
  --icon-lg: 24px;

  /* 动效 */
  --ease-standard: cubic-bezier(0.4, 0, 0.2, 1);
  --duration-fast: 100ms;
  --duration-base: 150ms;
  --duration-slow: 250ms;
}
```

### 15.2 Tailwind 配置片段

```js
// tailwind.config.js
module.exports = {
  theme: {
    extend: {
      colors: {
        primary: {
          50: '#FEF3F5', 100: '#FCE4E8', 200: '#F8C6CF', 300: '#F19AAB',
          400: '#E75C77', 500: '#D21F3E', 600: '#B01A34', 700: '#8E152A',
          800: '#6C1020', 900: '#4A0B16',
          DEFAULT: '#D21F3E',
        },
        brand: '#D21F3E',
        success: { DEFAULT: '#15803D', bg: '#F0FDF4' },
        warning: { DEFAULT: '#B45309', bg: '#FFFBEB' },
        danger:  { DEFAULT: '#B42318', bg: '#FEF3F2' },
        info:    { DEFAULT: '#1D4ED8', bg: '#EFF6FF' },
        up: '#D92D20', down: '#039855', flat: '#6B7280',
      },
      fontFamily: {
        sans: ['Inter', '-apple-system', 'PingFang SC', 'Microsoft YaHei',
               'Source Han Sans SC', 'Noto Sans SC', 'sans-serif'],
      },
      spacing: { 1: '4px', 2: '8px', 3: '12px', 4: '16px', 5: '20px',
                 6: '24px', 8: '32px', 10: '40px', 12: '48px', 16: '64px' },
      borderRadius: { xs: '2px', sm: '4px', md: '6px', lg: '8px', xl: '12px' },
      boxShadow: {
        sm: '0 1px 2px rgba(17,24,39,.06)',
        md: '0 4px 12px rgba(17,24,39,.08)',
        lg: '0 8px 24px rgba(17,24,39,.12)',
        focus: '0 0 0 3px rgba(210,31,62,.16)',
      },
      screens: { md: '1024px', lg: '1280px', xl: '1440px', '2xl': '1920px' },
    },
  },
};
```

> 注意 `screens` 覆盖了 Tailwind 默认断点，采用 PC 端语义（md = 1024），避免误用移动端断点。

### 15.3 Button 组件（React + TS + Tailwind）

```tsx
import { clsx } from 'clsx';
import { Loader2 } from 'lucide-react';
import type { ButtonHTMLAttributes, ReactNode } from 'react';

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger';
type Size = 'sm' | 'md' | 'lg';

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant;
  size?: Size;
  loading?: boolean;
  icon?: ReactNode;
}

const base =
  'inline-flex items-center justify-center font-medium rounded-md ' +
  'transition-colors duration-150 ease-out ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-600 ' +
  'focus-visible:ring-offset-2 ' +
  'disabled:bg-neutral-100 disabled:text-neutral-400 disabled:cursor-not-allowed ' +
  'disabled:border-neutral-200 active:scale-[0.98]';

const variants: Record<Variant, string> = {
  // 默认 600 → hover 700 → active 800（避免高明度红压白字跌破 4.5:1）
  primary:
    'bg-primary-600 text-white hover:bg-primary-700 active:bg-primary-800 ' +
    'disabled:bg-neutral-100',
  secondary:
    'bg-white text-neutral-700 border border-neutral-300 ' +
    'hover:border-primary-600 hover:text-primary-600 ' +
    'active:bg-primary-50 active:text-primary-600 ' +
    'focus-visible:ring-offset-0',
  ghost:
    'bg-transparent text-primary-600 hover:bg-primary-50 active:bg-primary-100',
  danger:
    'bg-[#B42318] text-white hover:bg-[#912018] active:bg-[#7A1A14]',
};

const sizes: Record<Size, string> = {
  sm: 'h-6 px-2.5 text-xs gap-1',
  md: 'h-8 px-4 text-sm gap-1.5',
  lg: 'h-10 px-5 text-sm gap-2',
};

export function Button({
  variant = 'primary',
  size = 'md',
  loading = false,
  icon,
  children,
  disabled,
  className,
  ...rest
}: ButtonProps) {
  return (
    <button
      {...rest}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={clsx(base, variants[variant], sizes[size], className)}
    >
      {loading ? (
        <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
      ) : (
        icon
      )}
      {loading ? '处理中…' : children}
    </button>
  );
}
```

### 15.4 布局骨架（CSS Grid）

```css
.app-shell {
  display: grid;
  grid-template-columns: var(--layout-sidebar-w) 1fr;
  grid-template-rows: var(--layout-header-h) 1fr;
  grid-template-areas: 'header header' 'sidebar main';
  height: 100vh;
  background: var(--color-neutral-25);
  transition: grid-template-columns var(--duration-base) var(--ease-standard);
}
.app-shell[data-collapsed='true'] {
  grid-template-columns: var(--layout-sidebar-collapsed-w) 1fr;
}
.app-header {
  grid-area: header;
  border-bottom: 1px solid var(--color-neutral-200);
  background: var(--color-neutral-0);
  position: sticky; top: 0; z-index: 100;
}
.app-sidebar {
  grid-area: sidebar;
  border-right: 1px solid var(--color-neutral-200);
  background: var(--color-neutral-0);
  overflow-y: auto;
}
.app-main {
  grid-area: main;
  overflow-y: auto;
  padding: var(--layout-content-padding);
}

/* 侧栏选中态：浅底 + 主色字 + 左侧竖条（三重编码，不靠颜色单一传达） */
.nav-item[aria-current='page'] {
  background: var(--color-primary-50);
  color: var(--color-primary-600);
  font-weight: 500;
  box-shadow: inset 3px 0 0 var(--color-primary-600);
}
```

### 15.5 表格密度（三档）

```css
.table-row { height: 44px; }
.table--compact  .table-row { height: 36px; font-size: 13px; }
.table--comfortable .table-row { height: 56px; }

.table-th {
  height: 44px;
  background: var(--color-neutral-50);
  color: var(--color-neutral-600);
  font-size: 13px;
  font-weight: 500;
  position: sticky; top: 0; z-index: 1;
  border-bottom: 1px solid var(--color-neutral-200);
}
.table-row:hover { background: var(--color-neutral-50); }
.table-row[aria-selected='true'] {
  background: var(--color-primary-50);
  box-shadow: inset 3px 0 0 var(--color-primary-600);
}
.cell-num { text-align: right; font-variant-numeric: tabular-nums; }
```

---

## 16. 设计验收清单

**色彩**

- [ ] 红色文字一律 `#B01A34`（primary-600）；`#D21F3E` 只用于底色（配白字）与无文字图形（图标、指示条、色块），不承载 ≤16px 红字
- [ ] 主按钮 hover 为 `#B01A34`、active 为 `#8E152A`（逐级变深），未出现 hover 变亮
- [ ] 页面红色可见面积 ≤ 10%，每屏仅 1 个主按钮
- [ ] 语义色使用 2.4 表内色值，未自造红/绿
- [ ] 涨跌同时具备符号/箭头，未仅用颜色

**排版与间距**

- [ ] 字号取自 3.2 刻度表，无 11px / 13.5px 等非标值
- [ ] 间距全为 4 的倍数，无 13px / 17px
- [ ] 正文行高 ≥ 1.5 倍字号；长文本行宽 ≤ 72ch
- [ ] 标题层级无跳级，一页仅 1 个 h1

**布局**

- [ ] 1280 / 1440 / 1920 三档实测无横向滚动（表格区除外）
- [ ] 1280 下侧栏收起为 64px，内容区不被挤压变形
- [ ] 弹窗最高 85vh，内容超高时内部滚动，头尾固定
- [ ] 内容区独立滚动，顶栏与侧栏不随内容移出视口
- [ ] 表单项标签与单行控件垂直居中对齐（标签行高 = 控件高度 32px），未用 padding 微调凑对齐
- [ ] 按钮文字垂直居中：放大 3 倍画控件中心线对照，墨迹上下留白差 ≤ 1px（32 与 24 两档都要看）
- [ ] 输入框文字垂直居中，且 `line-height` 与 `height` 相差 2px（边框）以内，未沿用 element 的 40px
- [ ] 统计条三卡等分整行：卡片行左右边界与下方 `.panel` 的 `getBoundingClientRect()` 差 ≤ 1px（1280 / 1440 / 1920 三档都要量，固定宽写法在宽屏下必暴露）

**图标**

- [ ] 业务图标全部取自 `icons.json` 渲染的 `<app-icon>`，界面未新增 `el-icon-*`（element 组件内部图标除外）
- [ ] 图标尺寸只用 16 / 20 / 24 三档（`--icon-sm/md/lg`），无 14 / 18 / 22 等中间值
- [ ] 图标颜色跟随父级 `color`，标记里没有写死色值或 `fill`
- [ ] 装饰性图标 `aria-hidden`；承载语义的图标传了 `label`，且旁边有可见文字说明
- [ ] 图标与文字间距 6–8px；仅图标按钮有 Tooltip + `aria-label`
- [ ] 加载态用 `<app-icon name="spin" :spin="true" />`，未在页面里另写旋转动画
- [ ] 图标底 40×40 / `radius-md` / `primary-50` 底 / `primary-600` 图标 20px，同组图标底同色，未按卡片各配一色

**第三方组件残余默认色**

- [ ] 分页无 element 默认蓝 `#409EFF` 残留：当前页为 `primary-600` 实心方块 + 白字，其余页码白底描边，箭头与页码同款
- [ ] 分页 hover 只变文字色与边框色，方块高度不变（28px），不推动下方布局
- [ ] 其余 element 组件（表格、下拉、日期、消息）亦无 `#409EFF`：新增组件时要按「同权重选择器 + 后加载」再核一次

**组件状态**

- [ ] 每个交互元素具备默认/hover/active/focus/disabled/loading 六态
- [ ] 表格内文字链 hover/focus 为「放大 1 档 + 加深」：无边框、无底色块、行高与列宽均不跳动
- [ ] 文字按钮（详情/编辑/删除/流转）hover 只出现底色，无 1px 边框、无位移、尺寸不变
- [ ] 主按钮 loading 时宽度不跳动，文案为"处理中…"
- [ ] 表格空态、加载态、错误态三态齐备
- [ ] 危险操作有二次确认，按钮写具体动词而非"是/否"

**交互与动效**

- [ ] 所有过渡 ≤ 300ms，仅动画 transform / opacity
- [ ] 弹窗焦点陷阱生效，Esc 可关，关闭后焦点归位
- [ ] 有未保存改动时关闭弹窗/切换页面有拦截
- [ ] `prefers-reduced-motion` 下动效已降级

**无障碍**

- [ ] 正文对比度 ≥ 4.5:1（用工具实测，勿估算）
- [ ] 输入框边界对比度 ≥ 3:1（`neutral-200` 边框已替换为 `#9CA3AF`）
- [ ] 仅键盘可完成全部核心流程，焦点始终可见
- [ ] 图标按钮均有 `aria-label`；表单错误已 `aria-describedby` 关联
- [ ] 200% 缩放下无内容截断

---

## 17. 假设、风险与取舍

### 17.1 关键假设

| 假设                                    | 影响                       | 若假设不成立                                                              |
| ------------------------------------- | ------------------------ | ------------------------------------------------------------------- |
| 目标用户为内部/企业用户，日均使用 ≥ 2 小时，桌面 1280px 以上 | 采用 14px 正文、44px 行高、高密度布局 | 若面向公众门户，正文升至 16px、行高 56px、留白加大                                      |
| 中行红以 `#D21F3E` 作为界面主色是可接受的品牌演绎        | 白字对比 5.24:1，满足 AA（未达 AAA）   | 若品牌部坚持 PANTONE 186 C（`#C8102E`），白字约 5.4:1，与现值相当；若要求更高可读性，则主按钮底改用 `primary-600 (#B01A34)`，白字 6.90:1，代价是主色偏暗、品牌辨识度下降 |
| 本期不做深色模式                              | 只交付浅色 Token              | 深色模式需另建一套映射：主色提亮至 `primary-400/500`，`primary-800` 作底，`neutral` 反转   |
| 字体使用系统字体栈，不引入商用 Web 字体                | 无授权成本、首屏快                | 若需品牌指定字体，须确认 Web 授权并做 `font-display: swap`                          |

### 17.2 主色与语义错误色同属红色系

**问题**：中行红 `#D21F3E`（色相约 350°）与常规错误红 `#DC2626`（约 0°）几乎同色相，红色盲/绿色盲用户（男性约 8%）无法区分"品牌强调"与"错误"。

**决策**：错误色偏移至 `#B42318`（色相约 8°，偏橙），并强制"图标 + 文案 + 底色"三重编码；主色红绝不用于错误提示背景。

**代价**：错误提示的视觉冲击力弱于纯正红。**换取**：色觉障碍用户与"品牌红疲劳"场景下的可辨识度。

### 17.3 输入框边框对比度与美学的冲突

`#E5E7EB` 边框在视觉上最"轻"，但对比度仅 1.28:1，不满足 WCAG 2.2 的 3:1 组件边界要求（1.4.11）。本规范选择 `#9CA3AF`（2.5:1）+ 浅底，边框视觉略重。

**替代方案**：保留浅边框，但在边框内侧加 1px `rgba(17,24,39,.12)` 内阴影补足对比。若团队倾向"更轻"的观感，可采用此方案，但需在验收时实测确认 ≥ 3:1。

### 17.4 未覆盖范围（明确排除）

- 移动端（< 1024px）完整适配——仅提供提示页与只读简化视图
- 深色模式
- 国际化 RTL 布局
- 大屏可视化（1920px 以上投屏场景）的专属栅格

---


## 18. 版本记录

| 版本   | 日期         | 变更                                                      | 作者     |
| ---- | ---------- | ------------------------------------------------------- | ------ |
| v1.0 | 2026-12-04 | 首版：中行红双档主色、PC 端排版与栅格、组件与状态规范、WCAG 2.2 AA 条款、Token 与代码示例 | 界面交互设计 |
| v1.1 | 2026-12-07 | ① 主色统一为 `#D21F3E / #B01A34 / #8E152A`（Q-008 定稿），修正 §15.2 Tailwind 色阶、§16 验收项、§17 假设中残留的另一套 `#A7000E` 系；② §11.1 增补表单标签与控件垂直对齐规则，§16 增补对应验收项 | 界面交互设计 |
| v1.2 | 2026-12-07 | ① §14.2 由四条要点扩写为图标库规范：单源 `icons.json` + 生成脚本 + 总览页、三档尺寸与线宽算法、颜色与无障碍、与 element 图标的边界及存量替换表、新增流程与禁止做法；② §15.1 补 `--icon-sm/md/lg` 与 `--ease-standard/--duration-*`（此前规范已定义、`tokens.css` 漏实现，`TaskList.vue` 的 transition 实际无效）；③ §16 增补「图标」验收小节 | 界面交互设计 |
| v1.3 | 2026-12-07 | ① §7.8 分页规范补全：当前页 hover 加深至 `primary-700`、其余页码白底 + 1px `neutral-200` 描边、箭头与页码同款方块、禁用 `neutral-300`、hover 不变尺寸；② §16 新增「第三方组件残余默认色」验收小节（分页无 `#409EFF`、hover 不改高度、其余 element 组件同样排查）；③ 实现侧修正 `.el-pagination.is-background .el-pager li.active` 权重不足导致的默认蓝、`.el-submenu.is-active` 标题的 `border-bottom-color` 残留 | 界面交互设计 |
| v1.4 | 2026-12-07 | ① §7.1 增补按钮垂直居中做法：flex 居中 + `padding-bottom: 2px` 汉字光学补偿（行高法因 1px 边框导致墨迹偏下 1px），并说明换字体时的重核时机；② §7.2 增补输入框 `height` 与 `line-height` 必须同步改（element 默认 40px 行高配 32px 高会偏上）；③ §16 增补两条对齐验收项 | 界面交互设计 |
| v1.5 | 2026-12-07 | ① §7.4 新增「数据卡片（stat card）」小节：三卡 `flex: 1 1 0` 等分整行并与下方 `.panel` 左右对齐（禁止固定宽）、单卡 图标底 + 数值 + 标签 的结构与取值、三卡图标同色的语义约束、不可点击时无 hover；② §14.2 增补「图标底（icon tile）」用法（40×40 / `radius-md` / `primary-50` / `primary-600` 20px）；③ §16 增补两条验收项（卡片行与面板边界差 ≤ 1px、图标底规格与同色）；④ 修正文档头「文档版本」长期停留在 v1.1 未随版本记录更新 | 界面交互设计 |

---

**参考标准**

- WCAG 2.2（W3C Recommendation, 2023-10）— 1.4.3 对比度、1.4.11 非文本对比度、2.4.7 焦点可见、2.1.1 键盘
- PANTONE 186 C（中国银行品牌红，屏幕近似 `#C8102E`）；本规范主色 `#D21F3E` 为其满足 WCAG AA 的屏幕演绎，全站唯一主色以此为准
