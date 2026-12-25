<template>
  <div class="mp">
    <div class="mp-card">
      <p class="mp-title">
        {{ title }}
        <span v-if="badge" class="mp-badge">{{ badge }}</span>
      </p>
      <p v-if="summary" class="mp-summary">{{ summary }}</p>
      <p class="mp-meta">
        路由 <code>{{ $route.path }}</code>
        <span class="mp-dot">·</span>
        状态 待开发
      </p>
    </div>
  </div>
</template>

<script>
// 未实现模块的统一占位页：文案全部来自路由 meta，新增模块无需再建空页面
export default {
  name: 'ModulePlaceholder',
  computed: {
    meta() {
      return this.$route.meta || {};
    },
    title() {
      return this.meta.title || '未命名模块';
    },
    summary() {
      return this.meta.summary || '';
    },
    badge() {
      return this.meta.badge || '';
    }
  }
};
</script>

<style scoped>
/* 未实现模块统一走「占位态」：虚线卡片 + 警告徽标，不用主色，
   避免用户把占位页误认为正式功能的空数据状态（ui.md §6.3 状态语义）。 */
.mp {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: var(--space-12) var(--space-4);
}

.mp-card {
  width: 100%;
  max-width: 560px;
  padding: var(--space-6);
  border: 1px dashed var(--color-neutral-300);
  border-radius: var(--radius-md);
  background-color: var(--color-neutral-25);
}

.mp-title {
  margin: 0 0 var(--space-2);
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-800);
}

.mp-summary {
  margin: 0 0 var(--space-3);
  font-size: var(--text-sm);
  line-height: 1.7;
  color: var(--color-neutral-600);
}

.mp-meta {
  margin: 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.mp-meta code {
  padding: 1px var(--space-1);
  font-family: var(--font-num);
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-xs);
}

.mp-dot {
  margin: 0 var(--space-2);
}

.mp-badge {
  display: inline-block;
  margin-left: var(--space-2);
  padding: 1px var(--space-2);
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  font-weight: 400;
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
  border-radius: var(--radius-xs);
  vertical-align: middle;
}
</style>
