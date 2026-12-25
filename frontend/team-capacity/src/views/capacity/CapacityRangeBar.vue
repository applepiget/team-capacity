<template>
  <div class="panel range-bar">
    <div class="range-row">
      <div class="range-left">
        <!-- 快捷区间：产能总览与人员负载共用一排按钮，点选后由父页面统一刷新 -->
        <el-button-group class="preset-group">
          <el-button
            v-for="preset in presets"
            :key="preset.value"
            size="small"
            :type="activePreset === preset.value ? 'primary' : 'default'"
            :title="preset.hint"
            @click="pickPreset(preset.value)"
          >
            {{ preset.label }}
          </el-button>
        </el-button-group>

        <el-date-picker
          v-model="innerRange"
          type="daterange"
          value-format="yyyy-MM-dd"
          range-separator="→"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          size="small"
          style="width: 280px"
          @change="onPickerChange"
        />
      </div>

      <div class="range-right">
        <span v-if="meta" class="text-muted">{{ meta }}</span>
        <el-button size="small" :loading="loading" @click="$emit('refresh')">
          <app-icon name="refresh" :size="14" class="btn-icon" />
          {{ loading ? '核算中…' : '重算' }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { CAPACITY_RANGE_PRESET } from '@/constants';
import { resolveRange } from './range';

/**
 * 区间选择条：summary 与 personLoad 两个页面共用。
 *
 * <p>抽出来不是因为「少写几行」，而是因为两个页面的区间必须<b>同一套口径</b>：
 * 快捷区间的边界算错一天，两个页面就会给出互相矛盾的数字，而这属于「看起来都对」的错误。</p>
 */
export default {
  name: 'CapacityRangeBar',
  props: {
    /** 当前区间，[startDate, endDate]，yyyy-MM-dd */
    value: {
      type: Array,
      default: () => []
    },
    /** 当前生效的快捷项，空串表示手工选了日期 */
    activePreset: {
      type: String,
      default: ''
    },
    /** 加载中 */
    loading: {
      type: Boolean,
      default: false
    },
    /** 右侧附加信息（如「核算于 10:32」） */
    meta: {
      type: String,
      default: ''
    },
    /**
     * 快捷项列表。缺省沿用人员负载页的「本周 / 本月 / 上月」；
     * 产能总览传入 CAPACITY_FORWARD_PRESET（未来 3 个月 / 下月 / 下季度），
     * 「本月」「本季度」完整周期由上方预览卡承担，不在这里重复。
     */
    presets: {
      type: Array,
      default: () => CAPACITY_RANGE_PRESET
    }
  },
  data() {
    return {
      innerRange: this.value
    };
  },
  watch: {
    value(next) {
      this.innerRange = next;
    }
  },
  methods: {
    /**
     * 点快捷项：算日期后上报，顺带把 activePreset 告知父页面（按钮高亮由父页面持有）。
     * @param {string} preset 快捷项标识
     */
    pickPreset(preset) {
      const range = resolveRange(preset);
      this.innerRange = [range.startDate, range.endDate];
      this.$emit('change', { preset, range: this.innerRange });
    },

    /**
     * 手工选日期：清掉快捷项高亮（否则会出现「显示着本周、实际是别的区间」）。
     * @param {Array} val [start, end] 或 null
     */
    onPickerChange(val) {
      if (!val || val.length !== 2) {
        // 清空时保留上一次区间：清空等于「还没选好」，不应把页面算崩
        this.innerRange = this.value;
        return;
      }
      this.$emit('change', { preset: '', range: val });
    }
  }
};
</script>

<style scoped>
.range-bar {
  padding: var(--space-4) var(--space-6);
}

/* 单行布局：左侧快捷按钮 + 日期选择，右侧核算时间 + 重算；窄屏自动换行 */
.range-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}

.range-left,
.range-right {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
}

.preset-group {
  flex-wrap: wrap;
}

.btn-icon {
  margin-right: var(--space-1);
  vertical-align: -2px;
}
</style>
