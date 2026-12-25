# 接口约定（API Contract）

> 由项目规范推导的接口契约，前后端共同遵守。AI 实现接口或调用接口前必须读取本文件。
> 依据：`.ai/specs/backend.md` §0（含第 4 条 `/udp-aplt/` 前缀）与 §7、`.ai/specs/frontend.md` §5–§6（ADR-0003 统一响应信封）。

## 1. 通用约定

| 项 | 约定 |
|---|---|
| Base URL | `/udp-aplt/{域}/{方法}` |
| 协议 | HTTP/HTTPS（按部署环境） |
| 请求方法 | **仅 POST**，参数放 JSON body；文件上传时拦截器自动切 `multipart/form-data` |
| 请求/响应格式 | `application/json` |
| 认证方式 | 请求头由前端 axios 拦截器统一注入：`token`、`sessionId`、`userId`、`systemId=aplt`、`userMode`、`EHR`、`role`；POST body 自动补 `projectId` |
| 统一响应结构 | `{ "code": 200, "msg": "操作成功！", "data": {} }` |
| 成功码 | **200** |
| 错误码原则 | 除有明确含义的状态码外，应用系统禁止自定义无含义状态码（`.ai/specs/backend.md` §7） |
| 超时 | 统一 `900000ms`（15 分钟）；短耗时查询可在函数层单独覆盖 |
| URL 红线 | 禁止前导/尾随空格，禁止缺 `/udp-aplt/` 前缀，禁止把参数拼在查询串上 |

## 2. 接口清单

| 编号 | 方法 | 路径 | 说明 | 鉴权 | 对应需求 |
|---|---|---|---|---|---|
| API-01 | POST | `/udp-aplt/team/auth/login` | 角色选择式登录，签发 JWT | 否 | 权限矩阵 |
| API-02 | POST | `/udp-aplt/team/person/list` | 人员列表 | 否（登录页下拉白名单） | PM-02 |
| API-03 | POST | `/udp-aplt/team/person/stats` | 人员统计 | 是 | PM-03 |
| API-04 | POST | `/udp-aplt/team/person/create` | 新增人员 | 系统管理员 | PM-01 |
| API-05 | POST | `/udp-aplt/team/person/update` | 编辑人员 | 系统管理员 | PM-01 |
| API-06 | POST | `/udp-aplt/team/person/delete` | 删除人员 | 系统管理员 | PM-01 |
| API-07 | POST | `/udp-aplt/team/task/list` | 任务列表 | 是（成员仅可见自己名下） | TM-02 / TM-03 / TM-06 |
| API-08 | POST | `/udp-aplt/team/task/create` | 创建任务 | 系统管理员 | TM-01 |
| API-09 | POST | `/udp-aplt/team/task/update` | 编辑任务 | 系统管理员 / 成员仅自己负责的任务 | TM-01 |
| API-10 | POST | `/udp-aplt/team/task/delete` | 删除任务（逻辑删除，`is_deleted=1`；任务名不再唯一，不改名） | 系统管理员 | TM-01 |
| API-11 | POST | `/udp-aplt/team/task/changeStatus` | 状态流转 | 系统管理员 / 成员仅自己名下 | TM-05 |
| API-19 | POST | `/udp-aplt/team/task/updateWorkload` | 调整工作量（仅 `workload` 一个字段） | 系统管理员 / 成员仅自己参与的任务 | TM-01 / Q-M02-04 |
| API-12 | POST | `/udp-aplt/team/task/milestoneUpcoming` | 里程碑临近提醒（一任务一条，取最近节点） | 是 | TM-07 |
| API-22 | POST | `/udp-aplt/team/task/deliveryStats` | 版本交付统计（按里程碑月份分桶，固定 12 桶） | 是 | TM-07 / TM-08 |
| API-13 | POST | `/udp-aplt/team/capacity/summary` | 区间产能对比与预警 | 是 | CM-01 / CM-02 |
| API-14 | POST | `/udp-aplt/team/capacity/trend` | 月度产能趋势 | 系统管理员（2026-12-07 收紧，见下方说明） | CM-04 |
| API-15 | POST | `/udp-aplt/team/capacity/personLoad` | 人员负载 | 系统管理员 | CM-03 |
| API-16 | POST | `/udp-aplt/team/config/get` | 读取系统配置 | 是 | CM-05 |
| API-17 | POST | `/udp-aplt/team/config/save` | 保存系统配置 | 系统管理员 | CM-05 |
| API-20 | POST | `/udp-aplt/team/config/calendarList` | 按年月读工作日历（整月铺平） | 是 | CM-05 |
| API-21 | POST | `/udp-aplt/team/config/calendarSave` | 批量保存日历例外日 | 系统管理员 | CM-05 |
| API-18 | POST | `/udp-aplt/team/mock/reset` | 重置演示数据 | 系统管理员 | 演示辅助 |
| API-23 | POST | `/udp-aplt/team/exchange/taskTemplate` | 下载任务导入模板（xlsx 二进制） | 系统管理员 | TM-01（M-06） |
| API-24 | POST | `/udp-aplt/team/exchange/taskImport` | 导入任务（`multipart/form-data`，字段 `file`） | 系统管理员 | TM-01（M-06） |
| API-25 | POST | `/udp-aplt/team/exchange/taskExport` | 导出任务（xlsx 二进制，上限 10000 行） | 系统管理员 | TM-06（M-06） |
| API-26 | POST | `/udp-aplt/team/exchange/backupExport` | 全量数据备份（5 个 sheet） | 系统管理员 | CM-05（M-06） |
| API-27 | POST | `/udp-aplt/team/person/batchDelete` | 批量删除人员（允许部分成功，被任务引用者返 1006 失败明细） | 系统管理员 | PM-01 |
| API-28 | POST | `/udp-aplt/team/person/batchUpdate` | 批量编辑人员（只改传入字段：`personType`/`status`/`capacityFlag`） | 系统管理员 | PM-01 |
| API-29 | POST | `/udp-aplt/team/task/batchDelete` | 批量删除任务（逻辑删除并释放任务名，单次 ≤200 条） | 系统管理员 | TM-01 |
| API-30 | POST | `/udp-aplt/team/task/batchUpdate` | 批量编辑任务（只改传入字段，不含状态与任务编号，单次 ≤200 条） | 系统管理员 | TM-01 |

> 新增接口登记时请同步更新 `.ai/specs/frontend.md` §12 的 checklist 自查项。
>
> **API-14 权限修订（2026-12-07，Q-M03-02 已确认）**：本表原登记为「是（登录用户）」，与 PRD §12「月度产能趋势 — 面向系统管理员」冲突。经确认**以 PRD 为准收紧为系统管理员**，与 API-15（人员负载）、PRD §9 权限矩阵保持一致。前端 `/capacity/trend` 路由 `meta.roles` 同步为 `[manager]`。
>
> **API-20 / API-21 说明（2026-12-07 新增）**：M-04 方案初稿只登记了 API-16 / API-17（配置读写），日历的两条接口当时漏登记编号。落地时按相邻编号补为 20 / 21，已回填本表与详情卡（§3.9–§3.12）。
>
> **API-13/14/15 详情卡片（2026-12-08 已回填）**：见本文件 §3.13（API-13 `capacity/summary`）、§3.14（API-15 `capacity/personLoad`）、§3.15（API-14 `capacity/trend`）。三条接口均**零表实时计算**（PRD §10 / ADR-011），无写入副作用；`2003` 已同时登记进 §4 错误码字典。
>
> **API-22 换号说明（2026-12-08）**：M-02 方案初稿把「版本交付统计」定为 **API-20**，但该编号已被 M-04 的 `config/calendarList` 占用（M-04 已实现且前端已引用）。接口编号是全项目唯一标识，撞号会让「API-20 报错」无法定位，故本接口改号 **API-22**；M-02 方案 §4.9 已同步修订。API-12 / API-22 的详情卡片见 §3.16 / §3.17。
>
> **API-23 ~ API-26 详情卡片（2026-12-08 已实现）**：M-06 数据交换，4 条全在 `exchange/` 域下（域 = 模块，见 01 §4）。**三条下载接口成功时返回二进制、失败时返回 JSON 信封 + HTTP 200**（ADR-001 信封不变，只是成功分支换成文件流），前端必须按 `Content-Type` 判断，只看 HTTP 状态会把「导出超上限」当成成功并存下一个名为 `.xlsx` 的 JSON 文件。错误码 `2004`（行级）/`2007`（文件级）已同时登记进 §4。
>
> **任务编号人工化 / 29 列模板 / 批量操作（2026-12-17，v0.6 新增）**：
> 1. **任务编号不再由系统生成**：`task/create` 必填 `taskNo`（≤24 字，**可重复**）；`task/update` 必须回传原值，传入不同值返回 `1001 任务编号创建后不可修改`；导入时由模板「任务编号」列提供，缺失报行级错误。
>    **任务编号与任务名称均不唯一（2026-12-17 调整）**：一个「任务」是大的版本/项目任务，其下按「需求项名称」拆成多个小任务，多条记录可共用同一编号与名称（迁移 `20261217120000_drop_task_no_name_unique.sql` 删除 `uk_task_no`/`uk_task_name`）；导入不再按同名跳过、也不预查编号占用。
> 2. **导入模板对齐 `team_task` 新结构**：模板 29 列（与《任务详情.xls》表头同序），导出 37 列（29 模板列 + 6 兼容列 + 任务状态 + 更新时间），见 §3.18。
> 3. **新增批量接口 API-27 ~ API-30**：返回 `BatchResultVO`（`{successCount, failedCount, failed:[{id,name,code,msg}]}`），允许部分成功，单次 ≤200 条，见 §3.19。

## 3. 接口详情

> **实现现状（2026-12-03）**：API-01~API-06 已按本项目落地，详情见 3.1–3.6，与代码一一对应
> （后端 `backend/src/main/java/com/team/capacity/{auth,person}`，前端 `frontend/team-capacity/src/api/`）。
> 3.7 为建库初期的通用模板示例（`biz-analyst` 域），**不属于本项目接口**，保留仅作迁移参考，待人工确认后删除。

### 3.0 本项目鉴权与请求头现状

与 §1「认证方式」一行的差异（以代码为准，待人工确认后回写 §1）：

| 项 | 模板要求 | 本项目落地 | 原因 |
|---|---|---|---|
| `token` | 必须 | 已注入（无 `Bearer` 前缀，直接放请求头） | 与后端 `AuthConstants.TOKEN_HEADER = "token"` 对齐 |
| `userId` / `role` | 必须 | 已注入，取自本地登录态 | 便于后端日志与灰度排查 |
| `sessionId` / `systemId` / `EHR` / `userMode` | 必须 | **未注入** | 本产品未接入该平台会话体系，属历史工程字段 |
| `projectId`（body 自动补） | 必须 | **未补** | 本产品无多项目概念 |

