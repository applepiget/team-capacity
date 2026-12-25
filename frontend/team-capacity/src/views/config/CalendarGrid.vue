<template>
  <div class="panel">
    <div class="panel-head">
      <div class="cal-bar">
        <h3 class="panel-title">工作日历</h3>
        <el-button size="small" :disabled="loading || saving" aria-label="上一月" @click="shiftMonth(-1)">
          <app-icon name="chevron-left" :size="16" />
        </el-button>
        <el-date-picker
          v-model="monthPicker"
          type="month"
          size="small"
          format="yyyy 年 MM 月"
          value-format="yyyy-MM"
          :clearable="false"
          :editable="false"
          placeholder="选择年月"
          class="month-picker"
        />
        <el-button size="small" :disabled="loading || saving" aria-label="下一月" @click="shiftMonth(1)">
          <app-icon name="chevron-right" :size="16" />
        </el-button>
      </div>
      <span class="cal-stat">
        本月工作日 <b>{{ workdayCount }}</b> 天 · 休息 <b>{{ restDayCount }}</b> 天
        <span v-if="pendingCount" class="pending-hint">· {{ pendingCount }} 处未保存</span>
      </span>
    </div>

    <!-- 加载失败：就地重试 -->
    <div v-if="loadError" class="state-box">
      <app-icon name="alert" :size="24" class="state-icon" />
      <strong>日历加载失败</strong>
      <p>{{ loadError }}</p>
      <el-button size="small" type="primary" @click="fetchMonth">重新加载</el-button>
    </div>

    <!-- 加载骨架：7 列灰格，与真实网格同形 -->
    <div v-else-if="loading" class="cal">
      <div v-for="n in 7" :key="'h' + n" class="cal-wd" />
      <div v-for="n in 35" :key="'c' + n" class="cell cell--skeleton" />
    </div>

    <template v-else>
      <div class="cal">
        <div v-for="(wd, i) in weekdays" :key="wd" class="cal-wd" :class="{ we: i === 0 || i === 6 }">{{ wd }}</div>
        <div v-for="n in leadingBlanks" :key="'blank' + n" class="cell cell--blank" />
        <button
          v-for="cell in gridCells"
          :key="cell.date"
          type="button"
          class="cell"
          :class="cell.classes"
          :aria-label="cell.ariaLabel"
          :aria-pressed="cell.pressed"
          :disabled="saving"
          @click="toggle(cell.raw)"
        >
          <span class="d">{{ cell.day }}</span>
          <span v-if="cell.badge" class="s">{{ cell.badge }}</span>
        </button>
      </div>

      <div class="legend">
        <span class="item"><span class="dot" />默认工作日（周一至周五）</span>
        <span class="item"><span class="dot rest" />默认休息（周末）</span>
        <span class="item"><span class="dot on" />例外上班（调休）</span>
        <span class="item"><span class="dot off" />例外休息（节假日）</span>
        <span class="item"><span class="dot pending" />未保存变更</span>
        <span class="legend-action">
          <el-button type="primary" :loading="saving" :disabled="!pendingCount" @click="handleSave">
            {{ saving ? '保存中…' : '保存日历' }}
          </el-button>
        </span>
      </div>

      <p class="note">
        点一下格子即切换状态：默认工作日 → 休息；默认休息（周末）→ 上班（调休）；已是例外 → 回到默认。
        变更只标记不提交，点「保存日历」一次性提交全部变更格。
      </p>
    </template>
  </div>
</template>

<script>
import { getCalendar, saveCalendar } from '@/api/configApi';
import { CODE_SUCCESS } from '@/constants';

const WEEKDAYS = ['日', '一', '二', '三', '四', '五', '六'];

/** 两位补零，避免依赖 String.prototype.padStart 的 polyfill */
function pad2(value) {
  const text = String(value);
  return text.length >= 2 ? text : '0' + text;
}

