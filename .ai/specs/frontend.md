# 前端开发规范

> **硬约束**：AI 生成前端代码时必须遵守本文件。本文件为项目前端代码开发规范的完整原文，未经人工审批不得删改。
> 技术栈背景见 `.ai/context/overview.md`；接口路径与错误码的后端对照见 `.ai/specs/api-contract.md`；状态「待评审」，评审结论须回写 `.ai/memory/decisions.md`。

---

# 前端代码开发规范

> 版本：V1.0　|　日期：2026-11-30　|　状态：待评审
> 依据：《`.kb` 前端知识库》——构建工具链与依赖现状、启动与登录链路、HTTP 层契约、前后端路径映射、错误码字典、ADR-0003 统一响应信封、菜单→源码映射。
> 适用范围：本产品前端（`udp_aplt_web`）的新增与修改代码，以及新前端项目的初始化。

---

## 1. 技术栈要求

| 项 | 要求 | 说明 |
| --- | --- | --- |
| 框架 | Vue **2.5.x** | 全站 SPA，单页应用 |
| 路由 | vue-router **3.x**，`mode: 'history'` | 服务端需配合 history 回退 |
| 状态管理 | Vuex **3.x** | 全局登录态、用户信息、运行态放 Vuex |
| UI 组件库 | **element-ui 2.4.x**（统一使用 `el-*` 组件） | 见 §4，禁止引入第二套 UI 库 |
| HTTP | **axios**（统一封装在 `src/plugins/axios.js`） | 见 §5，全站唯一请求出口 |
| 构建 | Webpack 3.x + vue-loader 13.x（vue-cli 2 模板） | 别名 `@` → `src` |
| 语言 | **JavaScript（ES6+）**，不使用 TypeScript | 与既有工程保持一致 |
| 国际化 | **无**，全部中文文案硬编码 | 不引入 i18n |
| 适配 | 仅面向桌面宽屏，不做移动端适配 | — |
| 运行环境 | Node `>= 6`（本地开发） | 注意 Webpack 3 对高版本 Node 的兼容问题 |

> 说明：以上版本为知识库当前快照。升级 Vue / Webpack 属于跨团队决策，必须走 ADR，不得在业务迭代中擅自升级。

---

## 2. 目录结构规范

```
src/
├── api/                  # 接口层：按业务域一个文件，XxxApi.js
├── components/           # 通用业务组件（可复用）
├── views/                # 页面，按菜单/模块分子目录
│   ├── DataApplyNew/     #   例：数据申请模块
│   ├── DataShareCenter/
│   └── ...
├── layouts/              # 布局与菜单（NavigationBar*.vue 等）
├── router/               # 路由定义（按模块拆分 index.js）
├── store/                # Vuex（state / getters / mutations / actions）
├── plugins/              # axios 等全局插件
├── utils/                # 工具函数
├── permission.js         # 全局路由守卫（登录/角色/运行态判定）
└── main.js               # 入口：Vue.use 各插件 + 引入 permission
```

约定：

- **页面**放在 `src/views/<模块>/`，按「菜单 → 源码」映射就近归类，不建无意义的浅层目录。
- **接口**统一放 `src/api/`，按业务域命名 `<域>Api.js`（如 `dataApplyApi.js`、`modelApi.js`）。
- **通用组件**放 `src/components/`；仅在单页面使用的私有组件放对应页面目录下。
- **不要**在 `views` 与 `components` 之间来回移动文件；改目录须同步路由 `import` 与菜单映射。

---

## 3. 命名规范

| 对象 | 规则 | 示例 |
| --- | --- | --- |
| 单文件组件 | 大驼峰（PascalCase）`.vue` | `NavigationBar.vue`、`DataMap.vue` |
| 页面文件 | 大驼峰或既有模块习惯一致 | `homeNew.vue`（既有小驼峰存量，新页面统一大驼峰） |
| API 文件 | `<域>Api.js`（小驼峰域 + `Api`） | `dataApplyApi.js`、`reportApi.js` |
| API 函数 | 导出常量箭头函数，动宾结构 | `export const getUserInfo = ...` |
| 工具文件 | 小驼峰 | `commonReq.js` |
| Vuex module | 小驼峰 | `tokenInfo`、`userInfo` |
| 常量/枚举 | 全大写 + 下划线 | `USER_MODE` |

补充：

- 目录、JS/JSON 文件用小驼峰或 kebab-case；`.vue` 组件用大驼峰。
- 中文注释允许，但变量/函数/组件命名一律英文，禁止拼音缩写。

---

## 4. 组件规范（element-ui）

### 4.1 统一组件库

- **全站统一使用 element-ui**（`el-*` 组件：`el-table`、`el-form`、`el-dialog`、`el-select`、`el-date-picker`、`el-message`、`el-message-box` 等）。
- **禁止**再引入第二套 UI 库（iview、bfe-ui、ant-design-vue 等）——知识库现状为三套并存、按页面作者习惯混用，是明确的反模式；新代码一律只认 element-ui。
- 全局注册：入口 `main.js` 中 `Vue.use(ElementUI)` 一次即可，组件内无需重复 `import`。