### 3.1 API-01 登录

`POST /udp-aplt/team/auth/login`　鉴权：否（白名单）

**请求**

| 字段 | 类型 | 必填 | 约束 |
|---|---|---|---|
| role | string | 是 | `manager` / `member` / `viewer` |
| personId | string | 条件必填 | `role=member` 时必填；其他角色传了也会被忽略 |

```json
{ "role": "member", "personId": "1900000000000000001" }
```

**响应（成功）**：令牌不含 `exp`/`iat`，不设有效期（ADR-008）

```json
{ "code": 200, "msg": "操作成功！", "data": { "token": "eyJ...", "userId": "1900000000000000001", "role": "member", "personId": "1900000000000000001" } }
```

**响应（失败）**：`1001`　`{ "code": 1001, "msg": "成员登录必须选择人员身份", "data": null }`

| 错误码 | 触发 | msg |
|---|---|---|
| 1001 | 角色非法 | 角色不合法 |
| 1001 | 成员缺 personId | 成员登录必须选择人员身份 |
| 5001 | 未预期异常 | 系统内部错误（含 traceId） |

### 3.2 API-02 人员列表

`POST /udp-aplt/team/person/list`　鉴权：**否**（登录页成员下拉白名单），管理页复用同一接口

**请求**（字段全部可选）

| 字段 | 类型 | 约束 | 默认 |
|---|---|---|---|
| personType | int | 1 自有 / 2 外援 | 不限 |
| status | int | 1 在岗 / 2 离场 | 不限 |
| keyword | string | ≤50，按姓名后模糊 | 不限 |
| pageNo | int | ≥1 | 1 |
| pageSize | int | 1–100 | 20 |
| sortBy | string | `createdAt`/`personName`/`personType`/`status` | `createdAt` |
| sortOrder | string | `asc`/`desc` | `desc` |

**响应（成功）**

```json
{ "code": 200, "msg": "操作成功！", "data": { "list": [ { "personId": "1900000000000000001", "personName": "张伟", "personType": 1, "personTypeDesc": "自有", "status": 1, "statusDesc": "在岗", "capacityFlag": 1, "remark": null, "updatedAt": "2026-01-05 09:00:00" } ], "total": 10, "pageNo": 1, "pageSize": 20 } }
```

**错误码**：`1001`（分页越界 / 排序字段或方向非法）、`5001`。空页返回 `list: []`，不返回 `null`。

### 3.3 API-03 人员统计

`POST /udp-aplt/team/person/stats`　鉴权：登录用户（三角色）

**请求**：`{}`

**响应（成功）**：口径单点，其他模块只消费不重算

```json
{ "code": 200, "msg": "操作成功！", "data": { "activeOwnCount": 5, "activeOutsourceCount": 4, "capacityCount": 8 } }
```

| 字段 | 口径 |
|---|---|
| activeOwnCount | `status=1 AND person_type=1` |
| activeOutsourceCount | `status=1 AND person_type=2` |
| capacityCount | `status=1 AND capacity_flag=1`（自有+外援） |

**错误码**：`1009`、`5001`。

### 3.4 API-04 新增人员

`POST /udp-aplt/team/person/create`　鉴权：**系统管理员**（`@RequireRole(MANAGER)`）

| 字段 | 类型 | 必填 | 约束 | 默认 |
|---|---|---|---|---|
| personName | string | 是 | trim 后 1–50 | 无 |
| personType | int | 是 | 1/2 | 无 |
| status | int | 否 | 1/2 | 1 |
| capacityFlag | int | 否 | 0/1 | 1 |
| remark | string | 否 | ≤200 | null |

**响应**：创建后的 `PersonVO`（同 3.2 单行形状）。**错误码**：`1001`、`1003`、`1004`（msg「人员姓名已存在」）、`5001`。

> 幂等性：依赖唯一键 `uk_person_name`，重复提交第二次返回 `1004`，不会产生第二行。

### 3.5 API-05 编辑人员

`POST /udp-aplt/team/person/update`　鉴权：**系统管理员**

**请求**：`personId`（必填）+ 全部可编辑字段；`status`/`capacityFlag` 必填以体现「整体覆盖」。`remark` 不传即清空。

**响应**：保存后的 `PersonVO`。**错误码**：`1001`、`1003`、`1004`、`1005`（msg「人员不存在，请刷新」）、`5001`。

> 无版本号，最后写入胜出（D-M01-02）；1↔2 切换即「置离场 / 返聘」。

### 3.6 API-06 删除人员

`POST /udp-aplt/team/person/delete`　鉴权：**系统管理员**

**请求**：`{ "personId": "1900000000000000001" }`

**响应**：`{ "code": 200, "msg": "操作成功！", "data": null }`

| 错误码 | 触发 | msg | 前端动作 |
|---|---|---|---|
| 1001 | personId 为空 | 参数不合法 | 修正入参 |
| 1003 | 非系统管理员 | 当前角色无权限 | 提示 |
| 1006 | 存在任务关联 | 该人员存在关联任务，不可删除，请置为「离场」 | 弹二次确认转「置离场」 |

> **幂等**：目标不存在也返回 `200`，重复删除无副作用，不返回 `1005`。


### 3.7 API-19 调整工作量

`POST /udp-aplt/team/task/updateWorkload`　鉴权：**系统管理员 / 成员仅自己参与的任务**

> 决策来源 Q-M02-04：成员可以修改工作量。刻意只开放 `workload` 一个字段——放开日期等于让成员自行改排期，
> 会直接影响产能统计口径（CM-01/CM-02 的分母），所以日期仍归系统管理员。

**请求**：`{ "taskId": "2000000000000000007", "workload": 3.5, "version": 1 }`

**响应**：`{ "code": 200, "msg": "操作成功！", "data": { TaskVO } }`

> `TaskVO` 形状以 M-02 方案 §4.2 为准；自 2026-12-07 起新增 `taskNo`（任务编号，`RW-yyyyMMdd-NNN`，只读）。
> `task/list`、`task/detail`、`task/create`、`task/update` 均返回该字段，前端不得自行拼编号。

| 错误码 | 触发 | msg | 前端动作 |
|---|---|---|---|
| 1001 | taskId 为空 / 缺 version | 参数不合法 | 修正入参 |
| 1003 | 成员改非本人参与的任务 | 只能修改自己参与的任务 | 提示 |
| 1005 | 任务不存在或已删除 | 任务不存在，请刷新 | 回列表 |
| 2001 | 工作量 <0、>9999.9、非 0.5 步进 | 工作量必须在 0 ~ 9999.9 之间 / 工作量必须是 0.5 的整数倍 | 提示并保留输入 |
| 2006 | version 落后 | 数据已被他人修改，请刷新 | 重新加载该行 |

> **只改 workload**：`status` / `prev_status` / 参与人 / 冗余列全部不参与，避免「改个数字」把暂停态或参与关系连带改掉。
> **乐观锁必传**：与 API-09 一致，同一任务被两人同时改时后提交者收 `2006`。


### 3.8 API-10 补充：删除为逻辑删除

`is_deleted` 置 1，`team_task_member` 的关系行物理删除。
任务编号与任务名称已取消唯一约束（迁移 `20261217120000_drop_task_no_name_unique.sql`），逻辑删除时**不再改名释放名称**，保留原名称便于追溯；重复编号/名称本身是合法数据，无需释放。
`team_task_member` 不参与逻辑删除的原因见 `database/migrations/20261204150000_add_task_is_deleted.sql` 注释。


### 3.9 API-16 读取系统配置

`POST /udp-aplt/team/config/get`　鉴权：登录用户（三角色）

**请求**：`{}`

**响应**：`data` 为 `SettingVO`

```json
{ "code": 200, "msg": "操作成功！", "data": { "saturationFactor": 1.20, "onlineExcluded": 1, "nearDays": 7, "updatedAt": "2026-12-07 10:00:00", "updatedBy": "system" } }
```

| 字段 | 类型 | 说明 |
|---|---|---|
| saturationFactor | number | 两位小数；前端直接展示，不四舍五入重算 |
| onlineExcluded | int | `1` 已投产移出已排期 / `0` 保留 |
| nearDays | int | 1~30 |
| updatedAt / updatedBy | string | 最后修改时间与人；无记录时为 `null` |

**副作用**：库中无 `id=1` 行时**写入默认行**（1.20 / 1 / 7，懒初始化），因此首访 `get` 后库里会出现该行。
**错误码**：`1009`、`5001`（初始化后仍读不到行）。

### 3.10 API-17 保存配置

`POST /udp-aplt/team/config/save`　鉴权：**系统管理员**（`@RequireRole(MANAGER)`）

**请求**：三个字段**全部必填**（整体覆盖，不做部分更新）

```json
{ "saturationFactor": 1.50, "onlineExcluded": 1, "nearDays": 7 }
```

| 字段 | 类型 | 必填 | 约束 | 反例 |
|---|---|---|---|---|
| saturationFactor | number | 是 | `0.50 ≤ v ≤ 3.00`，小数位 ≤2 | `0.49` / `3.01` / `1.234` |
| onlineExcluded | int | 是 | ∈ {0, 1} | `2` |
| nearDays | int | 是 | `1 ≤ v ≤ 30` 整数 | `0` / `31` |

**响应**：与 API-16 **完全同结构**（保存后的最新值）。前端保存后直接用返回值刷新表单，不再二次 `get`。
**幂等**：同参数重复提交结果一致。
**错误码**：`1001`（缺参 / 越界 / 小数位 > 2）、`1003`、`1009`。

### 3.11 API-20 按年月读工作日历

`POST /udp-aplt/team/config/calendarList`　鉴权：登录用户（三角色）

**请求**：`{ "year": 2026, "month": 3 }`（年月用两个整数，不用 `yyyy-MM` 字符串）

**响应**：`data` 为 `CalendarMonthVO`，**整月铺平**，一天一行

```json
{
  "code": 200, "msg": "操作成功！",
  "data": {
    "year": 2026, "month": 3, "workdayCount": 22, "restDayCount": 9,
    "days": [
      { "calendarDate": "2026-03-01", "dayOfWeek": 7, "isWorkday": false, "defaultWorkday": false, "isException": false, "dayType": 2, "remark": null },
      { "calendarDate": "2026-03-05", "dayOfWeek": 4, "isWorkday": false, "defaultWorkday": true,  "isException": true,  "dayType": 2, "remark": "演示样例" }
    ]
  }
}
```

