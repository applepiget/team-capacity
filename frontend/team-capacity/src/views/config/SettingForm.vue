<template>
  <div class="panel">
    <div class="panel-head">
      <h3 class="panel-title">产能参数</h3>
      <span class="text-muted" :title="metaTitle">{{ metaText }}</span>
    </div>

    <!-- 加载失败：就地给出原因与重试，不用一闪而过的 toast（ui.md §7.3） -->
    <div v-if="loadError" class="state-box">
      <app-icon name="alert" :size="24" class="state-icon" />
      <strong>参数加载失败</strong>
      <p>{{ loadError }}</p>
      <el-button size="small" type="primary" @click="fetchConfig">重新加载</el-button>
    </div>

    <!-- 加载骨架：形状与真实表单一致，避免内容跳动 -->
    <div v-else-if="loading" class="skeleton">
      <div v-for="n in 3" :key="n" class="skeleton-row">
        <span class="skeleton-label" />
        <span class="skeleton-control" />
      </div>
    </div>

    <div v-else class="form">
      <div class="form-row">
        <div class="form-label">
          <span class="required">饱和度系数</span>
        </div>
        <div class="form-control">
          <el-input-number
            v-model="form.saturationFactor"
            :step="0.05"
            :min="0.5"
            :max="3"
            :precision="2"
            size="small"
            controls-position="right"
          />
          <p class="form-hint">
            理论产能 = 计产能人数 × 区间工作日数 × 系数。默认 1.20；系数调大 → 产能变多 → 更容易显示富余。
          </p>
        </div>
      </div>

      <div class="form-row">
        <div class="form-label">
          <span>已投产任务移出已排期</span>
        </div>
        <div class="form-control">
          <el-switch
            v-model="form.onlineExcluded"
            :active-value="1"
            :inactive-value="0"
            active-text="已开启"
            inactive-text="已关闭"
          />
          <p class="form-hint">
            开启后，状态为「已投产」的任务不再计入已排期工作量；关闭则该部分工作量继续参与对比。
          </p>
        </div>
      </div>

      <div class="form-row">
        <div class="form-label">
          <span class="required">里程碑临近天数</span>
        </div>
        <div class="form-control">
          <el-input-number
            v-model="form.nearDays"
            :step="1"
            :min="1"
            :max="30"
            :precision="0"
            size="small"
            controls-position="right"
          />
          <span class="form-unit">天</span>
          <p class="form-hint">
            任务详情与里程碑提醒按此天数判定「临近」，本页不展示提醒结果。
          </p>
        </div>
      </div>

      <div class="form-actions">
        <el-button type="primary" :loading="saving" @click="handleSave">
          {{ saving ? '保存中…' : '保存配置' }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { getConfig, saveConfig } from '@/api/configApi';
import { CODE_SUCCESS } from '@/constants';

export default {
  name: 'SettingForm',
  data() {
    return {
      form: {
        saturationFactor: 1.2,
        onlineExcluded: 1,
        nearDays: 7
      },
      updatedAt: null,
      updatedBy: null,
      loading: false,
      loadError: '',
      saving: false
    };
  },
  computed: {
    metaText() {
      if (!this.updatedAt) {
        return '尚无保存记录，当前为默认值';
      }
      return '最近修改：' + this.updatedAt;
    },
    metaTitle() {
      return '最后修改人：' + (this.updatedBy || '—');
    }
  },
  created() {
    this.fetchConfig();
  },
  methods: {
    fetchConfig() {
      this.loading = true;
      this.loadError = '';
      getConfig()
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.applyData(res.data);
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
     * 用接口返回值刷新表单与「最近修改」。
     * 保存成功后也走这里：不二次 get，少一次往返，也少一次「保存成功却显示旧值」的机会。
     * @param {Object} data SettingVO
     */
    applyData(data) {
      const payload = data || {};
      this.form.saturationFactor = Number(payload.saturationFactor);
      this.form.onlineExcluded = payload.onlineExcluded;
      this.form.nearDays = payload.nearDays;
      this.updatedAt = payload.updatedAt || null;
      this.updatedBy = payload.updatedBy || null;
    },

    handleSave() {
      if (this.form.saturationFactor === null || this.form.saturationFactor === undefined) {
        this.$message.warning('请填写饱和度系数');
        return;
      }
      if (this.form.onlineExcluded === null || this.form.onlineExcluded === undefined) {
        this.$message.warning('请设置已投产任务是否移出已排期');
        return;
      }
      if (this.form.nearDays === null || this.form.nearDays === undefined) {
        this.$message.warning('请填写里程碑临近天数');
        return;
      }
      this.saving = true;
      saveConfig({
        saturationFactor: this.form.saturationFactor,
        onlineExcluded: this.form.onlineExcluded,
        nearDays: this.form.nearDays
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.applyData(res.data);
            this.$message.success('配置已保存，下一次核算立即生效');
            return;
          }
          // 失败不回滚表单：保留用户输入，避免重填
          this.$message.error(res.msg || '保存失败');
        })
        .catch(() => {
          this.$message.error('网络异常，保存失败');
        })
        .then(() => {
          this.saving = false;
        });
    }
  }
};
</script>

<style scoped>
.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-5);
}

.panel-title {
  margin: 0;
  font-size: var(--text-h4);
  line-height: var(--lh-h4);
  font-weight: 600;
  color: var(--color-neutral-900);
}

/* 表单行：标签定宽 180px，控件左对齐成一条竖线（ui.md §7.5 表单排版） */
.form-row {
  display: flex;
  align-items: flex-start;
  gap: var(--space-4);
  padding: var(--space-3) 0;
}

.form-label {
  flex: 0 0 180px;
  padding-top: 5px;
  font-size: var(--text-body);
  line-height: var(--lh-body);
  color: var(--color-neutral-700);
}

.required::before {
  content: "*";
  margin-right: var(--space-1);
  color: var(--color-danger);
}

.form-control {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
  min-width: 0;
}

.form-unit {
  font-size: var(--text-body);
  color: var(--color-neutral-600);
}

.form-hint {
  flex: 1 1 100%;
  margin: var(--space-1) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  padding-top: var(--space-5);
}

.state-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-3);
  min-height: 160px;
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

.skeleton-row {
  display: flex;
  align-items: center;
  gap: var(--space-4);
  padding: var(--space-3) 0;
}

.skeleton-label {
  width: 180px;
  height: 14px;
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-sm);
}

.skeleton-control {
  width: 160px;
  height: 32px;
  background-color: var(--color-neutral-100);
  border-radius: var(--radius-sm);
}
</style>