### 4.2 组件使用约定

- **表单**：`el-form` + `:rules` + `ref` 校验；提交前先 `this.$refs.form.validate()`，校验通过再调接口。
- **列表**：`el-table` 承载数据展示；无数据时用 `empty-text` 提示。
- **弹窗**：`el-dialog` 二次确认用 `el-message-box`（`this.$confirm`）；轻量提示用 `this.$message` / `this.$message.success|error`。
- **加载态**：接口请求期间用 `el-loading` 或按钮 `:loading` 控制，避免重复提交。
- **日期**：统一 `el-date-picker`，后端时间格式 `yyyy-MM-dd HH:mm:ss`（GMT+8）。
- 禁用浏览器的原生 `alert` / `confirm`，统一走 element-ui 的 message / message-box。

### 4.3 组件命名与粒度

- 复用 3 次以上或跨页面使用的片段，抽成 `src/components/` 下的通用组件。
- 组件 `props` 必须声明类型与默认值；避免深层事件冒泡，父子通信优先 `props down / events up`，跨模块用 Vuex。

---

## 5. HTTP / axios 规范

### 5.1 唯一出口

- 全站**只允许**通过 `import request from '@/plugins/axios.js'` 发请求，禁止在业务代码里裸用 `axios` 或 `fetch`。
- 每个接口函数写在 `src/api/<域>Api.js`，页面通过 `import { xxx } from '@/api/<域>Api'` 调用。

### 5.2 接口函数写法

```js
// src/api/userApi.js
import request from '@/plugins/axios.js'

// 正确：POST + JSON body，参数走 body，不拼 URL
export const getUserInfo = (params) =>
  request.post('/udp-aplt/biz-analyst/get/userInfo', params)

// 正确：无参 GET（仅少数场景允许 GET）
export const getDppRole = () =>
  request.get('/udp-aplt/analyst/getDppRole')
```

强制约定：

1. 接口路径**必须以 `/udp-aplt/` 开头**，格式 `/udp-aplt/{域}/{方法}`。
2. **默认 POST**，参数放 body（JSON）。**禁止**把参数拼接在 URL 查询串上（知识库现存 51 处 `?a=&b=` 是反模式，新代码不得复制）。
3. URL 模板**禁止**出现前导/尾随空格（知识库现存前导空格 5 处、尾随空格 14 处、缺前缀 1 处，均为缺陷）。
4. 文件上传类接口，`content-type` 由拦截器自动切为 `multipart/form-data`，调用方无需手设。

### 5.3 请求头由拦截器统一注入

`src/plugins/axios.js` 拦截器统一注入：`token`、`sessionId`、`userId`、`systemId=aplt`、`userMode`、`EHR`、`role`，并自动向 POST body 补 `projectId`。**业务代码不要再手动塞这些头**；新增需要全局携带的字段，改拦截器而非各接口各自拼接。

### 5.4 响应处理（必须手写判 code）

响应解包后拿到的就是 `{code, msg, data}` 信封。**约定：成功码为 `200`**，且拦截器不做「非 200 抛错」，因此每个调用处必须显式判断：

```js
getUserInfo({ userId }).then(res => {
  if (res.code === 200) {
    // 正常处理 res.data
  } else {
    this.$message.error(res.msg || '操作失败')
  }
}).catch(() => {
  // 网络错误由拦截器统一提示
})
```

- **禁止**不判 `code` 直接使用 `res.data`。
- 登录失效（`code === 1009`）由拦截器统一处理跳转，业务侧无需再写。
- 角色冲突 `code === 1014` 在登录/守卫层处理。

### 5.5 超时

- 统一超时 `900000ms`（15 分钟，适配长任务）。普通查询类接口如预期短耗时，可在函数层单独 `timeout` 覆盖，不要全局调小。

---

## 6. 响应信封与错误码规范

统一信封（ADR-0003）：

```json
{ "code": 200, "msg": "操作成功！", "data": {} }
```

前端必须依赖的判定规则：

| 码 | 含义 | 前端处理 |
| --- | --- | --- |
| `200` | 成功 | 使用 `data` |
| `1009` | 登录态失效 / TOKEN 验证失败 | 拦截器统一跳登录 |
| `1014` | 用户不能同时为分析师和审批员 | 登录/守卫提示 |
| `1001` | 参数不合法 | 展示 `msg` |
| `5001` | 系统内部错误 | 展示 `msg`（后端会回显异常信息） |
| 其他非 200 | 业务失败 | 一律 `this.$message.error(res.msg)` |

- 前端**不要**对 `code` 硬编码大量业务分支；仅识别上表关键码，其余非 200 直接展示 `msg`。
- 新增业务错误码时后端会给出 `msg`，前端保持「非 200 展示 msg」即可，不额外维护码值表。

---

## 7. 状态管理（Vuex）规范

- 全局共享态才进 Vuex：`tokenInfo`（登录凭证）、`userInfo`（用户与 `roleId`、`projectId`）、运行态 `userMode`、租户开关等。
- 页面私有状态留在组件 `data`，**不要**把纯 UI 状态塞进 Vuex。
- 通过 `mutations` 改状态，异步操作走 `actions`；不跨过 mutation 直接改 `state`。
- 模块化：按领域拆 module（如 `user`、`project`），避免单文件无限膨胀。

