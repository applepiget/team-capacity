// 任务模块的前端常量。状态码与后端 TaskStatusEnum 必须一致，改动需同步后端。

export const TASK_STATUS_OPTIONS = [
  { value: 10, label: '待开始', tag: 'info' },
  { value: 20, label: '开发中', tag: 'developing' },
  { value: 30, label: '功能测试中', tag: 'warning' },
  { value: 40, label: '已交付正式版', tag: 'success' },
  { value: 50, label: '投产完成', tag: 'success' },
  { value: 60, label: '已关闭', tag: 'info' },
  { value: 70, label: '已暂停', tag: 'warning' },
  { value: 80, label: '已取消', tag: 'danger' }
];

/**
 * 任务列表「按状态筛选」选项：只保留日期自动推进中会出现的阶段状态。
 *
 * <p>待开始（10）在缺计划开始日期时已改为提测前按「开发中」判定，基本不再出现；
 * 已关闭 / 已暂停 / 已取消（60/70/80）已无页面入口，保留选项只会筛出空列表，
 * 因此筛选只提供 开发中 / 功能测试中 / 已交付正式版 / 投产完成。</p>
 */
export const TASK_STATUS_FILTER_OPTIONS = TASK_STATUS_OPTIONS.filter(item => (
  item.value === 20 || item.value === 30 || item.value === 40 || item.value === 50
));

export const TASK_PRIORITY_OPTIONS = [
  { value: 1, label: '高' },
  { value: 2, label: '中' },
  { value: 3, label: '低' }
];

/**
 * 版本情况选项：与后端 VersionDescEnum 一一对应（仅两个选项）。
 * 新建/编辑表单必填下拉、任务列表筛选共用，禁止在页面另写字面量。
 */
export const VERSION_DESC_OPTIONS = [
  { value: '有版本', label: '有版本' },
  { value: '仅配合测试', label: '仅配合测试' }
];

export function statusTag(status) {
  const matched = TASK_STATUS_OPTIONS.filter(item => item.value === status)[0];
  return matched ? matched.tag : 'info';
}

export function priorityLabel(priority) {
  const matched = TASK_PRIORITY_OPTIONS.filter(item => item.value === priority)[0];
  return matched ? matched.label : '';
}

/**
 * 里程碑类型：与后端 MilestoneTypeEnum 一致（1 功能测试版 / 2 正式版 / 3 投产）。
 * 码值顺序即业务先后顺序（测试版 → 正式版 → 投产），故「取较小码值」等价于「取更早的节点」。
 * 文案只作兜底：列表优先展示后端下发的 milestoneTypeDesc，避免两处文案各改各的。
 */
export const MILESTONE_TYPE_OPTIONS = [
  { value: 1, label: '功能测试版', short: '测试版' },
  { value: 2, label: '正式版', short: '正式版' },
  { value: 3, label: '投产', short: '投产' }
];

/**
 * 里程碑提醒的天数快捷选项。
 * 不选任一项时请求不带 days，由后端取系统配置 —— 因此这里只放「可选项」，
 * 不放「默认值」：默认值是配置的一部分，写在前端就变成了第二份配置。
 */
export const MILESTONE_DAYS_PRESET = [3, 7, 14, 30];

/** 与后端一致的临近天数上限，用于挡住越界入参（后端仍会校验） */
export const MILESTONE_DAYS_MAX = 30;

/** 剩余天数的三个档：0 今天 / ≤3 三天内 / 其余普通。仅用于配色，文字始终存在 */
export const MILESTONE_DAYS_STYLE = [
  { max: 0, className: 'days-now' },
  { max: 3, className: 'days-soon' },
  { max: Number.MAX_SAFE_INTEGER, className: 'days-plain' }
];

/**
 * 任务批量编辑可修改字段：与后端 TaskBatchUpdateDTO 一一对应。
 * 不含状态（只能经状态机流转）与任务编号（创建后不可修改）。
 * type: 'select' 用 options 下拉；'text' 用输入框，maxlength 与后端 @Size 一致。
 */
export const TASK_BATCH_FIELDS = [
  { key: 'taskCategory', label: '任务分类', type: 'text', maxlength: 32, placeholder: '如 版本任务' },
  { key: 'taskType', label: '任务类型', type: 'text', maxlength: 32, placeholder: '如 需求类' },
  { key: 'leadDeptName', label: '牵头部门', type: 'text', maxlength: 100 },
  { key: 'leadProductName', label: '牵头产品', type: 'text', maxlength: 100 },
  { key: 'plannedBatch', label: '拟定批次', type: 'text', maxlength: 50 },
  { key: 'implDeptName', label: '实施部门名称', type: 'text', maxlength: 100 },
  { key: 'implTeamName', label: '实施团队名称', type: 'text', maxlength: 100 }
];
