# 通用约定

> 跨前后端的团队通用约定。各语言的具体命名与格式**以专项规范为准**：
> Java 见 `.ai/specs/backend.md`，前端见 `.ai/specs/frontend.md`。

## 编码与格式

| 项 | 约定 | 来源 |
|---|---|---|
| 字符集 | UTF-8 无 BOM，JVM 启动参数 `-Dfile.encoding=UTF-8` | backend.md §1.1 / §6.1 |
| 换行符 | Unix（LF），不使用 Windows 格式 | backend.md §1.3 |
| Java 缩进 | 4 空格，禁 Tab；单行不超过 120 字符 | backend.md §1.3 |
| 前端缩进 | 2 空格；字符串单引号；语句末尾分号 | frontend.md §9 |
| 时区 | 国内 JVM 以 GMT+08:00 为准，`-Duser.timezone=GMT+8`；禁三字母时区 ID | backend.md §6.3 |

## 命名（按语言分别遵守）

- **Java**：类名 UpperCamelCase，方法/变量 lowerCamelCase，常量全大写下划线；POJO 布尔属性不加 `is` 前缀；包名全小写单数。详见 backend.md §1.1。
- **前端**：`.vue` 组件大驼峰，API 文件 `<域>Api.js`，工具文件小驼峰，常量全大写下划线。详见 frontend.md §3。
- **数据库**：全小写字母+数字+下划线，禁拼音，长度 ≤ 32。详见 database.md「对象命名规范」。
- 变量/函数/组件命名一律英文，禁止拼音缩写；中文仅用于注释与文案。

## Git 约定

- **分支**：`feature/<模块>-<简述>`、`fix/<简述>`、`release/<版本>`。
- **提交信息**：Conventional Commits，格式 `type(scope): description`。
  - 常用 type：`feat` `fix` `docs` `refactor` `test` `chore`
  - 示例：`feat(user): 新增用户信息查询接口`
- 破坏性数据库变更必须在 PR 中说明并人工审批。

## 依赖管理

- 新增依赖须显式声明（前端写入 `package.json`，后端写入 `pom.xml`），禁止依赖传递依赖偶然可用。
- 禁止引入功能重复的库（如已有 element-ui 不再引入第二套 UI；已有 Hutool 不再引入同类工具）。
- 新增依赖必须更新 `.ai/context/dependencies.md` 并在 PR 说明理由。
- 死代码、已注释不用的依赖应及时清理。

## 注释与文档

- 代码注释使用中文，说明「为什么」而非「做了什么」。
- Java 类/属性/方法用 Javadoc（`/** */`），抽象方法、枚举字段必须有注释；`TODO`/`FIXME` 注明标记人与时间。
- 前端复杂业务与非显而易见逻辑必须注释；URL 模板加中文说明接口用途。
- 对外接口、公共函数必须包含文档注释。

## 测试约定

- 后端使用 JUnit Jupiter 5.9.1 + Mockito 4.0.0；新增 Service 核心逻辑须有单元测试。
- 测试用例命名说明场景与预期，如 `shouldReturn401WhenTokenExpired`。
- 每个功能实现后补充或更新对应测试用例，覆盖正常与主要失败场景。

## AI 协作约定

- AI 生成的代码视为「初稿」，必须经过人工 Review 才能合并。
- 架构决策写入 `.ai/memory/decisions.md`；遇到规范冲突写入「待确认」区，不臆测。
- 发现规范本身不合理时，先提出修订建议，人工确认后再修改 `.ai/specs/`。
- 规范原文（含「附：」章节）未经人工审批不得删改。
