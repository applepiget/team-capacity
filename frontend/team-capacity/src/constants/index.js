// 错误码：仅维护前端需要分支处理的码值，其余非 200 一律展示 msg（frontend.md §6）
export const CODE_SUCCESS = 200;
export const CODE_UNAUTHORIZED = 1009;
export const CODE_DUPLICATE = 1004;
export const CODE_REFERENCED = 1006;
export const CODE_LOGIN_FAILED = 1010;

// 内置角色码（与后端 RoleEnum 一致；权限已改为按权限点配置，角色码仅用于身份判断与展示）
export const ROLE_MANAGER = 'manager';
export const ROLE_TEAM_LEADER = 'team_leader';
export const ROLE_MEMBER = 'member';
export const ROLE_VIEWER = 'viewer';

// 内置角色名称（兜底展示；接口返回的 roles[].roleName 优先）
export const ROLE_NAME_MAP = {
  manager: '系统管理员',
  team_leader: '团队负责人',
  member: '团队成员',
  viewer: '只读用户'
};

/**
 * 权限点编码，与后端 PermissionCodes 一致。
 * 页面按钮/菜单一律用权限点判断，不再判断角色码；新增角色无需改前端。
 */
export const PERM = {
  TASK_VIEW: 'task:view',
  TASK_CREATE: 'task:create',
  TASK_UPDATE: 'task:update',
  TASK_DELETE: 'task:delete',
  TASK_STATUS: 'task:status',
  TASK_WORKLOAD: 'task:workload',
  MILESTONE_VIEW: 'milestone:view',
  DELIVERY_VIEW: 'delivery:view',
  CAPACITY_VIEW: 'capacity:view',
  CAPACITY_TREND_VIEW: 'capacity:trend:view',
  PERSON_VIEW: 'person:view',
  PERSON_MANAGE: 'person:manage',
  EXCHANGE_IMPORT: 'exchange:import',
  EXCHANGE_EXPORT: 'exchange:export',
  EXCHANGE_BACKUP: 'exchange:backup',
  CONFIG_MANAGE: 'config:manage',
  ACCOUNT_MANAGE: 'account:manage',
  ROLE_MANAGE: 'role:manage',

  LINE_RECORD_VIEW: 'line:record:view',
  LINE_EVALUATE: 'line:evaluate',
  LINE_SCORE: 'line:score',
  LINE_MANAGE: 'line:manage'
};

// 数据范围（与后端 DataScopeEnum 一致）
export const DATA_SCOPE_ALL = 'ALL';
export const DATA_SCOPE_OWN = 'OWN';

export const DATA_SCOPE_OPTIONS = [
  { value: DATA_SCOPE_ALL, label: '全部数据', desc: '可操作任意任务' },
  { value: DATA_SCOPE_OWN, label: '仅本人相关', desc: '编辑限本人负责的任务，状态流转与调整工作量限本人参与的任务' }
];

// 内置角色选项（仅展示用，角色配置改为接口读取，不再用此前端常量管控角色）
export const ROLE_OPTIONS = [
  { value: ROLE_MANAGER, label: '系统管理员' },
  { value: ROLE_TEAM_LEADER, label: '团队负责人' },
  { value: ROLE_MEMBER, label: '团队成员' },
  { value: ROLE_VIEWER, label: '只读用户' }
];

// 人员类型 / 状态码，与后端枚举一致
export const PERSON_TYPE_SELF = 1;
export const PERSON_TYPE_OUTSOURCE = 2;

export const PERSON_TYPE_OPTIONS = [
  { value: PERSON_TYPE_SELF, label: '自有' },
  { value: PERSON_TYPE_OUTSOURCE, label: '外援' }
];

export const PERSON_STATUS_ON_DUTY = 1;
export const PERSON_STATUS_DEPARTED = 2;
export const PERSON_STATUS_LEAVE = 3;

export const PERSON_STATUS_OPTIONS = [
  { value: PERSON_STATUS_ON_DUTY, label: '在岗' },
  { value: PERSON_STATUS_DEPARTED, label: '离场' },
  { value: PERSON_STATUS_LEAVE, label: '请假' }
];

/**
 * 人员批量编辑可修改字段：与后端 PersonBatchUpdateDTO 一一对应。
 * type: 'select' 的下拉项 value 即后端码值。
 */
export const PERSON_BATCH_FIELDS = [
  { key: 'personType', label: '人员类型', type: 'select', options: PERSON_TYPE_OPTIONS },
  { key: 'status', label: '状态', type: 'select', options: PERSON_STATUS_OPTIONS },
  {
    key: 'capacityFlag',
    label: '是否计产能',
    type: 'select',
    options: [
      { value: 1, label: '是' },
      { value: 0, label: '否' }
    ]
  }
];

// 令牌本地存储键
export const STORAGE_TOKEN = 'team_token';
export const STORAGE_USER = 'team_user';