| 字段 | 说明 |
|---|---|
| days[].calendarDate | `yyyy-MM-dd` |
| days[].dayOfWeek | 1=周一 … 7=周日（ISO；前端不用 `Date` 推算） |
| days[].isWorkday | **判定结果**（默认规则 + 例外合并后） |
| days[].defaultWorkday | 若当天无例外时的结果；供前端「回到默认」待保存态上色 |
| days[].isException | 是否来自例外表（角标用） |
| days[].dayType | 1 工作 / 2 休息；合并后的结果，即使 `isException=false` 也返回 |
| days[].remark | 例外备注，无则 `null` |
| workdayCount / restDayCount | 由服务端统计，两者之和 = 当月天数 |

**为什么不只返回例外行**：格子颜色取决于「默认规则 + 例外」两层，只给例外等于让前端重做判日，两处实现迟早不一致（且改默认规则必漏改前端）。31 行约 2KB。
**错误码**：`1001`（年月缺失或越界：年 2000~2100、月 1~12）、`1009`。

### 3.12 API-21 批量保存日历例外日

`POST /udp-aplt/team/config/calendarSave`　鉴权：**系统管理员**

**请求**

```json
{ "year": 2026, "month": 3, "days": [
  { "calendarDate": "2026-03-05", "dayType": 2, "remark": "团建" },
  { "calendarDate": "2026-03-07", "dayType": 1, "remark": null },
  { "calendarDate": "2026-03-10", "dayType": 0 }
] }
```

| 字段 | 约束 |
|---|---|
| `days` | 非空且 ≤ 62 条；同一批内 `calendarDate` 不得重复 |
| `calendarDate` | 严格 `yyyy-MM-dd`，且必须落在请求年月内 |
| `dayType` | `0` 删除该例外（回到默认）/ `1` 设为工作日 / `2` 设为休息日 |
| `remark` | 可空，≤100；空白归一为 `null` |

**响应**：保存后的**整月视图**（与 API-20 同结构），前端直接替换网格。
**事务与幂等**：整批单事务，任一校验失败则整批不写；同请求重复提交结果一致。
**语义约束（重要）**：`days` 里出现的日期才会被写/删，**未出现的日期一律不动**。前端必须只提交「变更格」；提交整月 31 格会把未改动的例外按 `dayType` 覆盖或按 0 删除。
**错误码**：

| 码 | 触发 |
|---|---|
| `1001` | `days` 为空 / >62 / `dayType` 不在 {0,1,2} / 年月越界 / 备注超长 |
| `2005` | 日期格式非法（`2026-03-32`、`2026-3-5`）、日期不存在（`2026-02-30`）、日期不在请求年月内、同批日期重复 |
| `1003` / `1009` | 非系统管理员 / 未登录 |

### 3.13 API-13 区间产能对比与预警

`POST /udp-aplt/team/capacity/summary`　鉴权：登录用户（三角色）

**请求**（`CapacityRangeDTO`，日期用字符串接收，校验在 Service，统一报 `2003` 而不是 `1001`）

