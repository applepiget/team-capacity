<template>
  <el-dialog
    :title="form.direction === 2 ? '条线减分' : '条线加分'"
    :visible.sync="dialogVisible"
    width="560px"
    :close-on-click-modal="false"
    @close="clear"
  >
    <el-form :model="form" label-width="96px" size="small">
      <el-form-item label="条线">
        <el-select v-model="form.lineId" placeholder="选择条线" style="width: 100%">
          <el-option v-for="line in lines" :key="line.lineId" :label="line.lineName" :value="line.lineId" />
        </el-select>
      </el-form-item>
      <el-form-item label="成员">
        <el-select
          v-model="form.memberPersonId"
          placeholder="选择参评成员"
          filterable
          :disabled="!!presetMemberId"
          style="width: 100%"
        >
          <el-option
            v-for="person in participants"
            :key="person.personId"
            :label="person.personName"
            :value="person.personId"
          />
        </el-select>
        <p v-if="presetMemberId" class="form-hint">成员已从列表带入；如需更换请关闭后重新点击对应成员。</p>
        <p v-if="isSelf" class="form-hint">本人操作仅允许加分；证明选填，可填文字说明或上传图片。</p>
      </el-form-item>
      <el-form-item label="方向">
        <el-radio-group v-model="form.direction">
          <el-radio :label="1"><span class="radio-add">加分</span></el-radio>
          <el-radio :label="2" :disabled="isSelf"><span class="radio-deduct">减分</span></el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="分值">
        <el-input v-model="form.amount" placeholder="0.01–20.00，最多 2 位小数" />
      </el-form-item>
      <el-form-item label="原因">
        <el-input v-model="form.reason" type="textarea" :rows="2" maxlength="200" placeholder="必填，2–200 字" />
      </el-form-item>
      <el-form-item label="文字证明">
        <el-input v-model="form.proofText" type="textarea" :rows="2" maxlength="500" placeholder="选填，≤500 字" />
      </el-form-item>
      <el-form-item label="图片证明">
        <el-button v-if="hasPersonId" size="mini" @click="chooseFile">上传图片</el-button>
        <input
          ref="fileInput"
          type="file"
          accept="image/jpeg,image/png,image/webp"
          multiple
          style="display:none"
          @change="onFiles"
        />
        <div class="proof-list">
          <div v-for="file in proofFiles" :key="file.fileId" class="proof-item">
            <span class="proof-name">{{ file.fileName }}</span>
            <el-button type="text" size="mini" @click="preview(file.fileId)">查看</el-button>
            <el-button type="text" size="mini" class="danger-text" @click="removeProof(file.fileId)">移除</el-button>
          </div>
        </div>
        <p class="form-hint">{{ hasPersonId ? "选填；jpg/png/webp，单张 ≤5MB，最多 3 张。" : "当前账号未绑定人员，仅支持文字证明。" }}</p>
      </el-form-item>
    </el-form>
    <div slot="footer">
      <el-button size="small" @click="dialogVisible = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="submit">
        {{ form.direction === 2 ? '确定减分' : '确定加分' }}
      </el-button>
    </div>

    <el-dialog title="证明图片" :visible.sync="previewVisible" width="640px" append-to-body>
      <div v-if="previewUrl" class="preview-box"><img :src="previewUrl" alt="证明图片" /></div>
    </el-dialog>
  </el-dialog>
</template>

<script>
import { CODE_SUCCESS } from '@/constants';
import { createScoreRecord, fetchProofFile, uploadProof } from '@/api/lineApi';

/**
 * 加减分弹窗：管理员/团队负责人可就任意有效条线加减分，条线负责人仅限本人负责条线；
 * 支持从成员行带入被加减分成员（锁定）与方向，标题/提交按钮随方向变化；证明选填。
 */