export default {
  name: 'CalendarGrid',
  data() {
    const now = new Date();
    return {
      weekdays: WEEKDAYS,
      year: now.getFullYear(),
      month: now.getMonth() + 1,
      days: [],
      workdayCount: 0,
      restDayCount: 0,
      loading: false,
      loadError: '',
      saving: false,
      // 变更集：date -> dayType(0/1/2)。只存变更格，未出现的日期一律不动
      pending: {}
    };
  },
  computed: {
    monthPicker: {
      get() {
        return this.year + '-' + pad2(this.month);
      },
      set(value) {
        if (!value) {
          return;
        }
        const parts = value.split('-');
        this.switchMonth(Number(parts[0]), Number(parts[1]));
      }
    },
    /** 首日之前的空位数：周日开头，ISO 周一=1 … 周日=7 → 周日需 0 个空格 */
    leadingBlanks() {
      if (!this.days.length) {
        return 0;
      }
      return this.days[0].dayOfWeek % 7;
    },
    pendingCount() {
      return Object.keys(this.pending).length;
    },
    /**
     * 每天的可视状态：待保存变更优先于服务端值。
     * 「回到默认」（dayType=0）时的颜色取接口的 defaultWorkday，前端不自行推「周几算上班」。
     */
    gridCells() {
      return this.days.map(day => {
        const state = this.effectiveState(day);
        const pending = Object.prototype.hasOwnProperty.call(this.pending, day.calendarDate);
        const classes = [];
        if (!state.isWorkday) {
          classes.push(state.isException ? 'cell--off' : 'cell--rest');
        } else if (state.isException) {
          classes.push('cell--on');
        }
        if (pending) {
          classes.push('cell--pending');
        }
        let badge = '';
        if (!state.isWorkday) {
          badge = '休';
        } else if (state.isException) {
          badge = '班';
        }
        return {
          date: day.calendarDate,
          day: Number(day.calendarDate.slice(-2)),
          classes,
          badge,
          pressed: pending,
          ariaLabel: this.buildAriaLabel(day, state, pending),
          raw: day
        };
      });
    }
  },
  created() {
    this.fetchMonth();
  },
  methods: {
    fetchMonth() {
      this.loading = true;
      this.loadError = '';
      getCalendar({ year: this.year, month: this.month })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.applyMonth(res.data);
          } else {
            this.loadError = res.msg || '服务返回异常，请稍后重试';
          }
        })
        .catch(() => {
          this.loadError = '网络异常，请检查后端服务是否已启动';
        })
        .then(() => {
          this.loading = false;
        });
    },

    /**
     * 用接口返回值整块替换网格（保存成功后同样走这里，不再二次请求）。
     * @param {Object} data CalendarMonthVO
     */
    applyMonth(data) {
      const payload = data || {};
      this.year = payload.year;
      this.month = payload.month;
      this.days = payload.days || [];
      this.workdayCount = payload.workdayCount || 0;
      this.restDayCount = payload.restDayCount || 0;
      this.pending = {};
    },

    /**
     * 单日可视状态：无待保存变更时用服务端判定结果。
     * @param {Object} day 服务端单日视图
     * @returns {Object} { isWorkday, isException, dayType }
     */
    effectiveState(day) {
      const hasPending = Object.prototype.hasOwnProperty.call(this.pending, day.calendarDate);
      if (!hasPending) {
        return { isWorkday: !!day.isWorkday, isException: !!day.isException, dayType: day.dayType };
      }
      const target = this.pending[day.calendarDate];
      if (target === 0) {
        // 回到默认：颜色由服务端给的 defaultWorkday 决定
        return {
          isWorkday: !!day.defaultWorkday,
          isException: false,
          dayType: day.defaultWorkday ? 1 : 2
        };
      }
      return { isWorkday: target === 1, isException: true, dayType: target };
    },

    /**
     * 点击循环：已是例外 → 回到默认；否则设为「与默认相反」的那一面。
     * 若切换后与库里原状态一致，则撤销这条待保存变更，避免出现「改了又改回去」的假变更。
     * @param {Object} day 服务端单日视图
     */
    toggle(day) {
      const state = this.effectiveState(day);
      const next = state.isException ? 0 : day.defaultWorkday ? 2 : 1;
      const sameAsServer = next === 0
        ? !day.isException
        : day.isException
          ? day.dayType === next
          : (next === 1) === !!day.isWorkday;
      if (sameAsServer) {
        this.$delete(this.pending, day.calendarDate);
        return;
      }
      this.$set(this.pending, day.calendarDate, next);
    },

    shiftMonth(offset) {
      let year = this.year;
      let month = this.month + offset;
      if (month < 1) {
        month = 12;
        year -= 1;
      } else if (month > 12) {
        month = 1;
        year += 1;
      }
      this.switchMonth(year, month);
    },

    /**
     * 切换年月。存在未保存变更时先确认 —— 静默丢弃用户刚点的格子是最难解释的一类「数据没了」。
     * @param {number} year 年
     * @param {number} month 月
     */
    switchMonth(year, month) {
      if (year === this.year && month === this.month) {
        return;
      }
      if (!this.pendingCount) {
        this.year = year;
        this.month = month;
        this.fetchMonth();
        return;
      }
      this.$confirm('当前有 ' + this.pendingCount + ' 处未保存变更，切换月份将丢弃这些变更。', '放弃未保存变更？', {
        type: 'warning',
        confirmButtonText: '丢弃并切换',
        cancelButtonText: '留在本月'
      })
        .then(() => {
          this.year = year;
          this.month = month;
          this.fetchMonth();
        })
        .catch(() => {});
    },

    handleSave() {
      if (!this.pendingCount) {
        return;
      }
      const changes = Object.keys(this.pending)
        .sort()
        .map(date => {
          const dayType = this.pending[date];
          const source = this.days.find(item => item.calendarDate === date);
          return {
            calendarDate: date,
            dayType,
            // 删除例外时不必带备注；改类型时保留原备注，避免顺手把「清明调休」清掉
            remark: dayType === 0 ? null : (source && source.remark) || null
          };
        });
      this.saving = true;
      saveCalendar({ year: this.year, month: this.month, days: changes })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.applyMonth(res.data);
            this.$message.success(this.buildSavedMessage(changes));
            return;
          }
          // 整批失败：保留待保存标记与表单值，用户可修正后重提
          this.$message.error(res.msg || '保存失败');
        })
        .catch(() => {
          this.$message.error('网络异常，保存失败');
        })
        .then(() => {
          this.saving = false;
        });
    },

    buildSavedMessage(changes) {
      const head = '已保存 · ' + this.year + ' 年 ' + this.month + ' 月工作日 ' + this.workdayCount + ' 天';
      const labels = changes.slice(0, 3).map(change => {
        const day = change.calendarDate.slice(5);
        if (change.dayType === 0) {
          return day + ' 恢复默认';
        }
        return day + (change.dayType === 2 ? ' 休息' : ' 上班');
      });
      if (!labels.length) {
        return head;
      }
      const more = changes.length > labels.length ? ' 等 ' + changes.length + ' 处' : '';
      return head + '（' + labels.join('、') + more + '）';
    },

    buildAriaLabel(day, state, pending) {
      const parts = [day.calendarDate];
      parts.push(state.isWorkday ? '工作日' : '休息日');
      if (state.isException) {
        parts.push(state.isWorkday ? '例外上班' : '例外休息');
      }
      if (day.remark) {
        parts.push(day.remark);
      }
      if (pending) {
        parts.push('有未保存变更');
      }
      return parts.join('，');
    }
  }
};
</script>

