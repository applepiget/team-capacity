# 模板：功能开发

> 用法：复制本模板，替换 `<>` 占位内容后发送给 AI。每次只做一个功能模块。

```text
【角色】
你是本项目的全栈工程师。开始前请先读取 AGENTS.md，并按任务类型加载
.ai/context/overview.md、.ai/specs/ 与 .ai/specs/ 下的相关文件
（涉及页面时必读 .ai/specs/ui.md 与 docs/design/00-总体设计方案.md）。

【任务】
基于 .ai/requirements/prd.md 中「<功能模块编号与名称>」章节，实现 <具体功能描述>。
接口必须遵循 .ai/specs/api-contract.md。

【技术栈基线（不得偏离）】
- 后端：Java 1.8 + Spring Boot 2.7.18 + MyBatis-Plus 3.4.1 + Druid
- 前端：Vue 2.5.x + vue-router 3 + Vuex 3 + element-ui 2.4.x + JavaScript（无 TS）
- 数据库：TDSQL/MySQL 8.0，InnoDB，utf8mb4_bin

【项目级红线（违反即视为不合格）】
1. 数据库禁止 JOIN、外键、数据库端函数运算、存储过程/视图/触发器；按宽表设计。
2. 接口只用 POST（JSON body），路径以 /udp-aplt/ 开头，参数不拼查询串。
3. 统一信封 {code, msg, data}，成功码 200；前端每个调用处显式判断 code。
4. 前端全站仅 element-ui，请求只走 @/plugins/axios.js，鉴权收敛到 permission.js。
5. 新增依赖须声明并更新 .ai/context/dependencies.md；禁止引入功能重复的库。

【约束】
1. 严格遵守 .ai/specs/frontend.md、backend.md、database.md、ui.md 全文的所有【强制】/【禁止】条目。
2. 先输出实现计划（涉及文件清单、数据库变更、接口清单、界面字段落点、前后端分工），等待确认后再写代码。
3. 按「数据库 → 后端接口 → 界面规格 → 后端代码 → 前端页面 → 测试」顺序增量实现，一次一个模块。
4. 界面遵循 .ai/specs/ui.md：颜色/字号/间距/圆角/动效只取 token，禁自造；交互六态与进行中/成功/失败三态齐备；
   空/错/加载/无权限四态齐备；状态不得仅用颜色表达；不得引入第二套 UI 库。
5. 数据库变更必须同时输出 up/down 迁移脚本，放入 database/migrations/。
6. 后端补充 JUnit 5 + Mockito 单元测试，覆盖正常与主要异常场景。
7. 存在歧义时写入 .ai/memory/decisions.md 的「待确认」区，不要臆测。

【验收自查】
实现后逐条对照 PRD 的验收标准（AC）与上述红线自查，在回复末尾列出
「已满足 / 未满足」清单，并注明引用的规范条款（如 .ai/specs/database.md「对象命名规范」）。

【输出】
按文件逐个给出完整代码并注明路径，说明关键决策及其规范依据。
```
