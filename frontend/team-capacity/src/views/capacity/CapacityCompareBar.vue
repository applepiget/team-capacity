<template>
  <!--
    两条水平对比条。用 div 宽度而不是图表库：全站只用两条对比（方案 §6.3），
    图表库是 90% 功能用不上的重资产，而明细表本身就是「数据表视图」（无障碍 §12.2）。
  -->
  <div class="compare" role="img" :aria-label="ariaLabel">
    <div class="compare-row">
      <span class="compare-label">已排期工作量</span>
      <div class="compare-track">
        <div class="compare-fill fill-workload" :style="workloadStyle" />
      </div>
      <span class="compare-value num">{{ workloadText }}</span>
    </div>

    <div class="compare-row">
      <span class="compare-label">理论产能</span>
      <div class="compare-track">
        <div class="compare-fill fill-capacity" :style="capacityStyle" />
      </div>
      <span class="compare-value num">{{ capacityText }}</span>
    </div>
  </div>
</template>

<script>
/**
 * 产能对比条：宽度按「占两条中较大值的比例」画，所以两条长度可直接目视比较。
 */
export default {
  name: 'CapacityCompareBar',
  props: {
    /** 已排期工作量（人天），接口值 */
    workload: {
      type: Number,
      default: 0
    },
    /** 理论产能（人天），接口值 */
    capacity: {
      type: Number,
      default: 0
    }
  },
  computed: {
    /**
     * 比例基准：两条中较大的那个。都为 0 时取 1 避免除零。
     * @returns {number} 基准值
     */
    base() {
      return Math.max(this.workload || 0, this.capacity || 0, 1);
    },

    workloadStyle() {
      return { width: this.widthOf(this.workload) };
    },

    capacityStyle() {
      return { width: this.widthOf(this.capacity) };
    },

    /**
     * 固定 1 位小数的显示值（格式化，不参与计算）。
     * @returns {string} 如「150.3 人天」
     */
    workloadText() {
      return this.format(this.workload) + ' 人天';
    },

    capacityText() {
      return this.format(this.capacity) + ' 人天';
    },

    ariaLabel() {
      return '已排期 ' + this.workloadText + '，理论产能 ' + this.capacityText;
    }
  },
  methods: {
    /**
     * 条宽：非零值至少 2px，避免「有一点点量」时条完全看不见（方案 §6.3）。
     * @param {number} value 数值
     * @returns {string} CSS 宽度
     */
    widthOf(value) {
      const ratio = Number(value || 0) / this.base;
      if (ratio <= 0) {
        return '0';
      }
      const percent = Math.min(ratio * 100, 100);
      return 'max(' + percent.toFixed(2) + '%, 2px)';
    },

    /**
     * @param {number} value 数值
     * @returns {string} 1 位小数
     */
    format(value) {
      return Number(value || 0).toFixed(1);
    }
  }
};
</script>

<style scoped>
.compare {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  margin-bottom: var(--space-5);
}

.compare-row {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.compare-label {
  flex: 0 0 96px;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-600);
}

/* 轨道：浅底 + 圆角，让空区也能看出「总量有多大」 */
.compare-track {
  flex: 1 1 auto;
  min-width: 0;
  height: 12px;
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-full);
  overflow: hidden;
}

.compare-fill {
  height: 100%;
  border-radius: var(--radius-full);
  transition: width 0.2s ease;
}

/* 已排期用主色（关键数据），理论产能用信息蓝：两色不承载语义，只用来区分两条 */
.fill-workload {
  background-color: var(--color-primary-500);
}

.fill-capacity {
  background-color: var(--color-info);
}

.compare-value {
  flex: 0 0 auto;
  min-width: 96px;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  font-weight: 600;
  color: var(--color-neutral-800);
}
</style>