<style scoped>
.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.cal-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
}

.panel-title {
  margin: 0 var(--space-2) 0 0;
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
  white-space: nowrap;
}

.month-picker {
  /* 年月由选择器自身展示，不再重复渲染标题；宽度按「2026 年 12 月」+ 紧凑图标内边距计算 */
  width: 156px;
  margin-left: 0;
}

/* vue-loader 13 只认 >>>：压缩日期选择器左右图标内边距，避免文本被截断又不过度拉宽 */
.month-picker >>> .el-input__inner {
  padding-left: 28px;
  padding-right: 8px;
  font-weight: 500;
  color: var(--color-neutral-800);
}

.cal-stat {
  font-size: var(--text-sm);
  color: var(--color-neutral-600);
  white-space: nowrap;
}

.cal-stat b {
  font-size: var(--text-h4);
  color: var(--color-neutral-900);
  font-variant-numeric: tabular-nums;
}

.pending-hint {
  color: var(--color-primary-600);
}

/* 7 列等宽网格：minmax(0, 1fr) 防止长内容把列撑歪 */
.cal {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: var(--space-2);
}

.cal-wd {
  height: 28px;
  line-height: 28px;
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
  text-align: center;
}

.cal-wd.we {
  color: var(--color-neutral-400);
}

.cell {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 1px;
  height: 52px;
  padding: 0;
  font-family: inherit;
  font-size: var(--text-sm);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
  cursor: pointer;
  transition: border-color 0.12s, background-color 0.12s;
}