---

## 8. 路由与权限规范

- 路由统一 `mode: 'history'`；新增页面在 `src/router/` 对应模块文件里登记，`name` 与菜单 `index` 语义一致。
- 登录/角色/运行态判定全部收敛在 `src/permission.js` 的 `router.beforeEach` 全局守卫，**页面内不写重复的鉴权逻辑**。
- 运行态字段全站只认 `userMode`：`s`=沙箱态、`d`/`b`=开发态、`t`=灰度态、`p`=运行态。新增按运行态分支的页面，须复用该字段，不要另起一套。
- 菜单渲染入口在 `src/layouts/NavigationBar*.vue`；改菜单先确认当前运行态走哪一套菜单。

---

## 9. 代码风格规范

| 项 | 约定 |
| --- | --- |
| 缩进 | 2 空格 |
| 引号 | 字符串用单引号（模板字符串 URL 除外，用反引号） |
| 分号 | 语句末尾加分号 |
| 换行 | 每个导出/函数间空一行，保持可读性 |
| 箭头函数 | 参数单个可省略括号，保持与既有代码一致 |
| 解构 | 优先 `const { code, msg, data } = res` |
| `const`/`let` | 不写 `var` |
| 注释 | 复杂业务、非显而易见逻辑必须注释；URL 模板加中文说明接口用途 |

ESLint 现状：dev 下 `useEslint: false`，构建期不检查。**建议**后续开启 ESLint（airbnb 或 eslint-plugin-vue 推荐规则）作为强制门禁；在开启前，开发者需按本规范自查。

---

## 10. 依赖管理规范

- 所有运行时依赖**必须**在 `package.json` 的 `dependencies` / `devDependencies` 中声明，禁止依赖「传递依赖偶然可用」。
- 知识库现存 **5 个未声明依赖**（`codemirror`、`js-base64`、`uuid`、`babel-polyfill`、`lodash`）是隐患，新代码使用任何第三方包前先 `npm install --save` 落声明。
- 已注释不用的依赖（`element-plus`、`openai`、`mermaid`）及死代码应清理，不保留在源码里。
- 不引入与既有工具重复的库（如已有 `lodash` 就不要另装 `underscore`）。

---

## 11. 禁止事项（反模式清单）

以下均来自知识库已核实的既有缺陷，**新代码一律禁止**：

1. ❌ URL 模板带**前导/尾随空格**（会导致请求路径被污染）。
2. ❌ URL 缺 `/udp-aplt/` 前缀（会被解析为相对路径）。
3. ❌ 参数拼在 URL 查询串上（51 处存量反例，应走 POST body）。
4. ❌ 引入第二套 UI 库（存量三套并存是错误，新代码只认 element-ui）。
5. ❌ 使用未在 `package.json` 声明的依赖。
6. ❌ 页面内不判 `code === 200` 直接取 `data`。
7. ❌ 在页面里裸写 `axios` 请求（必须走 `@/plugins/axios.js`）。
8. ❌ 在业务代码里重复写鉴权/角色判定（应收敛到 `permission.js`）。
9. ❌ 提交死代码、注释掉的大段旧实现。
10. ❌ 用原生 `alert` / `confirm` 代替 element-ui 的 message / message-box。

---

## 12. 新增接口 checklist

新增一个页面/接口时，逐项自查：

- [ ] 接口写在 `src/api/<域>Api.js`，`import request from '@/plugins/axios.js'`
- [ ] URL 以 `/udp-aplt/{域}/{方法}` 开头，无空格、无查询串拼参
- [ ] POST + JSON body（文件上传除外）
- [ ] 调用处显式判断 `res.code === 200`，非 200 展示 `res.msg`
- [ ] UI 组件全部使用 `el-*`（element-ui）
- [ ] 页面放 `src/views/<模块>/`，命名符合 §3
- [ ] 路由在 `src/router/` 登记，`name` 与菜单一致
- [ ] 新依赖已写入 `package.json`
- [ ] 未引入第二套 UI 库、未写死业务鉴权

---

## 13. 依据文档索引

| 主题 | 知识库文档 |
| --- | --- |
| 技术栈 / 依赖 | `codebase/architect/frontend-build-and-dependencies.md` |
| 启动 / 登录 / 运行态 | `codebase/architect/frontend-bootstrap-and-runtime-mode.md` |
| HTTP / axios 契约 | `codebase/api/frontend-http-layer.md` |
| 前后端路径映射 | `codebase/api/frontend-backend-route-mapping.md` |
| 统一响应信封 | `decisions/ADR-0003-unified-result-envelope.md` |
| 错误码字典 | `codebase/api/error-code-dictionary.md` |
| 菜单 → 源码映射 | `codebase/spec/menu-and-source-map.md` |
| 后端契约（联调对照） | `codebase/api/internal-rest-contract.md` |
| 后端编码规范（风格参照） | `standards/coding/backend-conventions.md` |
