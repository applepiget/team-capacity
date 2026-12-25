<template>
  <div class="table-empty">
    <!--
      表格三态统一容器（ui.md §7.3 空态/加载态、§7.8 空态与骨架屏）：
        加载 → 骨架屏 5 行，行高与真实行一致，数据到达时不跳高度
        错误 → 原因 + 下一步 + 重试入口
        空   → 插画 + 标题 + 说明 + 主操作（规范禁用「暂无数据」四字草率处理）
      用法：挂在 el-table 的 empty 插槽里，表头保持可见，不会整块塌陷。
    -->
    <div v-if="loading" class="skeleton" aria-busy="true" aria-live="polite">
      <div v-for="row in 5" :key="row" class="skeleton-row">
        <span class="skeleton-cell cell-lg"></span>
        <span class="skeleton-cell cell-md"></span>
        <span class="skeleton-cell cell-sm"></span>
        <span class="skeleton-cell cell-xs"></span>
      </div>
      <span class="sr-only">正在加载</span>
    </div>

    <div v-else-if="error" class="state">
      <svg class="state-art" viewBox="0 0 120 120" width="120" height="120" aria-hidden="true">
        <circle cx="60" cy="58" r="34" fill="var(--color-danger-bg)" stroke="var(--color-danger-border)" stroke-width="2" />
        <line x1="60" y1="42" x2="60" y2="62" stroke="var(--color-danger)" stroke-width="4" stroke-linecap="round" />
        <circle cx="60" cy="72" r="2.6" fill="var(--color-danger)" />
      </svg>
      <p class="state-title">{{ errorTitle }}</p>
      <p class="state-desc">{{ error }}</p>
      <el-button size="small" @click="$emit('retry')">重新加载</el-button>
    </div>

    <div v-else class="state">
      <svg class="state-art" viewBox="0 0 120 120" width="120" height="120" aria-hidden="true">
        <rect x="16" y="28" width="88" height="64" rx="8" fill="var(--color-neutral-50)" stroke="var(--color-neutral-300)" stroke-width="2" />
        <line x1="32" y1="52" x2="76" y2="52" stroke="var(--color-neutral-200)" stroke-width="6" stroke-linecap="round" />
        <line x1="32" y1="68" x2="60" y2="68" stroke="var(--color-neutral-200)" stroke-width="6" stroke-linecap="round" />
      </svg>
      <p class="state-title">{{ emptyText }}</p>
      <p v-if="emptyHint" class="state-desc">{{ emptyHint }}</p>
      <!-- 空态的主操作只在用户真的有权新增时出现，否则引导到「清空筛选」这类无害动作 -->
      <el-button v-if="showAction" size="small" type="primary" @click="$emit('action')">{{ actionText }}</el-button>
    </div>
  </div>
</template>

<script>
export default {
  name: 'TableEmpty',
  props: {
    // 首次加载中（有旧数据刷新时不走这里，避免闪骨架）
    loading: {
      type: Boolean,
      default: false
    },
    // 非空即错误态，值为可直接展示给用户的原因文案
    error: {
      type: String,
      default: ''
    },
    errorTitle: {
      type: String,
      default: '数据加载失败'
    },
    emptyText: {
      type: String,
      default: '暂无数据'
    },
    emptyHint: {
      type: String,
      default: ''
    },
    actionText: {
      type: String,
      default: '新建'
    },
    showAction: {
      type: Boolean,
      default: false
    }
  }
};
</script>

<style scoped>
.table-empty {
  width: 100%;
  padding: var(--space-6) 0;
}

/* ---------- 骨架屏 ---------- */
.skeleton {
  width: 100%;
  padding: 0 var(--space-4);
}

.skeleton-row {
  display: flex;
  align-items: center;
  gap: var(--space-4);
  height: 44px;
  border-bottom: 1px solid var(--color-neutral-200);
}

.skeleton-row:last-child {
  border-bottom: none;
}

.skeleton-cell {
  height: 12px;
  border-radius: var(--radius-sm);
  background: linear-gradient(
    90deg,
    var(--color-neutral-100) 25%,
    var(--color-neutral-200) 50%,
    var(--color-neutral-100) 75%
  );
  background-size: 200% 100%;
  animation: skeleton-shimmer 1.2s linear infinite;
}

.cell-lg { flex: 0 0 26%; }
.cell-md { flex: 0 0 18%; }
.cell-sm { flex: 0 0 14%; }
.cell-xs { flex: 0 0 10%; }

@keyframes skeleton-shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* 用户要求减少动画时直接给静态灰底（ui.md §13 无障碍） */
@media (prefers-reduced-motion: reduce) {
  .skeleton-cell { animation: none; }
}

/* ---------- 空态 / 错误态 ---------- */
.state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-6) var(--space-4);
  text-align: center;
}

.state-art {
  display: block;
  margin-bottom: var(--space-1);
}

.state-title {
  margin: 0;
  font-size: var(--text-body);
  line-height: var(--lh-body);
  font-weight: 500;
  color: var(--color-neutral-700);
}

.state-desc {
  margin: 0 0 var(--space-2);
  max-width: 360px;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

/* 屏幕阅读器专用文本 */
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  margin: -1px;
  padding: 0;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}
</style>
