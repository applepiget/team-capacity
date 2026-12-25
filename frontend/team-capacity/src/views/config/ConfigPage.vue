<template>
  <div class="page">
    <h2 class="page-title">系统配置</h2>

    <setting-form />
    <calendar-grid />

    <!--
      备份放在配置页而不是任务页：它的语义是「系统级留档」，与任务筛选无关；
      挂在任务列表的工具栏上会让人以为「备份的是当前筛选结果」。
    -->
    <div v-if="canBackup" class="panel">
      <div class="backup-head">
        <div>
          <h3 class="panel-title">数据备份</h3>
          <p class="backup-desc">
            导出一个含 5 个 sheet 的 xlsx：人员、任务、任务参与人、系统配置、工作日历。
            用于留档、交接或线下核对；它是一次只读快照，不用于回灌数据库。
          </p>
        </div>
        <el-button :loading="backupLoading" @click="handleBackup">导出全量备份</el-button>
      </div>
    </div>
  </div>
</template>

<script>
import SettingForm from './SettingForm.vue';
import CalendarGrid from './CalendarGrid.vue';
import { downloadBackup } from '@/api/exchangeApi';
import { PERM } from '@/constants';

export default {
  name: 'ConfigPage',
  components: {
    SettingForm,
    CalendarGrid
  },
  data() {
    return {
      backupLoading: false
    };
  },
  computed: {
    /** 数据备份卡片：需 exchange:backup 权限点（无权限时不渲染，接口同样校验） */
    canBackup() {
      return this.$store.getters.hasPermission(PERM.EXCHANGE_BACKUP);
    }
  },
  methods: {
    /**
     * 导出全量备份。
     * 失败时 err.message 已是后端给的中文提示（见 utils/download.js：
     * 二进制接口失败返回的是 JSON 信封，只有把 Blob 读成 JSON 才拿得到 msg）。
     */
    handleBackup() {
      this.backupLoading = true;
      downloadBackup()
        .catch(err => {
          this.$message.error((err && err.message) || '备份导出失败，请稍后重试');
        })
        .then(() => {
          this.backupLoading = false;
        });
    }
  }
};
</script>

<style scoped>
/* 页头副标题：说明「谁能改、改了什么时候生效」，避免系统管理员以为要重启（ui.md §5.2） */
.backup-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-4);
}

.backup-desc {
  margin: var(--space-1) 0 0;
  max-width: 620px;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}
</style>