export default {
  name: 'ScoreDialog',
  props: {
    visible: { type: Boolean, default: false },
    lines: { type: Array, default: () => [] },
    participants: { type: Array, default: () => [] },
    presetLineId: { type: String, default: '' },
    presetDirection: { type: Number, default: 1 },
    presetMemberId: { type: String, default: '' }
  },
  data() {
    return {
      saving: false,
      uploading: false,
      form: {
        lineId: '',
        memberPersonId: '',
        direction: 1,
        amount: '',
        reason: '',
        proofText: ''
      },
      proofFiles: [],
      requestId: '',
      previewVisible: false,
      previewUrl: ''
    };
  },
  computed: {
    dialogVisible: {
      get() {
        return this.visible;
      },
      set(value) {
        this.$emit('update:visible', value);
      }
    },
    hasPersonId() {
      const info = this.$store.getters.userInfo;
      return !!(info && info.personId);
    },
    isSelf() {
      const myId = this.$store.getters.userInfo ? this.$store.getters.userInfo.personId : null;
      return !!myId && this.form.memberPersonId === myId;
    }
  },
  watch: {
    isSelf(value) {
      if (value) {
        this.form.direction = 1;
      }
    }
  },
  methods: {
    /** 父组件打开弹窗后调用 */
    prepare() {
      this.form = {
        lineId: this.presetLineId || (this.lines.length ? this.lines[0].lineId : ''),
        memberPersonId: this.presetMemberId || '',
        direction: this.presetDirection || 1,
        amount: '',
        reason: '',
        proofText: ''
      };
      this.proofFiles = [];
      this.requestId = this.uuid();
      const myId = this.$store.getters.userInfo ? this.$store.getters.userInfo.personId : null;
      if (myId && this.form.memberPersonId === myId) {
        this.form.direction = 1;
      }
    },
    clear() {
      this.form = { lineId: '', memberPersonId: '', direction: 1, amount: '', reason: '', proofText: '' };
      this.proofFiles = [];
      this.requestId = '';
    },
    uuid() {
      return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, ch => {
        const r = Math.floor(Math.random() * 16);
        const v = ch === 'x' ? r : ((r & 0x3) | 0x8);
        return v.toString(16);
      });
    },
    chooseFile() {
      if (this.proofFiles.length >= 3) {
        this.$message.warning('最多上传 3 张证明图片');
        return;
      }
      if (this.$refs.fileInput) {
        this.$refs.fileInput.value = '';
        this.$refs.fileInput.click();
      }
    },
    onFiles(event) {
      const files = Array.from(event.target.files || []);
      const remain = 3 - this.proofFiles.length;
      files.slice(0, remain).forEach(file => {
        if (file.size > 5 * 1024 * 1024) {
          this.$message.warning('单张图片不能超过 5MB：' + file.name);
          return;
        }
        this.uploading = true;
        uploadProof(file)
          .then(res => {
            if (res.code === CODE_SUCCESS && res.data) {
              this.proofFiles.push(res.data);
            } else {
              this.$message.error((res && res.msg) || '图片上传失败');
            }
          })
          .catch(() => {})
          .then(() => {
            this.uploading = false;
          });
      });
    },
    removeProof(fileId) {
      this.proofFiles = this.proofFiles.filter(file => file.fileId !== fileId);
    },
    preview(fileId) {
      fetchProofFile(fileId)
        .then(response => {
          const blob = response.data;
          if (!blob || blob.type.indexOf('image/') !== 0) {
            this.$message.error('证明图片读取失败');
            return;
          }
          this.previewUrl = URL.createObjectURL(blob);
          this.previewVisible = true;
        })
        .catch(() => this.$message.error('证明图片读取失败'));
    },
    submit() {
      if (!this.form.lineId) {
        this.$message.warning('请选择条线');
        return;
      }
      if (!this.form.memberPersonId) {
        this.$message.warning('请选择成员');
        return;
      }
      const amount = String(this.form.amount || '').trim();
      if (!/^\d{1,3}(\.\d{1,2})?$/.test(amount) || Number(amount) < 0.01 || Number(amount) > 20) {
        this.$message.warning('分值须为 0.01–20.00，最多 2 位小数');
        return;
      }
      const reason = (this.form.reason || '').trim();
      if (reason.length < 2 || reason.length > 200) {
        this.$message.warning('原因须为 2–200 个字符');
        return;
      }
      this.saving = true;
      createScoreRecord({
        lineId: this.form.lineId,
        memberPersonId: this.form.memberPersonId,
        direction: this.form.direction,
        amount,
        reason,
        proofText: this.form.proofText || '',
        proofFileIds: this.proofFiles.map(file => file.fileId),
        requestId: this.requestId
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            const action = this.form.direction === 1 ? '加分' : '减分';
            this.$message.success('已' + action + ' ' + Number(amount).toFixed(2));
            this.dialogVisible = false;
            this.$emit('success', res.data);
          } else {
            this.$message.error(res.msg || '提交失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.saving = false;
        });
    }
  }
};
</script>

<style scoped>
.form-hint { margin: var(--space-1) 0 0; font-size: var(--text-caption); line-height: var(--lh-caption); color: var(--color-neutral-500); }
.radio-add { color: var(--color-success); font-weight: 600; }
.radio-deduct { color: var(--color-danger); font-weight: 600; }
.proof-list { margin-top: var(--space-1); }
.proof-item { display: flex; align-items: center; gap: var(--space-2); font-size: var(--text-caption); color: var(--color-neutral-600); }
.proof-name { flex: 1 1 auto; word-break: break-all; }
.danger-text { color: var(--color-danger); }
.preview-box { display: flex; justify-content: center; max-height: 520px; overflow: auto; background-color: var(--color-neutral-50); }
.preview-box img { max-width: 100%; }
</style>
