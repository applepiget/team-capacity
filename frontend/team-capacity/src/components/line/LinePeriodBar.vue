<template>
  <div class="period-bar">
    <span class="period-label">统计周期</span>
    <el-radio-group :value="periodType" size="small" @input="onTypeChange">
      <el-radio-button label="YEAR">年度</el-radio-button>
      <el-radio-button label="QUARTER">季度</el-radio-button>
      <el-radio-button label="MONTH">月度</el-radio-button>
    </el-radio-group>
    <el-select :value="year" size="small" style="width: 108px" @change="onYearChange">
      <el-option v-for="item in years" :key="item" :label="String(item) + '年'" :value="item" />
    </el-select>
    <el-select
      v-if="periodType === 'QUARTER'"
      :value="periodNo"
      size="small"
      style="width: 118px"
      @change="onNoChange"
    >
      <el-option v-for="q in quarterOptions" :key="q" :label="'第 ' + q + ' 季度'" :value="q" />
    </el-select>
    <el-select
      v-if="periodType === 'MONTH'"
      :value="periodNo"
      size="small"
      style="width: 100px"
      @change="onNoChange"
    >
      <el-option v-for="m in monthOptions" :key="m" :label="m + ' 月'" :value="m" />
    </el-select>
  </div>
</template>

<script>
/**
 * 条线统计周期选择：年度 / 季度 / 月度 + 年份 + 期号。
 * 受控组件：通过 change 事件回传 { year, periodType, periodNo }，年份/期号的上限由当前日期约束。
 */
export default {
  name: 'LinePeriodBar',
  props: {
    year: { type: Number, default: null },
    periodType: { type: String, default: 'YEAR' },
    periodNo: { type: Number, default: null },
    years: { type: Array, default: () => [] }
  },
  computed: {
    today() {
      return new Date();
    },
    currentYear() {
      return this.today.getFullYear();
    },
    currentMonth() {
      return this.today.getMonth() + 1;
    },
    currentQuarter() {
      return Math.floor(this.today.getMonth() / 3) + 1;
    },
    quarterOptions() {
      const max = this.year === this.currentYear ? this.currentQuarter : 4;
      const list = [];
      for (let q = 1; q <= max; q++) list.push(q);
      return list;
    },
    monthOptions() {
      const max = this.year === this.currentYear ? this.currentMonth : 12;
      const list = [];
      for (let m = 1; m <= max; m++) list.push(m);
      return list;
    }
  },
  methods: {
    normalize(type, year, periodNo) {
      let no = periodNo;
      if (type === 'YEAR') {
        no = null;
      } else if (type === 'QUARTER') {
        const max = year === this.currentYear ? this.currentQuarter : 4;
        if (!no || no > max) no = max;
      } else {
        const max = year === this.currentYear ? this.currentMonth : 12;
        if (!no || no > max) no = max;
      }
      return { year, periodType: type, periodNo: no };
    },
    onTypeChange(type) {
      // 切换粒度时必须重置期号：季度 4 与月份 4 含义不同，沿用会把「第 4 季度」切成「4 月」
      this.$emit('change', this.normalize(type, this.year, null));
    },
    onYearChange(year) {
      this.$emit('change', this.normalize(this.periodType, year, this.periodNo));
    },
    onNoChange(no) {
      this.$emit('change', this.normalize(this.periodType, this.year, no));
    }
  }
};
</script>

<style scoped>
.period-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.period-label {
  font-size: var(--text-sm);
  color: var(--color-neutral-500);
}
</style>
