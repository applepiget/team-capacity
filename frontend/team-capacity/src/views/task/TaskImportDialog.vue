<template>
  <el-dialog
    title="批量导入任务"
    :visible="visible"
    width="640px"
    :close-on-click-modal="false"
    @close="handleClose"
  >
    <!-- 选文件 / 待导入：说明始终可见，用户改完文件重新进来不必再找规则 -->
    <div v-if="state === 'pick' || state === 'ready'">
      <el-alert type="info" :closable="false" show-icon title="导入前请先下载模板，按 29 列表头逐列填写；表头名字不要改。">
        <div class="rules">
          <p>1. 单次最多 {{ limits.MAX_ROWS }} 行，文件不超过 {{ limits.MAX_FILE_MB }}MB，只支持 .xlsx；</p>
          <p>2. 一行对应一个需求项：任务编号、任务名称、需求项名称必填（不超过 24 / 100 / 200 字），同一任务的多行填写相同的任务编号与任务名称；</p>
          <p>3. 版本情况（有版本 / 仅配合测试）、总工作量、测试版本时间、正式版本时间、投产时间必填；模板不含计划起止日期，留空保持为空；同一任务各行的日期、版本情况、任务分类等公共字段必须一致；</p>
          <p>4. 导入按任务编号归并：同文件内相同任务编号+任务名称的多行合并为一个任务和多个需求项；库中已存在该任务编号时追加需求项，同名需求项会报冲突，「任务单状态」（如 归档）与任务状态（开发中/投产完成等）不是同一概念；</p>
          <p>5. 参与人、负责人、优先级、描述为兼容列（模板不含）：自行加表头即可填写，填写参与人时负责人必填且须在参与人之中。</p>
        </div>
      </el-alert>

      <div class="picker">
        <el-button :loading="downloadingTemplate" @click="handleDownloadTemplate">下载模板</el-button>
        <el-button type="primary" @click="chooseFile">选择文件</el-button>
        <input ref="fileInput" type="file" accept=".xlsx" class="file-input" @change="handleFileChange" />
        <span v-if="file" class="file-name">{{ file.name }}（{{ fileSizeText }}）</span>
        <span v-else class="file-name muted">未选择文件</span>
      </div>

      <p v-if="pickError" class="pick-error">{{ pickError }}</p>
    </div>

    <!-- 上传中 -->
    <div v-else-if="state === 'uploading'" class="center">
      <p class="state-title">正在导入，请勿关闭窗口…</p>
      <p class="hint">{{ file ? file.name : '' }}</p>
    </div>

    <!-- 成功（含全部跳过） -->
    <div v-else-if="state === 'success'" class="center">
      <i class="el-icon-success success-icon"></i>
      <p class="state-title">导入完成</p>
      <p class="summary">
        共 {{ result.total }} 行数据，新建任务 <strong>{{ result.created }}</strong> 个、追加需求项任务
        <strong>{{ result.appended || 0 }}</strong> 个，共写入 <strong>{{ result.itemCreated || 0 }}</strong> 个需求项。
      </p>
      <p v-if="result.skipped > 0" class="hint">
        {{ text.SKIPPED_REASON }}：{{ skippedText }}
      </p>
    </div>

    <!-- 文件级失败：一句话 -->
    <div v-else-if="state === 'fileError'" class="center">
      <i class="el-icon-warning error-icon"></i>
      <p class="state-title error">{{ text.NOT_WRITTEN }}</p>
      <p class="summary">{{ fileErrorMsg }}</p>
      <p class="hint">按提示改好后重新选择文件即可，库里没有任何改动。</p>
    </div>

    <!-- 行级失败：表格 -->
    <div v-else-if="state === 'rowError'">
      <p class="state-title error">{{ text.NOT_WRITTEN }}</p>
      <p class="summary">
        {{ result.failedCount }} 处问题，涉及共 {{ result.total }} 行数据中的若干行。请按行号在 Excel 里改完再传。
      </p>
      <el-table :data="result.failed" size="mini" border max-height="280">
        <el-table-column prop="row" label="行号" width="72" />
        <el-table-column prop="column" label="列" width="140" show-overflow-tooltip />
        <el-table-column prop="message" label="原因" />
      </el-table>
      <p v-if="truncated" class="hint">
        仅列出前 {{ result.failed.length }} 条，改完这些再传一次即可看到后续问题。
      </p>
    </div>

    <span slot="footer">
      <template v-if="state === 'pick' || state === 'ready'">
        <el-button @click="handleClose">取消</el-button>
        <el-button type="primary" :disabled="!file" :loading="state === 'uploading'" @click="handleImport">
          开始导入
        </el-button>
      </template>
      <template v-else-if="state === 'uploading'">
        <el-button disabled>导入中…</el-button>
      </template>
      <template v-else-if="state === 'success'">
        <el-button @click="handleClose">完成</el-button>
        <el-button type="primary" @click="reset">继续导入</el-button>
      </template>
      <template v-else>
        <el-button @click="handleClose">关闭</el-button>
        <el-button type="primary" @click="reset">重新上传</el-button>
      </template>
    </span>
  </el-dialog>
</template>

<script>
import { downloadTaskTemplate, importTasks } from '@/api/exchangeApi';
import { EXCHANGE_LIMITS, EXCHANGE_TEXT, IMPORT_STATE } from '@/constants/exchange';

/**
 * 导入弹窗：五态（pick / uploading / success / fileError / rowError）。
 *
 * 两条设计约束：
 * 1) **行级失败与文件级失败分开呈现**：行级给表格（能照着改），文件级只给一句话。
 *    靠 `failed.length === 0` 让前端猜是哪一种，等于把一个约定藏在数据形状里。
 * 2) **失败标题固定写「本批未写入任何任务」**：后端确实是整批不写（任一行失败即 0 写入），
 *    这句话决定了用户改完是「只补那几行」还是「怀疑已经导进去一半」。
 */