.cell:focus-visible {
  outline: none;
  box-shadow: var(--shadow-focus);
}

.cell:disabled {
  cursor: not-allowed;
  opacity: 0.7;
}

.cell .d {
  color: var(--color-neutral-700);
  font-variant-numeric: tabular-nums;
}

.cell .s {
  font-size: var(--text-caption);
  color: var(--color-neutral-400);
}

/* 默认周末：浅底 + 灰字 + 「休」双编码，不只靠颜色（ui.md §1.4） */
.cell--rest {
  background-color: var(--color-neutral-50);
}

.cell--rest .d {
  color: var(--color-neutral-400);
}

/* 例外休息（节假日） */
.cell--off {
  background-color: var(--color-danger-bg);
  border-color: var(--color-danger-border);
}

.cell--off .d,
.cell--off .s {
  color: var(--color-danger);
}

/* 例外上班（调休）：用 info 而非主色 —— 它不是主操作也不是关键数据 */
.cell--on {
  background-color: var(--color-info-bg);
  border-color: var(--color-info-border);
}

.cell--on .d,
.cell--on .s {
  color: var(--color-info);
}

/* 未保存变更：虚线主色描边 + 右上角圆点 */
.cell--pending {
  border: 1px dashed var(--color-primary-500);
  background-color: var(--color-primary-50);
}

.cell--pending::after {
  content: "";
  position: absolute;
  top: 4px;
  right: 4px;
  width: 5px;
  height: 5px;
  background-color: var(--color-primary-500);
  border-radius: 50%;
}

.cell--blank,
.cell--skeleton {
  cursor: default;
  background-color: transparent;
  border-color: transparent;
}

.cell--skeleton {
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-md);
}

.legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-4);
  margin-top: var(--space-4);
}

.legend .item {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--text-caption);
  color: var(--color-neutral-600);
}

.legend .dot {
  width: 14px;
  height: 14px;
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-xs);
}

.legend .dot.rest {
  background-color: var(--color-neutral-50);
}

.legend .dot.on {
  background-color: var(--color-info-bg);
  border-color: var(--color-info-border);
}

.legend .dot.off {
  background-color: var(--color-danger-bg);
  border-color: var(--color-danger-border);
}

.legend .dot.pending {
  background-color: var(--color-primary-50);
  border: 1px dashed var(--color-primary-500);
}

.legend-action {
  margin-left: auto;
}

.note {
  margin: var(--space-3) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.state-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-3);
  min-height: 200px;
  padding: var(--space-6);
  text-align: center;
  background-color: var(--color-neutral-25);
  border: 1px dashed var(--color-neutral-300);
  border-radius: var(--radius-md);
}

.state-icon {
  color: var(--color-neutral-400);
}

.state-box strong {
  font-size: var(--text-body);
  font-weight: 500;
  color: var(--color-neutral-800);
}

.state-box p {
  margin: 0;
  max-width: 360px;
  font-size: var(--text-sm);
  color: var(--color-neutral-500);
}
</style>