```json
{ "startDate": "2026-03-01", "endDate": "2026-03-31" }
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `startDate` / `endDate` | 是 | `yyyy-MM-dd`（严格两位，`2026-3-1` 不接受）；`start ≤ end`；跨度 `≤ 366` 天 |

**响应**：`data` 为 `CapacitySummaryVO`

```json
{
  "startDate": "2026-03-01",
  "endDate": "2026-03-31",
  "dayCount": 31,
  "workdayCount": 22,
  "capacityPersonCount": 5,
  "saturationFactor": 1.20,
  "onlineExcluded": 1,
  "includedStatus": [10, 20, 30, 40],
  "taskCount": 3,
  "workload": 150.3,
  "capacity": 132.0,
  "gap": 18.3,
  "gapRatio": 13.9,
  "alertLevel": 3,
  "alertLevelDesc": "预警",
  "breakdown": [
    {
      "taskId": "1900000000000000101",
      "taskNo": "RW-20260301-001",
      "taskName": "核心交易链路改造",
      "status": 20,
      "statusDesc": "开发中",
      "workload": 40.0,
      "planStartDate": "2026-03-01",
      "planEndDate": "2026-03-31",
      "planDays": 31,
      "prodDate": "2026-03-31",
      "allocated": 40.0
    }
  ]
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| `dayCount` | int | 区间自然日数（含首尾） |
| `workdayCount` | int | 区间工作日数，由 M-04 判日，本接口不算 |
| `capacityPersonCount` | int | `P`，与 API-15 的 `items` 长度同源（同一次人员查询） |
| `saturationFactor` | number | 本次核算用的系数，页面脚注展示 |
| `onlineExcluded` | int | 本次核算用的「已投产移出」开关 |
| `includedStatus` | int[] | **本次实际计入的状态码**，前端脚注直接列，不在前端拼 |
| `taskCount` | int | 计入核算的任务数，等于 `breakdown` 长度 |
| `workload` / `capacity` / `gap` | number | 1 位小数；`gap` 正为超载、负为富余；**已排期工作量按开发工作量（功能 + 非功能 + 管控，null 按 0）计算，不取总工作量** |
| `gapRatio` | number \| null | **百分数** 1 位；`capacity = 0` 时为 `null`（前端显「—」，不显 0%） |
| `alertLevel` | int | 1 正常 / 2 提醒 / 3 预警；判定用**展示值**（`> 10.0` → 3，`> 0` → 2） |
| `alertLevelDesc` | string | 后端给的文案，前端不做码值映射 |
| `breakdown[]` | array | 计入核算的任务明细；`allocated` 之和 **严格等于** `workload`（AC-10） |
| `breakdown[].planDays` | int | 任务**完整**计划天数（仅展示参考） |
| `breakdown[].prodDate` | string | 投产日期；投产日期落在 [startDate, endDate] 内的任务才进入明细 |

**公式**：`capacity = P × W × factor`；`gap = workload − capacity`；`gapRatio = gap × 100 ÷ capacity`；`A(t) = 命中区间时取完整 workload，否则 0`（按投产日期归属，不摊分）；其中 `workload = 功能工作量 + 非功能工作量 + 管控工作量`（开发工作量）。
**错误码**：`2003`（日期缺失 / 格式错 / `S > E` / 跨度 > 366）、`1009`、`5001`。

### 3.14 API-15 人员负载

`POST /udp-aplt/team/capacity/personLoad`　鉴权：**系统管理员**（`@RequireRole(MANAGER)`，PRD §9）

**请求**：与 API-13 完全相同（`startDate` / `endDate`）。

**响应**：`data` 为 `PersonLoadVO`

```json
{
  "startDate": "2026-03-01",
  "endDate": "2026-03-31",
  "workdayCount": 22,
  "saturationFactor": 1.20,
  "personCount": 5,
  "items": [
    { "personId": "1900000000000000001", "personName": "张伟", "personType": 1, "personTypeDesc": "自有",
      "taskCount": 2, "workload": 70.0, "capacity": 26.4, "gap": 43.6, "loadRatio": 265.2,
      "alertLevel": 3, "alertLevelDesc": "预警" }
  ],
  "overloadedCount": 2,
  "idleCount": 0
}
```

| 字段 | 说明 |
|---|---|
| `items[].workload` | 按均分规则分到该人的人天合计（1 位） |
| `items[].capacity` | 个人理论产能 = `1 × W × factor` |
| `items[].gap` | `workload − capacity`，正为超载 |
| `items[].loadRatio` | **占比** = `workload ÷ capacity × 100`，百分数 1 位；`capacity = 0` 时 `null`。**不是缺口率**，与团队侧 `gapRatio` 严格区分 |
| `items[].alertLevel` | `> 110.0` → 3、`> 100.0` → 2、`≤ 100.0` → 1（`100.0` 表示负载恰好等于产能、缺口为 0，判正常） |
| `overloadedCount` | `gap > 0` 的人数 |
| `idleCount` | `workload = 0` 的人数（仅「一点活没排」，不是一个低负载阈值） |
| 排序 | 后端按 `loadRatio` 降序、同值按姓名升序；前端不重排 |
| 覆盖度 | `items` 覆盖**全部计产能人员**，没排活的人也以 `workload = 0` 出现 |

**均分规则**：任务人天在参与人之间均分，先 `FLOOR` 到 1 位再将余数全给负责人（`10.3 ÷ 2` → `5.2 + 5.1`，四舍五入会得 `10.4` 超发）。参与人不在计产能名单仍占均分份额、但不进负载表。
**错误码**：`2003`、`1003`（非系统管理员）、`1009`。

### 3.15 API-14 月度产能趋势

`POST /udp-aplt/team/capacity/trend`　鉴权：**系统管理员**（`@RequireRole(MANAGER)`，按 PRD §12 收紧，见 §2 说明）

**请求**（`TrendQueryDTO`，`months` 缺失由 `@NotNull` 报 `1001`，越界在 Service 报 `1001`）

```json
{ "months": 6, "endMonth": "2026-03" }
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `months` | 是 | 1~12 |
| `endMonth` | 否 | `yyyy-MM`；缺省为**业务时区（GMT+8）当前月** |

**响应**：`data` 为 `TrendVO`

```json
{
  "months": 6,
  "items": [
    { "month": "2025-10", "workdayCount": 23, "workload": 120.0, "capacity": 138.0, "gap": -18.0, "gapRatio": -13.0, "alertLevel": 1, "alertLevelDesc": "正常" }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `items` | 按月份**升序**，长度严格等于 `months`；无数据的月份也给一条 `workload = 0` 的记录（不留空洞，否则折线会断） |
| `items[].*` | 当月首日~末日核算的**同一套五值**，逐个复用 `CapacityCalculator`，不预聚合、不落表 |

**取数纪律**：参数快照与计产能人员名单在 12 个月里**只取一次**（`P` 与系数是当期口径、不随月份变化）；工作日数与任务切片逐月各查一次。
**错误码**：`1001`（`months` 缺失 / 越界、`endMonth` 格式错）、`1003`、`1009`。

### 3.16 API-12 里程碑临近（P1）

| 项 | 内容 |
|---|---|
| 路径 | `POST /udp-aplt/team/task/milestoneUpcoming` |
| 权限 | 登录用户（三角色均可；提醒是全员信息，不属管理视角） |
| 幂等 | 幂等（只读，无副作用） |
| 实现 | `TaskController#milestoneUpcoming` → `TaskQueryService#upcomingMilestones` |

**请求**

| 字段 | 类型 | 必填 | 约束 | 说明 |
|---|---|---|---|---|
| days | int | 否 | `0~30` | 缺省取 M-04 配置 `near_days`；`0` 表示只看今天到期 |

**响应 data**

```json
{
  "days": 7,
  "list": [
    { "taskId": "1796113401241215099", "taskNo": "RW-20261208-003", "taskName": "对账中心重构",
      "milestoneType": 2, "milestoneTypeDesc": "正式版",
      "milestoneDate": "2026-12-10", "daysLeft": 2,
      "status": 30, "statusDesc": "功能测试中" }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `days` | **实际生效**的天数（请求未传时为配置值），前端页头「未来 N 天」用它，禁止写死 |
| `milestoneType` | 1 功能测试版 / 2 正式版 / 3 投产，码值顺序即业务先后 |
| `daysLeft` | 距今天数，`0` = 今天到期 |

**口径（可判定）**

| 场景 | 行为 |
|---|---|
| 窗口 | `[今天, 今天+days]`，两端含 |
| 一任务多节点命中 | 只出一条，取日期更早者；同一天按 `ft → release → prod` |
| 状态 60 已关闭 / 80 已取消 | 不返回（SQL `NOT IN` 下推，不在内存过滤） |
| 排序 | `daysLeft` 升序 → `milestoneType` 升序 → `taskId` 升序 |
| 取数 | 三次单列 `BETWEEN` + 主键游标分批，应用层按 `taskId` 合并；不用 `OR`、不截断 |

**错误码**：`1001`（`days` 越界）、`1009`。

### 3.17 API-22 版本交付统计（P1）

| 项 | 内容 |
|---|---|
| 路径 | `POST /udp-aplt/team/task/deliveryStats` |
| 权限 | 登录用户 |
| 幂等 | 幂等（只读，无副作用） |
| 实现 | `TaskController#deliveryStats` → `TaskQueryService#deliveryStats` |

**请求**

| 字段 | 类型 | 必填 | 约束 | 说明 |
|---|---|---|---|---|
| year | int | 否 | `1970~2999` | 缺省取业务时区（Asia/Shanghai）当前年 |

**响应 data**

```json
{
  "year": 2026,
  "totalFtCount": 8, "totalReleaseCount": 6, "totalProdCount": 4,
  "buckets": [
    { "month": "2026-01", "ftCount": 0, "ftWorkload": 0.0,
      "releaseCount": 0, "releaseWorkload": 0.0, "prodCount": 0, "prodWorkload": 0.0 },
    { "month": "2026-02", "ftCount": 2, "ftWorkload": 12.5,
      "releaseCount": 1, "releaseWorkload": 9.0, "prodCount": 0, "prodWorkload": 0.0 }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `buckets` | **固定 12 条**，按月份升序，无数据补 0；前端不做分桶与补零 |
| `totalXxxCount` | 全年汇总，与桶同一次遍历产生；前端直接展示，不对桶求和 |
| `workload` | 逐任务累加后保留 **1 位小数**（任务工作量本身是 0.5 步进） |

**口径（可判定）**

| 场景 | 行为 |
|---|---|
| 分桶依据 | 三类里程碑日期各自的自然月；同一任务可落到 2~3 个不同月份 |
| 跨年 | 只统计落在 `year` 内的日期（12-31 的测试版与次年 01-05 的正式版分属两年） |
| 状态 60 / 80 | 不计入（与 API-12 同口径） |
| 去重 | 同一任务被三列同时命中时按 `taskId` 合并，每个桶只计一次 |

**错误码**：`1001`（年份越界）、`1009`。

### 3.18 API-23 ~ API-26 数据交换（M-06）

**共同约定**

| 项 | 约定 |
|---|---|
| 方法 | 全部 `POST`（ADR-005） |
| 权限 | `@RequireRole(MANAGER)`；非系统管理员 `1003` |
| 成功响应 | 二进制流：`Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`，`Content-Disposition: attachment; filename="<ascii 回退名>"; filename*=UTF-8''<百分号编码中文名>` |
| 失败响应 | **仍为 JSON + HTTP 200**：`{code, msg, data}`；`msg` 可直接展示 |
| 前端判定 | 看响应 `Content-Type` 是否含 `json`，不看 HTTP 状态（`src/utils/download.js` 已实现） |

**API-23 模板下载** — 请求空 body（允许 `{}`）；响应 2 个 sheet：「任务导入」**29 列**（与《任务详情.xls》表头同序，第 2 行起空）、「填写说明」（逐列必填与否 + 五条注意）；文件名 `任务导入模板_yyyyMMdd.xlsx`。模板由后端生成，保证表头与解析器认的列名逐字一致。

- 29 列表头：任务名称、任务编号、任务分类、任务类型、软件中心需求编号、牵头部门、牵头产品、拟定批次、任务单状态、需求项名称、产品英文名称、版本情况、实施部门名称、实施团队名称、测试版本时间、正式版本时间、投产时间、总工作量、功能工作量、非功能工作量、管控工作量、厂商功能工作量、厂商非功能工作量、分行功能工作量、分行非功能工作量、功能点数、功能测试工作量、非功能测试工作量、性能测试工作量。
- **必填列（6）**：任务名称、任务编号、总工作量、测试版本时间、正式版本时间、投产时间；其余选填。
- **任务编号**：手工填写，必填、≤24 字，创建后不可修改；**允许重复**（同一大任务下多个需求项共用编号与名称，由「需求项名称」区分），文件内重复、库内已存在均不报错。
- **任务单状态**：对应独立列 `task_sheet_status`（VARCHAR(32)，如 归档），新建/导入填写，与任务流转状态 `status`（列表/详情的「任务状态」：待开始/开发中/…/投产完成）不是同一概念；导入时该列原样写入任务单状态，不再影响 `status`（新建任务 `status` 默认待开始）。
- **计划起止日期**：模板不含（`plan_start_date`/`plan_end_date` 仍为 NOT NULL 且被产能核算使用）；未通过兼容列填写时按「计划开始 = 测试版本时间、计划结束 = 投产时间」推导。
- **兼容列（6，模板不含、导入可识别、导出会带上）**：描述、计划开始日期、计划结束日期、优先级、参与人、负责人；填写参与人时负责人必填且须在参与人之中（离场人员不可作为参与人）；不填则任务暂无负责人（`owner_person_id` 可空，迁移 `20261217110000_allow_task_owner_null.sql`）。
- **明细数值校验**：总工作量 ≥0 且 ≤9999.9、0.5 步进（允许填 0）；其余工作量列非负、≤9999999.9、最多 1 位小数（对应 `DECIMAL(8,1)`）；功能点数非负、≤99999999.99、最多 2 位小数（`DECIMAL(10,2)`）。
- **重复与幂等**：任务编号/任务名称允许重复，导入不做同名跳过、不做编号库内预查，文件内多行可共用编号与名称；`skipped` 恒为 0。重复上传同一文件会生成重复记录，由用户自行确认。

**API-24 任务导入** — 请求 `multipart/form-data`，字段名固定 `file`，.xlsx、≤5MB、有效数据行 ≤500。

```json
{ "code": 200, "msg": "导入成功",
  "data": { "fileName": "2026Q1存量任务.xlsx", "total": 200, "created": 195, "skipped": 5,
            "skippedNames": ["登录页改版"], "failed": [], "failedCount": 0 } }
```

- 行级失败：`code=2004`，`data.failed[]` 每项 `{row, column, message}`，`row` 是 **Excel 行号**（表头为 1，首条数据为 2），`created=0`（整批未写）；`failed` 最多 100 条，`failedCount` 是总数。
- 文件级失败：`code=2007`，只有 `msg` 一句话（非 xlsx / 空文件 / 缺必填列 / >500 行 / >5MB / 解析异常）。
- 写阶段参与人状态变化（离场）：`code=2004` + `data` 为 null，`msg` 提示重试。
- `skipped` / `skippedNames` 字段保留用于结构兼容，当前恒为 0 / 空数组。

**API-25 任务导出** — 请求 `TaskListQueryDTO` 子集（`scope/personId/ownerPersonId/versionDesc/status/milestoneMonth/keyword/sortBy/sortOrder/secondSortBy/secondSortOrder`），`pageNo/pageSize` 被忽略；响应单 sheet「任务」**37 列**（29 模板列在前 + 6 兼容列 + 任务状态 + 更新时间，导出文件可直接再导入；仅导出的「任务状态」列导入时忽略）；文件名 `任务导出_yyyyMMddHHmm.xlsx`；结果超 10000 行返回 `code=2004`，不静默截断。

**API-26 全量备份导出** — 请求空 body；响应 5 个 sheet：人员 / 任务（列同 API-25 导出 37 列）/ 任务参与人 / 系统配置 / 工作日历；文件名 `团队产能数据备份_yyyyMMddHHmm.xlsx`。只读快照，不承诺可回灌（不含任务 ID、不含逻辑删除数据、不含状态流转历史）。

### 3.19 API-27 ~ API-30 人员 / 任务批量操作

**共同约定**

| 项 | 约定 |
|---|---|
| 方法 | 全部 `POST`（ADR-005），JSON body |
| 权限 | `@RequireRole(MANAGER)`；非系统管理员 `1003` |
| 单次上限 | ID 去重后 ≤200 条，超出 `1001`；空列表 `1001`（「人员ID不能为空」/「任务ID不能为空」） |
| 响应 | `{ code: 200, msg, data: BatchResultVO }`，**允许部分成功**：`{ successCount, failedCount, failed: [{ id, name, code, msg }] }` |
| 前端处理 | 全部成功轻提示「已删除/编辑 N 项」；`failed` 非空弹窗逐条列出名称与原因；有成功项时刷新列表（整页删空回退一页）并清空勾选 |

**API-27 批量删除人员** — 入参 `{ personIds: [] }`。逐条处理：不存在按幂等成功；存在任务关联（`1006`）记失败明细「该人员存在关联任务，不可删除，请置为「离场」」，其余继续物理删除。前端刷新列表 + 统计卡。

**API-28 批量编辑人员** — 入参 `{ personIds: [], personType?, status?, capacityFlag? }`。只改传入的字段，未传字段保持原值；一个字段都不传返回 `1001 请至少选择一个要修改的字段`；枚举值非法 `1001`；不存在的 ID 记失败明细（`1005 人员不存在，请刷新`），存在的一次 `UPDATE ... WHERE id IN (...)` 完成。

**API-29 批量删除任务** — 入参 `{ taskIds: [] }`。逐条：存在则逻辑删除（`is_deleted=1`，不再改名）并物理删除参与关系行；不存在按幂等成功计入。

**API-30 批量编辑任务** — 入参 `{ taskIds: [], priority?, taskCategory?, taskType?, leadDeptName?, leadProductName?, plannedBatch?, implDeptName?, implTeamName? }`。只改传入字段（文本传空白表示清空）；**不含状态与任务编号**（状态由日期自动判定，编号创建后不可修改）；一个字段都不传 `1001`；优先级非法 `1001`；不存在的 ID 记 `1005 任务不存在，请刷新`。

**单条接口相关变更（同步登记）**

- `task/create`、`task/update` 入参新增必填 `taskNo`（≤24 字，可重复）与必填 `reqItemName`（需求项名称，≤200 字，手工新建/编辑表单必填；导入通道该列仍选填），并新增 22 个扩展字段（与 `team_task` 新增列同名小驼峰）；新建/编辑对 10 个明细工作量（非负、≤9999999.9、≤1 位小数）与功能点数（非负、≤99999999.99、≤2 位小数）做校验，非法返回 `2001`；任务编号与任务名称均允许重复，不再返回名称/编号重复的 `1004`。
- `task/create` 的 `members` 去掉 `@NotEmpty` 注解校验：为空时由服务层返回 `2002 参与人不能为空`；`task/update` 允许 `members` 为空（编辑导入任务沿用「暂无参与人」现状，同时清空 `owner_person_id` 与 `member_count`）。
- `task/detail`、`task/list` 返回的 `TaskVO` 新增 22 个扩展字段、`createdAt` 与 `taskSheetStatus`（任务单状态，如 归档，独立于 `status`/`statusDesc`）；`ownerPersonName` 在导入任务暂无负责人时为 `null`。
- `task/list` 查询条件：`personId` 为按参与人筛选（成员关系，负责人也算参与人），新增 `ownerPersonId` 为按负责人筛选（`team_task.owner_person_id`）；`scope=mine` 与 `personId` 同时传时取交集。`sortBy` 白名单新增 `workload`（按开发工作量 = 功能 + 非功能 + 管控 排序，与列表展示的 `devWorkload` 一致），`planStartDate` 计划区间排序按「开始日期 → 结束日期」二级排序；排序均在服务端完成后再分页。优先级已从任务列表与新建/编辑表单、批量编辑字段中下线（`TaskVO.priority` 保留，编辑接口未传 `priority` 时保持原值，新建未传默认「中」）。
- **任务列表排序扩展（v0.13）**：`task/list` 与 `exchange/taskExport` 排序字段白名单新增 `prodDate`（投产时间）；新增可选 `secondSortBy` / `secondSortOrder` 作为第二排序，用于「工作量 + 投产时间」组合排序（`secondSortBy` 须在白名单内且不能与 `sortBy` 相同，`secondSortOrder` 缺省 `asc`；非法返回 `1001`）。排序顺序为「主排序 → 第二排序 → 主键升序」，服务端分页前完成。前端任务列表「工作量」「投产时间」表头改为自定义多列排序入口：点击按 升序 → 降序 → 取消 循环，再点另一列叠加为第二排序（序号 1/2 标识先后），两列均可单独排序或组合排序。
- **任务状态按日期自动判定（v0.9，v0.11 修正边界口径）**：`status` 的 `10~50` 由 `prodDate → releaseDate → ftDate → planStartDate` 从高到低命中第一个 `< 今天`（已过完）的里程碑决定；**缺计划开始日期（可选字段，导入模板不含）时，`ftDate` 存在则提测前按 `20 开发中` 判定**（`ftDate` 也缺失时按 `10 待开始`）（**里程碑当天保持上一阶段，次日零点刷新后进入下一阶段**；都未过完为 `10 待开始`）。`task/create` 请求体不再接收 `status`（旧客户端传入忽略），新建 / 批量新建 / 导入 / 编辑落库后统一调用 `TaskStatusRefresher.refresh` 按当天重算；每日 00:00 定时与启动时全量刷新（扫描 `10~50`，可把边界日旧数据从 50 纠回 40）处理跨天。`60 已关闭 / 70 已暂停 / 80 已取消` 刷新时跳过、不覆盖。`TaskVO` 与里程碑提醒 `MilestoneItemVO` 新增可空字段 `statusHint`：当天恰为里程碑日期时返回 `今天开始` / `今天提测` / `今天交付` / `今天投产`（同日多个取最高阶段，人工状态不返回），**不改变 `status` / `statusDesc`**——例如投产当天 `status=40 已交付正式版`、`statusHint=今天投产`，不提前归为 `50 投产完成`。导出/备份模板列数不变；无数据库结构变更。
- **版本情况必填与筛选（v0.10）**：`task/create`、`task/update` 的 `versionDesc`（版本情况）改为必填，且仅接受 `有版本` / `仅配合测试` 两个值（缺失或非法返回 `1001`）；`task/list` 与 `exchange/taskExport` 新增可选查询参数 `versionDesc`（枚举值精确筛选，非法值返回 `1001`）；导入模板「版本情况」列标记为必填，空值或非两选项按行级错误返回；导入弹窗说明同步。既有 `version_desc` 为空的历史任务不自动回填，编辑保存时需补选。
- **任务编辑权限与参与人可选规则（v0.12）**：`task/update` 去掉 `@RequireRole(MANAGER)`，改为服务内判定——系统管理员可编辑任意任务；成员角色仅可编辑 **自己负责** 的任务（`team_task.owner_person_id = 当前成员 personId`），其他成员与只读用户返回 `1003 只能编辑自己负责的任务`（普通参与人仍只能经 `task/updateWorkload` 改工作量）。`task/create`、`task/update`（手工通道）参与人规则调整：`versionDesc = 仅配合测试` 时 `members` 可为空（任务可没有负责人与参与人，`ownerPersonId=null`、`memberCount=0`）；`versionDesc = 有版本` 时 `members` 必填且必须恰好一名负责人，否则返回 `2002 版本情况为「有版本」时必须指定负责人和参与人`。`task/createBatch`（导入通道）不变，导入模板不含人员列仍允许无参与人。前端：任务列表/详情「编辑」入口对系统管理员或任务负责人显示（`ownerPersonId = 当前登录成员`）；新建/编辑弹窗「仅配合测试」时放行空参与人并给出提示。
- **列表/详情展示与临界点口径修正（v0.11）**：`task/list` 返回仍为 `TaskVO`，前端将原「计划区间」列改为展示「投产时间」(`prodDate`，不再展示计划起止区间，也不按 `planStartDate` 排序)；任务详情标题卡移除「优先级」标签（`TaskVO.priority` 保留不变）；临界点状态口径改为**里程碑当天保持上一阶段、次日推进**（投产当天 `status=40`、`statusHint=今天投产`，不归为 `50`）；里程碑提醒 `MilestoneItemVO` 新增 `statusHint`（与 `TaskVO` 同口径），前端状态标签与任务列表一致（`statusHint` 非空时单标签高亮替换文案，否则普通状态标签）。无 DDL。
- **任务与需求项拆分（v0.14，2026-12-21）**：新增子表 `team_task_item`（task_id、item_name、sort_no、总工作量与全部明细工作量列、逻辑删除）；`team_task` 仅保留任务级字段与 `workload`/`func_workload`/`non_func_workload`/`control_workload` 汇总列（服务端写入），原需求项级列迁移后删除。`task/list` 一任务一行，`TaskVO` 移除 `reqItemName`、`devWorkload = 功能+非功能+管控`（任务级为各需求项之和）；`task/detail` 新增 `items: TaskItemVO[]`（`itemId/itemName/sortNo/workload/funcWorkload/nonFuncWorkload/controlWorkload/devWorkload/厂商/分行/功能点/测试工作量`），并将厂商/分行/功能点/测试工作量按需求项求和填入任务级字段（全空为 null）。`task/create`/`task/update` 入参改为 `items[]`（至少 1 项；需求项名称必填 ≤200 字、同任务不可重名；单需求项总工作量 0~9999.9 且 0.5 步进；`task/update` 带 `itemId` 更新、不带新增、未提交的原有项逻辑删除）；顶层 `workload`/`funcWorkload` 等字段废弃，任务级汇总由服务端计算；`task/create` 新建时校验任务编号未占用（`task/list` 仍允许同编号历史数据，导入按编号归并）。`task/updateWorkload` 入参改为 `{ taskId, version, items: [{ itemId, workload }] }`（只改需求项总工作量，功能/非功能/管控不变，任务总工作量自动重算）。导入：一行一个需求项，需求项名称必填；按（任务编号 + 任务名称）归并为一个任务 + 多个需求项，同组公共字段不一致/需求项重名报行级错误；库中已存在同编号任务时追加需求项（同名需求项报「同名需求项已存在」，公共字段不一致报错，不新建任务）；`ImportResultVO` 新增 `appended`（追加任务数）、`itemCreated`（写入需求项数），`created` 为新建任务数，`skipped` 恒 0。导出与备份任务 sheet 按「任务 × 需求项」展开（行数为需求项数），备份新增「任务需求项」sheet（共 6 个），`exchange/taskExport` 仍受 10000 行上限约束。

### 3.20 历史模板示例（`biz-analyst` 域，非本项目接口，待清理）

> 以下 JSON 为建库初期通用示例，与本项目 API-01（登录）**编号相同但内容无关**，一律以 3.1–3.6 为准。

#### 原示例：查询用户信息

**请求**
```http
POST /udp-aplt/biz-analyst/get/userInfo
Content-Type: application/json
```

```json
{
  "userId": 10001,
  "projectId": 88
}
```

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| userId | long | 是 | 用户 ID |
| projectId | long | 是 | 项目 ID，由前端拦截器自动补充 |
| token | string | 是 | 请求头注入，业务代码不手写 |

**响应（成功）**
```json
{
  "code": 200,
  "msg": "操作成功！",
  "data": {
    "id": 10001,
    "name": "张三",
    "roleId": 2
  }
}
```

**响应（失败示例）**
```json
{
  "code": 1001,
  "msg": "参数不合法：userId 不能为空",
  "data": null
}
```

**实现约束**
- 后端 DTO 字段加 `@NotNull` 等校验注解，入参前加 `@Valid`（`.ai/specs/backend.md` §3.1）
- 后端异常统一由 `@RestControllerAdvice` + `@ExceptionHandler` 处理为错误码
- 前端调用处必须显式判断 `res.code === 200`，非 200 展示 `res.msg`
- 前端接口函数写在 `src/api/<域>Api.js`，`import request from '@/plugins/axios.js'`

### 3.21 M-05 认证 / 账号管理 / 角色权限（全部 POST）

> 2026-12-21 认证与权限重构：账号密码登录（取代 `{role, personId}` 角色选择式登录）、多角色、权限点与角色权限配置。**全部接口 POST，参数放请求体；令牌请求头 `token`；白名单仅 `auth/login`。**

#### 认证（`/udp-aplt/team/auth`）

| 接口 | 鉴权 | 入参 | 出参 data |
|---|---|---|---|
| `POST /auth/login` | 白名单 | `{username, password}` | `{token, expiresAt, userId, username, personId, personName, roles:[{roleId, roleCode, roleName}], permissions:[...], dataScope, mustChangePwd}` |
| `POST /auth/me` | 登录 | `{}` | 同上（不含 token / expiresAt） |
| `POST /auth/changePassword` | 登录 | `{oldPassword, newPassword}` | null |
| `POST /auth/logout` | 登录 | `{}` | null |

- 登录失败/锁定/停用/绑定人员离场/无启用角色 → `1010`；令牌过期/失效/账号停用/改密或重置后旧令牌 → `1009`；强制改密时除 me/changePassword/logout 外返回 `1010`「首次登录请先修改密码」。
- 密码策略（2026-12-25 强口令升级）：8~32 位、ASCII 可见字符、须同时含大写字母、小写字母、数字和特殊字符、不得与账号名相同；系统生成的初始/临时密码统一为 16 位随机强口令；连续失败 5 次锁定 15 分钟；令牌有效期默认 12 小时，含 `ver` 令牌版本；改密/重置/停用时令牌版本 +1。
- 角色与权限每次请求按库加载：账号改角色、角色权限调整、角色停用 → 下一次请求即生效；账号停用、改密、重置 → 旧令牌立即 1009。

#### 账号管理（`/udp-aplt/team/user`，需 `account:manage`）

| 接口 | 入参 | 出参 data |
|---|---|---|
| `POST /user/list` | `{keyword, roleId, status, pageNo, pageSize}` | `{list:[{userId, username, personId, personName, personDeleted, roles:[{roleId, roleCode, roleName}], status, mustChangePwd, lastLoginAt, createdAt}], total, pageNo, pageSize}` |
| `POST /user/create` | `{username, password?, personId?, roleIds:[...], remark?}` | `{userId, username, initialPassword}`（password 留空时返回随机初始密码，仅此一次；指定密码时 initialPassword=null；`personId` 只可绑定在岗自有人员，外援 1001） |
| `POST /user/updateRoles` | `{userId, roleIds:[...]}` | `roles[]`（多选全量替换；允许空数组清空角色，null 报 1001；变更后仍须满足至少一个可管理账号） |
| `POST /user/delete` | `{userId}` | null（物理删除 `team_user` 与 `team_user_role`，释放账号名与人员绑定；禁删当前登录账号 1001、不存在 1004、删后无可管理账号 1001 回滚） |
| `POST /user/resetPassword` | `{userId}` | `{userId, tempPassword}`（一次性返回，强制改密，令牌版本 +1） |
| `POST /user/setStatus` | `{userId, status}` | null（不能停用自己；停用时令牌版本 +1） |
| `POST /user/batchCreate` | `{}` | `{created, accounts:[{username, personName, initialPassword}]}`（为未绑定账号的**在岗自有**人员创建 member 账号，外援不建号） |
| `POST /user/stats` | `{}` | `{total, enabledCount, disabledCount, mustChangePwdCount}`（账号管理页概览卡片；全部账号口径，不随列表筛选变化） |
| `POST /user/bindPerson` | `{userId, personId?}` | null（修改账号绑定人员；`personId` 留空表示解绑；只能绑定**在岗自有**且未被其他账号绑定的人员，人员不存在/离岗/外援 1001「外援人员不能绑定账号，请选择自有在岗人员」、已被其他账号绑定 1004；绑定关系未变化时幂等返回 200；关联人员信息随下一次请求的快照即时生效，不改令牌版本） |

#### 角色权限（`/udp-aplt/team/role`）

| 接口 | 鉴权 | 入参 | 出参 data |
|---|---|---|---|
| `POST /role/list` | `role:manage` | `{}` | `[{roleId, roleCode, roleName, description, isSystem, dataScope, dataScopeDesc, status, sortNo, userCount, permCount}]` |
| `POST /role/detail` | `role:manage` | `{roleId}` | `{roleId, roleCode, roleName, description, isSystem, dataScope, status, permissionCodes:[...]}` |
| `POST /role/permissionTree` | `role:manage` | `{}` | `[{groupCode, groupName, permissions:[{permCode, permName, description}]}]`（6 组 19 个） |
| `POST /role/create` | `role:manage` | `{roleCode, roleName, description, dataScope, permissionCodes:[...]}` | RoleDetailVO |
| `POST /role/update` | `role:manage` | `{roleId, roleName, description, dataScope, permissionCodes:[...]}` | null（manager 拒绝 1001；权限全量重建） |
| `POST /role/setStatus` | `role:manage` | `{roleId, status}` | null（内置角色 1001；有账号绑定 1001） |
| `POST /role/delete` | `role:manage` | `{roleId}` | null（内置角色 1001；有账号绑定 1001） |
| `POST /role/options` | 登录 | `{}` | `[{roleId, roleCode, roleName, isSystem}]`（启用角色精简列表，供账号页角色多选） |

- 权限点（19 个可配置 + 虚拟 `auth:login`）：`task:view/create/update/delete/status/workload`、`milestone:view`、`delivery:view`、`capacity:view/load:view/trend:view`、`person:view/manage`、`exchange:import/export/backup`、`config:manage`、`account:manage`、`role:manage`。
- 内置角色：`manager`（全权锁定）、`team_leader`（初始全权可调）、`member`（8 个权限点，OWN）、`viewer`（5 个只读权限点，OWN）。
- 保护规则：`manager` 权限锁定；内置角色不可删/停用/改编码；有账号绑定的自定义角色不可停用/删除；任何变更后须仍存在启用账号同时拥有 `account:manage` 与 `role:manage`（1001）；不能停用自己。
- 业务接口权限点：各业务 Controller 方法以 `@RequirePermission(PermissionCodes.xxx)` 声明（`ControllerPermissionAnnotationTest` 架构扫描强制）；原 `@RequireRole` / `RoleInterceptor` 已移除。
- 数据范围：`ALL` 可操作任意任务；`OWN` 编辑限本人负责的任务、状态流转与调整工作量限本人参与的任务（与改造前行为等价）。

### 3.22 M-08 条线管理（全部 POST，`/udp-aplt/team/line`）

> 2026-12-21 条线（评价维度）管理：7 条预置维度、自有全员参评（在岗自有且非团队负责人/请假/离场，不含外援）、自然年周期、主观评价 + 加减分记录、贡献度排名、年度规则配置与证明图片。全部 POST，参数放请求体，令牌请求头 `token`。排名查看仅需登录；写操作按权限点 + 服务端身份/数据范围双重校验。

| 接口 | 权限 | 入参 | 出参 data |
|---|---|---|---|
| `POST /line/overview` | 登录 | `{year?, periodType?, periodNo?, lineId?}` | `{year, periodType, periodNo, periodLabel, currentYear, readonly, setting, lines:[...], selectedLine:{...,canScore,rows:[...]}, participants:[...]}`（周期：`periodType` 缺省 `YEAR`，`QUARTER` 配 `periodNo` 1~4、`MONTH` 配 `periodNo` 1~12；按周期内有效加减分记录排名；历史周期 `readonly=true` 且 `canScore=false`） |
| `POST /line/comprehensiveRanking` | 登录 + 角色 manager/team_leader/viewer（团队成员 1003） | `{year?, periodType?, periodNo?}` | `{year, periodType, periodNo, periodLabel, currentYear, rankingMode, readonly, setting, formulaText, ruleSummary, rows:[{rank,personId,personName,subjectiveRank,subjectivePoints,lineAvgRank,lineAvgPoints,compositeIndex,compositePoints,breakdown:[{lineId,lineName,deleted,rank,points,score,hasSelfAdd}],lineLeader,leaderLineNames}], waiting:[{personId,personName,totalScore,lineAvgRank,lineAvgPoints,lineLeader,leaderLineNames}]}`（`rankingMode=RANK` 名次加权：`综合指数 = 主观评价名次 × 主观名次权重% + 条线平均名次 × 条线名次权重%`，越小越靠前；`rankingMode=POINT` 加权分数：`综合得分 = 主观得分 × 主观权重% + 条线平均得分 × 条线权重%`，越大越靠前，得分 = 参评人数 n − 名次 + 1（第 1 名 n 分、第 2 名 n−1 分），`n` 为当期全部参评人数；两种模式同时返回名次与得分字段；条线名次为每条有效条线内按条线积分排名（与 `/line/overview` 一致），`lineAvgRank/lineAvgPoints` 为全部有效条线算术平均（2 位小数）；主观名次优先取 `team_line_eval_rank` 已保存排名，整周期无排名时按主观分降序兜底（同分并列），仍无名次则进入 `waiting`；周期口径同 `/line/overview`；历史周期 `readonly=true`） |
| `POST /line/create` | `line:manage` + manager | `{lineName, leaderPersonId?, description?}` | `{lineId}` |
| `POST /line/update` | `line:manage` + manager | `{lineId, lineName, leaderPersonId?, description?}` | null |
| `POST /line/delete` | `line:manage` + manager | `{lineId}` | null（逻辑删除，幂等） |
| `POST /line/settingGet` | 登录 | `{year?}` | SettingVO（含 `rankingMode/rankingModeDesc`、`dimensionRuleSummary`/`comprehensiveRuleSummary`/`formulaText`/`availableYears`/`readonly`） |
| `POST /line/settingSave` | `line:manage` + manager | `{year?, rankingMode?, subjectiveWeight, objectiveWeight, objectiveBaseScore, tieMode, tieBreakers[]}` | SettingVO（仅当前年度可改；`rankingMode` 取 RANK/POINT，缺省 RANK） |
| `POST /line/perfGet` | 登录 | `{lineId, year?}` | `LinePerfVO{lineId, statYear, readonly, indicators:[{indicatorName,targetText,description}], rules:[{ruleName,ruleDesc}]}`（按条线+年度；未配置时为空列表；历史年度 `readonly=true`） |
| `POST /line/perfSave` | `line:manage` + manager | `{lineId, year?, indicators:[{indicatorName,targetText?,description?}], rules:[{ruleName,ruleDesc}]}` | `LinePerfVO`（仅当前年度可改；整体覆盖；指标与规则各≤10 条、名称不重名；仅展示与人工加减分参考，不自动计分；已删除条线 1001） |
| `POST /line/evaluationOverview` | `line:record:view` + (team_leader 或 manager) | `{year?, periodType?, periodNo?}` | `EvaluationOverviewVO{year,periodType,periodNo,periodLabel,currentYear,readonly,setting,participantCount,evaluatedCount,pendingCount,members:[{personId,personName,score,evaluatedAt,evaluatorName,remark,evaluationCount,self,canEvaluate,rankNo}]}`（`rankNo` 为该周期已保存名次，未保存为 null；返回按名次升序、同名利并列、未保存成员排在最后）（全部参评成员；周期内最新评价为当前主观分；历史周期只读且 `canEvaluate=false`；本人行 `self=true` 不可自评） |
| `POST /line/evaluationList` | `line:record:view` + (team_leader 或 manager) | `{year?, periodType?, periodNo?, evaluateeName?, evaluatorName?, startTime?, endTime?, pageNo?, pageSize?}` | `PageResult<EvaluationVO>`（按评价时间归属周期过滤；仅管理员/团队负责人可查看全部评价记录） |
| `POST /line/evaluationRankSave` | `line:evaluate` + (team_leader 或 manager) | `{year?, periodType?, periodNo?, items:[{personId, rankNo}]}` | null（仅当前周期可保存，历史周期 1001；必须恰好覆盖全部当前参评成员；`rankNo` 为 1~参评人数整数，允许并列；整体覆盖保存） |
| `POST /line/evaluationCreate` | `line:evaluate` + (team_leader 或 manager) | `{evaluateePersonId, score, remark?, requestId?}` | `EvaluationVO`（年度/时间由服务端生成；不可自评；管理员无绑定人员时 `evaluatorPersonId=null`、`evaluatorName=系统管理员`） |
| `POST /line/scoreRecordList` | `line:record:view` | `{year?, lineId?, memberName?, status?, selfAddOnly?, includeDeletedLine?, startTime?, endTime?, pageNo?, pageSize?}` | `PageResult<ScoreRecordVO>`（含证明、撤销信息、`revocable`；`includeDeletedLine` 仅管理员/团队负责人） |
| `POST /line/scoreRecordCreate` | `line:score` | `{lineId, memberPersonId, direction(1加/2减), amount, reason, proofText?, proofFileIds?[], requestId?}` | `ScoreRecordVO`（管理员/团队负责人可就任意有效条线加减分，其他角色仅本人负责的有效条线；本人仅可加分，证明选填；无绑定人员者仅文字证明） |
| `POST /line/scoreRecordRevoke` | `line:score` | `{recordId, reason}` | null（仅当前年度有效记录；管理员/团队负责人可撤销任意有效条线，其他角色仅本维度合格负责人） |
| `POST /line/proofUpload` | `line:score`（multipart `file`） | 图片（jpg/jpeg/png/webp，≤5MB） | `{fileId, fileName, contentType, size}`（提交加减分时按 `proofFileIds` 绑定） |
| `POST /line/proofFile` | `line:record:view` | `{fileId}` | 二进制 image/*（按绑定记录的数据范围校验） |

- 年度参数：缺省当前自然年；仅允许 2026 至当前年；历史年度 `readonly=true` 且所有写接口拒绝。
- 周期参数（2026-12-23 新增）：`periodType` = `YEAR`（默认，自然年）/ `QUARTER`（自然季度 1~4）/ `MONTH`（自然月 1~12），`periodNo` 缺省取当前年当前期或历史年末期；不允许未来周期（1001）。加减分按 `occurred_at`、主观评价按 `evaluated_at` 归属周期；主观评价/加减分始终按提交时刻归属当前周期，历史周期只读。
- 分数全部 `DECIMAL(5,2)`、最多 2 位小数：主观分 0.00–100.00、单次加减分 0.01–20.00、基础分 0.00–100.00；贡献度 HALF_UP 保留 2 位，排名按展示值比较。
- 客观得分 = `min(100, max(0, 基础分 + 条线积分合计))`；贡献度 = `主观分 × 主观权重/100 + 客观得分 × 客观权重/100`；主观权重 > 0 且无评价者进入「待评价」不排名。
- 同分按年度配置的 `tieBreakers`（`RECENT_RECORD_TIME` / `SUBJECTIVE_SCORE`）依次比较，仍同分并列；`tieMode=COMPETITION` 占位、`DENSE` 不占位。
- 条线负责人不是登录角色：按当前登录人 `personId` = 有效维度负责人且该人员具备参评资格实时判定；团队负责人由 auth 的 `team_leader` 角色判定；系统管理员与团队负责人可就任意有效条线加减分与撤销，主观评价独立页 `/line/evaluation` 仅这两类角色可访问；所有写操作服务端强制校验，越权 1003。
- 新增权限点 4 个（共 23 个可配置）：`line:record:view`、`line:evaluate`、`line:score`、`line:manage`；默认授予 team_leader（三项：`line:record:view`/`line:evaluate`/`line:score`，2026-12-23 追加）、member（`line:record:view`/`line:score`），manager 隐式全权，viewer 无。迁移 `20261222180000_create_team_line.sql` 建 5 表（含证明图片表）并预置 7 条维度；`20261223120000_grant_team_leader_line_score.sql` 补授团队负责人加减分权限。

### 3.23 运维健康检查（免鉴权白名单）

| 接口 | 权限 | 入参 | 出参 data |
|---|---|---|---|
| `POST /udp-aplt/team/health` | 免鉴权（与 `auth/login` 同在白名单） | `{}` | `{status:"UP"}`（执行 `SELECT 1` 验证数据源，不读取业务数据） |

> 供部署脚本与监控探针使用；不受管理员首次改密影响。

## 4. 错误码字典

| 码 | 含义 | 前端处理 | 后端处理 |
|---|---|---|---|
| `200` | 成功 | 使用 `res.data` | 正常返回 |
| `1009` | 登录态失效 / TOKEN 验证失败 | 拦截器统一跳转登录 | 认证拦截器统一返回 |
| `1010` | 登录失败（账号或密码错误 / 锁定 / 停用 / 人员不可用 / 未分配角色 / 首次登录需改密） | 展示 `msg`；登录页提示，首次登录跳改密页 | 登录与认证拦截器返回 |
| `1014` | 用户不能同时为分析师和审批员 | 登录/守卫层提示 | 角色校验返回 |
| `1001` | 参数不合法 | 展示 `msg` | `@Valid` 校验失败返回 |
| `1003` | 当前角色无权限 | 展示 `msg` | 服务端权限校验返回 |
| `1004` | 业务对象重复 | 展示 `msg` | 人员姓名唯一校验返回（任务编号/任务名称已不唯一，不再触发） |
| `1005` | 业务对象不存在 | 展示 `msg` | 主键查询失败返回 |
| `1006` | 人员存在关联任务不可删除 | 展示 `msg` | 删除人员前校验返回 |
| `2001` | 任务状态或取值不合法 | 展示 `msg` | 状态机 / 工作量 / 日期校验返回 |
| `2002` | 参与人配置不合法 | 展示 `msg` | 任务参与人校验返回 |
| `2003` | 统计区间不合法 | 展示 `msg` | 日期缺失 / 格式错 / `S>E` / 跨度 > 366 天 |
| `2004` | 导入文件校验失败（附行级原因） | 弹窗列 `data.failed`（行号/列/原因），保留「重新上传」；导出超 10000 行时只展示 `msg` | 行级校验不过 / 写阶段参与人状态变化 / 导出超上限 |
| `2005` | 日历日期或类型不合法 | 展示 `msg` | 日期不存在 / 越界 / 同批重复 |
| `2006` | 数据已被他人修改，请刷新 | 提示并让用户刷新 | 乐观锁版本不匹配 |
| `2007` | 导入文件不可用（文件级，一句话） | 只展示 `msg`，不列行 | 非 xlsx / 空文件 / 缺必填列 / >500 行 / >5MB / 解析异常 |
| `5001` | 系统内部错误 | 展示 `msg`（后端回显异常信息） | 全局异常处理器返回 |
| 其他非 200 | 业务失败 | 一律 `this.$message.error(res.msg)` | 返回有业务含义的码与 msg |

> 前端不对 `code` 硬编码大量业务分支，仅识别上表关键码；新增业务错误码保持「非 200 展示 msg」策略。

## 5. 数据模型（接口层）

| 模型 | 字段 | 说明 |
|---|---|---|
| `XxxRequest` / `XxxDTO` | 入参字段 | 后端接收 DTO，字段使用包装类型，不设默认值 |
| `XxxVO` | 出参字段 | 后端返回视图对象；前端不定义 TS 类型，直接按 `res.data` 使用 |

## 6. 变更记录

| 版本 | 日期 | 变更内容 | 人 |
|---|---|---|---|
| v0.1 | `待填写` | 基于前后端规范初始化契约 | AI 辅助生成 |
| v0.2 | 2026-12-07 | 补登记 API-20/21；新增 §3.9–§3.12（配置与日历 4 条）；错误码补 `2001/2002/2003/2005/2006` | AI 辅助生成 |
| v0.3 | 2026-12-08 | 回填 §3.13–§3.15（API-13/15/14 产能 3 条）；`2003` 触发条件补「缺失 / 格式错 / 跨度 > 366」；历史模板段改为 §3.16 | AI 辅助生成 |
| v0.4 | 2026-12-08 | 新增 §3.16（API-12 里程碑临近）、§3.17（API-22 版本交付统计）；**版本交付统计由 API-20 改号 API-22**（API-20 已被 M-04 日历占用）；§2 清单同步；历史模板段改为 §3.18 | AI 辅助生成 |
| v0.5 | 2026-12-08 | M-06 落地：登记 API-23~26（`exchange/*` 4 条）；新增 §3.18 详情卡与「二进制成功 / JSON 失败」判定约定；§4 补 `2004` / `2007`；历史模板段改为 §3.19 | AI 辅助生成 |
| v0.6 | 2026-12-17 | 任务编号人工化 + 模板 29 列 + 批量操作：登记 API-27~30（人员/任务 `batchDelete`/`batchUpdate`），新增 §3.19；§3.18 模板/导出/备份列数改写；§2 补说明；历史模板段改为 §3.20 | AI 辅助生成 |
| v0.7 | 2026-12-17 | 任务编号/名称取消唯一约束（迁移 `20261217120000_drop_task_no_name_unique.sql`）：§3.18 重复与幂等改写、API-10/API-29 去改名、§2 说明补充；新建/编辑明细数值校验与新建表单全字段登记 | AI 辅助生成 |
| v0.8 | 2026-12-17 | 任务单状态与任务状态拆分（迁移 `20261217130000_add_task_sheet_status.sql`）：§3.18 任务单状态改独立列 `task_sheet_status`；导出/备份 36→37 列（新增仅导出「任务状态」）；任务状态 50 文案「投产完成」；任务列表/详情流转按钮移除 | AI 辅助生成 |
| v0.9 | 2026-12-17 | 任务状态按日期自动判定：`task/create` 移除 `status` 入参；写入后刷新 + 每日/启动全量刷新；`TaskVO` 新增 `statusHint`；`60/70/80` 不覆盖；无 DDL | AI 辅助生成 |
| v0.10 | 2026-12-17 | 版本情况必填与筛选：`versionDesc` 必填且仅 `有版本 / 仅配合测试`；`task/list` 与导出新增 `versionDesc` 筛选参数；导入模板该列改为必填并校验选项 | AI 辅助生成 |
| v0.11 | 2026-12-17 | 临界点口径修正（当天保持上一阶段、次日推进，投产当天不归 50）；`MilestoneItemVO` 新增 `statusHint`；列表改展示投产时间、详情移除优先级标签（前端展示变更，接口字段不变） | AI 辅助生成 |
| v0.12 | 2026-12-17 | 任务编辑权限：`task/update` 允许任务负责人（成员角色）编辑自己负责的任务，其他成员/只读 1003；`仅配合测试` 任务可无负责人与参与人，`有版本` 手工新建/编辑必须有参与人且恰好一名负责人（2002） | AI 辅助生成 |
| v0.13 | 2026-12-17 | 任务列表排序：白名单新增 `prodDate`，新增 `secondSortBy`/`secondSortOrder` 支持「工作量 + 投产时间」组合排序；前端表头支持多列排序切换与序号标识 | AI 辅助生成 |
| v0.14 | 2026-12-21 | **任务与需求项拆分**：新增 `team_task_item` 子表（迁移 `20261221150000_split_task_items.sql`）；`task/list` 一任务一行、`TaskVO` 移除 `reqItemName`、`devWorkload/workload/func/nonFunc/control` 为需求项汇总；`task/detail` 新增 `items[]`（含各需求项开发工作量）及厂商/分行/功能点/测试汇总；`task/create`/`task/update` 改传 `items[]`（至少 1 项、需求项名称必填、任务级工作量只读汇总）；`task/updateWorkload` 改为按需求项提交 `items[{itemId, workload}]`；导入按任务编号+名称归并、已有任务追加需求项、同名需求项/公共字段不一致报错，需求项名称必填；导出/备份任务 sheet 按任务×需求项展开，备份新增「任务需求项」sheet；`ImportResultVO` 新增 `appended`/`itemCreated`，`created` 为新建任务数 | AI 辅助生成 |
| v0.15 | 2026-12-21 | **重构登录与权限（M-05）**：`auth/login` 改为账号密码并返回 `roles[]/permissions[]/dataScope/mustChangePwd`；新增 `auth/me`、`auth/changePassword`、`auth/logout`；新增账号管理 `user/*` 6 条、角色权限 `role/*` 8 条（§3.21）；错误码新增 `1010`；`@RequireRole` 改为 `@RequirePermission` 权限点校验，白名单仅 `auth/login`（`person/list` 移出）；迁移 `20261222100000_create_team_auth.sql` 建 4 表与内置角色权限 | AI 辅助生成 |
| v0.16 | 2026-12-21 | **账号管理优化**：新增 `POST /user/stats`（账号管理页概览卡片：总数/启用/停用/待改密）；新增 `POST /user/bindPerson`（已建账号改绑/解绑人员，仅可绑在岗且未被其他账号绑定的人员）。纯增量，不改既有接口 | AI 辅助生成 |
| v0.21 | 2026-12-23 | **综合排名支持周期**：`POST /line/comprehensiveRanking` 入参增加 `periodType/periodNo`，出参增加 `periodType/periodNo/periodLabel`，按周期过滤有效加减分与主观评价（规则仍按年度配置） | AI 辅助生成 |
| v0.31 | 2026-12-25 | **外援不建账号**：`POST /user/batchCreate` 取数口径收紧为「未绑定账号的在岗自有人员（`person_type=1`）」；`POST /user/create`、`POST /user/bindPerson` 绑定人员校验增加自有类型限制，外援返回 `1001`「外援人员不能绑定账号，请选择自有在岗人员」；前端账号页人员下拉与文案同步收紧。无接口形态变更、无表结构变更；存量外援账号清理脚本 `database/team_user_20261225_remove_outsource_accounts.sql` | AI 辅助生成 |
| v0.30 | 2026-12-25 | **账号删除与角色清空**：新增 `POST /user/delete` 物理删除账号并同事务清理 `team_user_role`，释放账号名与人员绑定，保护当前登录账号与最后一个可管理账号（1001 回滚）、不存在 1004；`POST /user/updateRoles` 允许 `roleIds: []` 清空角色（null 仍 1001），空角色账号维持 1010 禁止登录，新建账号仍要求至少 1 个角色；前端账号列表新增「删除」确认弹窗与空角色警示。无数据库迁移 | AI 辅助生成 |
| v0.29 | 2026-12-25 | **账号管理强口令与批量建号姓名拼音**：密码策略升级为 8~32 位 ASCII 且必须同时包含大写字母、小写字母、数字和特殊字符（系统生成的初始/临时密码统一 16 位随机强口令）；`POST /user/batchCreate` 生成的账号名改为姓名小写全拼、重名追加 `01`/`02`…，多音姓氏按内置姓氏字典优先、不可转时回退 `u+personId`；内置静态拼音码表实现，无新增第三方依赖 | AI 辅助生成 |
| v0.28 | 2026-12-24 | **条线管理仅自有人员参与**：参评成员口径收紧为「自有（`person_type=1`）∩ 在岗 ∩ 非团队负责人」，外援不进入排名、评价/加减分候选与条线负责人候选；`line/lineCreate`、`line/lineUpdate` 的负责人入参拒绝外援（1001「外援人员不能担任条线负责人」）；`/line/overview` 的 `participants` 与 `/line/evaluationOverview` 的 `members` 均按新口径返回 | AI 辅助生成 |
| v0.27 | 2026-12-23 | **综合排名支持加权分数口径**：`team_line_setting` 新增 `ranking_mode`（迁移 `20261223200000_add_line_setting_ranking_mode.sql`，默认 RANK）；`settingSave` 接受 `rankingMode`（RANK 加权名次 / POINT 加权分数），`settingGet` 返回 `rankingMode/rankingModeDesc`；`comprehensiveRanking` 返回 `rankingMode` 及 `subjectivePoints/lineAvgPoints/compositePoints`、`breakdown[].points`、`waiting[].lineAvgPoints`；POINT 模式下得分 = 参评人数 n − 名次 + 1（第 1 名 n 分、第 2 名 n−1 分），综合得分越大越靠前，公式/规则摘要随口径切换 | AI 辅助生成 |\n| v0.26 | 2026-12-23 | **任务参与人增加「开发任务」**：`task/create`、`task/update` 的 `members[]` 增加选填字段 `devTask`（≤500 字，trim 后存储）；`task/detail` 等返回的 `members[]` 增加 `devTask`；迁移 `20261223180000_add_task_member_dev_task.sql` 为 `team_task_member` 增加 `dev_task VARCHAR(500)`；任务详情参与人列表移除「在岗状态」列并展示「开发任务」，编辑弹窗成员选择器支持逐人填写开发任务 | AI 辅助生成 |\n| v0.25 | 2026-12-23 | **综合排名改为名次加权（不再用分计算）**：`POST /line/comprehensiveRanking` 出参改为 `subjectiveRank/lineAvgRank/compositeIndex/breakdown[rank,score]`，`waiting` 增 `lineAvgRank`、去 `objectiveScore`；综合指数 = 主观名次×主观名次权重% + 条线平均名次×条线名次权重%（越小越靠前），条线积分仅用于条线内名次、主观分仅用于无排名时兜底；`formulaText/ruleSummary` 同步更新，配置页权重文案改为「主观名次权重 / 条线名次权重」 | AI 辅助生成 |
| v0.24 | 2026-12-23 | **主观评价成员拖拽排名**：新增 `POST /line/evaluationRankSave`（仅当前周期、仅管理员/团队负责人，允许并列名次，整体覆盖）；`/line/evaluationOverview` 的 `members` 增加 `rankNo` 并按名次排序；迁移 `20261223160000_create_line_eval_rank.sql` 新增 `team_line_eval_rank`；主观评价嵌入条线排名（旧 `/line/evaluation` 重定向 `/line?view=evaluation`） | AI 辅助生成 |
| v0.23 | 2026-12-23 | **条线绩效指标与积分规则（展示用）**：新增 `POST /line/perfGet`（全员可读）与 `POST /line/perfSave`（仅当前年度、仅系统管理员，整体覆盖，指标/规则各≤10 条）；`POST /line/overview` 的 `selectedLine` 增加 `perf`；迁移 `20261223140000_create_line_perf.sql` 新增 `team_line_indicator`、`team_line_score_rule`（按条线+年度，仅作展示与人工加减分参考）；左侧菜单父级名称恢复「条线管理」 | AI 辅助生成 |
| v0.22 | 2026-12-23 | **综合排名对团队成员隐藏**：`POST /line/comprehensiveRanking` 收紧为 manager / team_leader / viewer 角色，团队成员返回 1003；前端菜单与路由同步对 `member` 隐藏/重定向 | AI 辅助生成 |
| v0.20 | 2026-12-23 | **条线统计周期（月度/季度/年度）**：`line/overview` 按 `periodType/periodNo` 过滤有效加减分与主观评价并返回 `periodLabel`，历史周期只读且不可加减分；新增 `POST /line/evaluationOverview`（全部参评成员 + 周期内当前主观分/评价次数/评分人/备注/`self`/`canEvaluate`）；`line/evaluationList` 支持周期过滤；周期解析统一 `LinePeriod` | AI 辅助生成 |
| v0.19 | 2026-12-23 | **条线模块页面与权限重构**：主观评价独立页 `/line/evaluation`（仅 manager/team_leader 可访问，接口同步收紧）、排名总览改名「条线排名」、记录中心移除评价页签；管理员与团队负责人可就任意有效条线加减分与撤销（迁移 `20261223120000_grant_team_leader_line_score.sql`）；新增免鉴权 `POST /health` | AI 辅助生成 |
| v0.18 | 2026-12-23 | **管理员主观评价开放**：`POST /line/evaluationCreate` 权限由 team_leader 放宽为 team_leader 或 manager；迁移 `20261223100000_allow_manager_evaluation.sql` 放开 `team_line_evaluation.evaluator_person_id` 为空 | AI 辅助生成 |
| v0.17 | 2026-12-21 | **M-08 条线管理**：新增 14 条 `line/*` 接口（维度总览/综合排名/维度增改删/年度规则/主观评价/加减分与撤销/证明图片），新增 4 个权限点（共 23 个），新增迁移 `20261222180000_create_team_line.sql`（5 表 + 7 条预置维度 + 权限种子）；人员状态扩展「请假(3)」 | AI 辅助生成 |