export default {
  name: 'TaskImportDialog',
  props: {
    visible: {
      type: Boolean,
      default: false
    }
  },
  data() {
    return {
      state: IMPORT_STATE.PICK,
      file: null,
      pickError: '',
      downloadingTemplate: false,
      fileErrorMsg: '',
      result: {
        total: 0,
        created: 0,
        skipped: 0,
        skippedNames: [],
        failed: [],
        failedCount: 0
      },
      limits: EXCHANGE_LIMITS,
      text: EXCHANGE_TEXT
    };
  },
  computed: {
    fileSizeText() {
      if (!this.file) {
        return '';
      }
      const mb = this.file.size / 1024 / 1024;
      // 小于 0.1MB 时按 KB 显示：模板文件通常只有几十 KB，显示「0.0MB」等于没显示
      return mb >= 0.1 ? `${mb.toFixed(1)}MB` : `${Math.max(1, Math.round(this.file.size / 1024))}KB`;
    },
    skippedText() {
      const names = this.result.skippedNames || [];
      const more = this.result.skipped - names.length;
      return more > 0 ? `${names.join('、')} 等 ${this.result.skipped} 条` : names.join('、');
    },
    truncated() {
      return (this.result.failedCount || 0) > (this.result.failed || []).length;
    }
  },
  methods: {
    chooseFile() {
      this.$refs.fileInput.click();
    },
    /**
     * 选文件：本地先挡扩展名与大小。
     * 不挡也能传，但用户会多等一次往返才被告知「只支持 .xlsx」。
     */
    handleFileChange(event) {
      const file = event.target.files && event.target.files[0];
      this.pickError = '';
      if (!file) {
        return;
      }
      if (!/\.xlsx$/i.test(file.name)) {
        this.pickError = '只支持 .xlsx 文件，请用 Excel 打开后「另存为」.xlsx';
        this.file = null;
        return;
      }
      if (file.size > this.limits.MAX_FILE_MB * 1024 * 1024) {
        this.pickError = `文件超过 ${this.limits.MAX_FILE_MB}MB，请拆分后分批导入`;
        this.file = null;
        return;
      }
      this.file = file;
      this.state = IMPORT_STATE.READY;
    },
    handleDownloadTemplate() {
      this.downloadingTemplate = true;
      downloadTaskTemplate()
        .catch(err => {
          this.$message.error((err && err.message) || this.text.TEMPLATE_FAILED);
        })
        .then(() => {
          this.downloadingTemplate = false;
        });
    },
    handleImport() {
      if (!this.file) {
        return;
      }
      const formData = new FormData();
      formData.append('file', this.file);
      this.state = IMPORT_STATE.UPLOADING;
      importTasks(formData)
        .then(res => {
          const data = res.data || {};
          if (res.code === 200) {
            this.result = Object.assign({}, this.result, data);
            this.state = IMPORT_STATE.SUCCESS;
            this.$emit('imported', data);
            return;
          }
          if (res.code === 2004) {
            // 行级失败：code=2004 且 data.failed 有值，data 为 null 时说明是写阶段并发冲突
            this.result = Object.assign({}, this.result, data);
            if (!data.failed || data.failed.length === 0) {
              this.fileErrorMsg = res.msg || '数据已变化，请重新上传';
              this.state = IMPORT_STATE.FILE_ERROR;
            } else {
              this.state = IMPORT_STATE.ROW_ERROR;
            }
            return;
          }
          this.fileErrorMsg = res.msg || '导入失败，请稍后重试';
          this.state = IMPORT_STATE.FILE_ERROR;
        })
        .catch(() => {
          this.fileErrorMsg = '导入请求失败，请检查网络后重试';
          this.state = IMPORT_STATE.FILE_ERROR;
        });
    },
    reset() {
      this.state = IMPORT_STATE.PICK;
      this.file = null;
      this.pickError = '';
      this.fileErrorMsg = '';
      this.result = { total: 0, created: 0, skipped: 0, skippedNames: [], failed: [], failedCount: 0 };
      if (this.$refs.fileInput) {
        this.$refs.fileInput.value = '';
      }
    },
    handleClose() {
      this.reset();
      this.$emit('update:visible', false);
    }
  }
};
</script>

<style scoped>
.rules {
  margin-top: var(--space-1);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
}

.rules p {
  margin: 2px 0;
}

.picker {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-top: var(--space-4);
}

/* 原生 input 只作为触发器：el-upload 的默认 UI 在「先选后传」的流程里会多一层状态 */
.file-input {
  display: none;
}

.file-name {
  font-size: var(--text-sm);
  color: var(--color-neutral-700);
  max-width: 280px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-name.muted {
  color: var(--color-neutral-400);
}

.pick-error {
  margin-top: var(--space-2);
  font-size: var(--text-sm);
  color: var(--color-danger-600, #f56c6c);
}

.center {
  text-align: center;
  padding: var(--space-4) 0;
}

.state-title {
  margin: var(--space-2) 0;
  font-size: var(--text-lg);
  font-weight: 600;
  color: var(--color-neutral-800);
}

/* 失败标题用红色：它是「什么都没写」的结论，不该和成功一样是中性色 */
.state-title.error {
  color: var(--color-danger-600, #f56c6c);
}

.summary {
  margin: var(--space-2) 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-700);
}

.hint {
  margin-top: var(--space-2);
  font-size: var(--text-sm);
  color: var(--color-neutral-500);
}

.success-icon {
  font-size: 40px;
  color: var(--color-success-600, #67c23a);
}

.error-icon {
  font-size: 40px;
  color: var(--color-warning-600, #e6a23c);
}
</style>