// 预警级别，与后端 AlertLevelEnum 一致（1 正常 / 2 提醒 / 3 预警）
export const ALERT_LEVEL_NORMAL = 1;
export const ALERT_LEVEL_WARN = 2;
export const ALERT_LEVEL_DANGER = 3;

/**
 * 预警级别 → 视觉表现。码与色的映射只此一份：
 * 页面里禁止再写 `if (gapRatio > 10)`，否则阈值会散落到模板里，
 * 改一次阈值要全站搜（方案 §6.5 / ui.md §1.1「语义色只在常量表定义」）。
 *
 * text / bg / border 三色用于预警条与数字卡；alertType 供 el-alert；tagType 供 el-tag；
 * icon 供状态图标（§1.4 红线：状态必须同时有颜色、图标、文案，不能只靠颜色）。
 *
 * <p><b>为什么 tagType 要单列而不是复用 alertType</b>：两个组件的枚举不同名。
 * `el-alert` 认 `success / warning / error / info`，`el-tag` 只认
 * `success / warning / danger / info`（element-ui 2.4 的 `tag.css` 里没有 `el-tag--error`）。
 * 直接传 `error` 不会报错，只会渲染成一个灰色默认标签——预警月看起来和「正常」一样，
 * 这种错「不报错、只是颜色不对」，最容易被当成设计如此放过去。</p>
 */
export const ALERT_LEVEL_MAP = {
  [ALERT_LEVEL_NORMAL]: {
    label: '正常',
    alertType: 'success',
    tagType: 'success',
    icon: 'check',
    text: 'var(--color-success)',
    bg: 'var(--color-success-bg)',
    border: 'var(--color-success-border)'
  },
  [ALERT_LEVEL_WARN]: {
    label: '提醒',
    alertType: 'warning',
    tagType: 'warning',
    icon: 'alert',
    text: 'var(--color-warning)',
    bg: 'var(--color-warning-bg)',
    border: 'var(--color-warning-border)'
  },
  [ALERT_LEVEL_DANGER]: {
    label: '预警',
    alertType: 'error',
    tagType: 'danger',
    icon: 'error',
    text: 'var(--color-danger)',
    bg: 'var(--color-danger-bg)',
    border: 'var(--color-danger-border)'
  }
};

/**
 * 区间快捷选项。这里只放「标识 + 文案」，日期换算在 views/capacity/range.js：
 * 常量文件保持纯数据，能被任何地方安全引用而不带副作用。
 *
 * <p>人员负载页默认使用这一组（周 / 月 / 季 + 未来 3 个月），覆盖「当期排期饱和」与
 * 「接下来工作量」两种查看视角；任意其他区间仍可用右侧日期选择器自选（后端上限 366 天）。</p>
 */
export const CAPACITY_RANGE_PRESET = [
  { value: 'thisWeek', label: '本周', hint: '本周一至周日' },
  { value: 'thisMonth', label: '本月', hint: '本月 1 日至月末' },
  { value: 'lastMonth', label: '上月', hint: '上个完整自然月' },
  { value: 'thisQuarter', label: '本季度', hint: '本季度首日至季末' },
  { value: 'lastQuarter', label: '上季度', hint: '上个完整自然季度' },
  { value: 'next3Months', label: '未来 3 个月', hint: '从今天起至第 3 个自然月末（本月剩余 + 后续两个完整月）' }
];

/**
 * 产能总览的「前瞻视角」快捷项。
 *
 * <p>口径分两类，用大白话在界面上标出（不用「滚动 / 日历」这类抽象叫法）：</p>
 * <ul>
 *   <li>{@code fromToday}：从今天起算（未来 3 个月），不把已过时间算作可用产能；</li>
 *   <li>{@code fullPeriod}：完整自然周期（下月 / 下季度），按整月 / 整季工作日核算。</li>
 * </ul>
 * <p>`hint` 用于按钮悬停说明；按钮文案保持简短（如「未来 3 个月」「下季度」），不再拼接月份后缀。</p>
 * <p>「本月」「本季度」完整周期由页面上方两张产能预览卡承担（点击卡片即可切到对应区间），
 * 因此这里不再重复列出，快捷按钮只保留滚动 / 剩余 / 未来周期。</p>
 */
export const CAPACITY_FORWARD_PRESET = [
  {
    value: 'next3Months',
    label: '未来 3 个月',
    group: 'fromToday',
    hint: '从今天起至第 3 个自然月末（本月剩余 + 后续两个完整月），按剩余天数折算产能'
  },
  {
    value: 'nextMonth',
    label: '下月',
    group: 'fullPeriod',
    hint: '下个完整自然月'
  },
  {
    value: 'nextQuarter',
    label: '下季度',
    group: 'fullPeriod',
    hint: '下个完整自然季度（季初至季末），按整季工作日核算，与「未来 3 个月」口径不同'
  }
];

/** 产能总览默认快捷项（前瞻视角下最常用的滚动 3 个月） */
export const CAPACITY_DEFAULT_PRESET = 'next3Months';

