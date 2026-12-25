<template>
  <div class="page">
    <h2 class="page-title">角色权限</h2>

    <div class="role-layout">
      <!-- 左：角色列表 -->
      <div class="panel role-side">
        <div class="role-side-head">
          <span class="role-side-title">角色列表</span>
          <el-button type="primary" size="small" @click="openCreate">新建角色</el-button>
        </div>
        <div v-loading="loading" class="role-list">
          <div v-if="!loading && roles.length === 0" class="role-empty">暂无角色</div>
          <div
            v-for="role in roles"
            :key="role.roleId"
            class="role-item"
            :class="{ 'is-active': role.roleId === selectedRoleId, 'is-off': role.status !== 1 }"
            @click="selectRole(role)"
          >
            <div class="role-item-top">
              <span class="role-item-name">{{ role.roleName }}</span>
              <span class="role-tag" :class="role.isSystem === 1 ? 'role-tag--sys' : 'role-tag--custom'">
                {{ role.isSystem === 1 ? '内置' : '自定义' }}
              </span>
              <span v-if="role.status !== 1" class="role-tag role-tag--off">已停用</span>
            </div>
            <div class="role-item-sub">{{ role.roleCode }} · {{ role.userCount }} 人 · {{ role.permCount }} 项权限</div>
          </div>
        </div>
      </div>

      <!-- 右：权限配置 -->
      <div class="panel role-main">
        <template v-if="selectedDetail">
          <div class="role-main-head">
            <div class="role-main-title-row">
              <h3 class="role-main-title">{{ selectedDetail.roleName }}</h3>
              <span class="role-code">{{ selectedDetail.roleCode }}</span>
              <span v-if="selectedDetail.isSystem === 1" class="role-tag role-tag--sys">内置</span>
              <span
                class="role-tag"
                :class="selectedDetail.dataScope === DATA_SCOPE_ALL ? 'role-tag--all' : 'role-tag--own'"
              >
                {{ dataScopeDesc(selectedDetail.dataScope) }}
              </span>
            </div>
            <p class="role-main-desc">{{ selectedDetail.description || '暂无描述' }}</p>
            <div class="role-main-actions">
              <el-button size="small" :disabled="isManagerSelected" @click="openEdit">编辑角色</el-button>
              <el-button
                v-if="selectedDetail.isSystem !== 1"
                size="small"
                :disabled="selectedDetail.status === 1 && selectedUserCount > 0"
                @click="handleToggleStatus"
              >
                {{ selectedDetail.status === 1 ? '停用角色' : '启用角色' }}
              </el-button>
              <el-button
                v-if="selectedDetail.isSystem !== 1"
                size="small"
                type="danger"
                plain
                :disabled="selectedUserCount > 0"
                @click="handleDelete"
              >
                删除角色
              </el-button>
            </div>
            <p v-if="selectedDetail.isSystem !== 1 && selectedUserCount > 0" class="role-main-tip">
              仍有 {{ selectedUserCount }} 个账号使用该角色，停用或删除前请先在「账号管理」调整账号角色。
            </p>
          </div>

          <div v-if="isManagerSelected" class="manager-tip">
            系统管理员为内置全权角色，权限固定为全部且不可修改；如需限制权限，请调整其他角色或新建自定义角色。
          </div>
          <div v-if="selectedDetail.status !== 1" class="manager-tip manager-tip--off">
            该角色已停用，绑定账号不再获得其权限；启用后才可重新分配。
          </div>

          <permission-tree
            v-model="draftPermissions"
            :tree="permissionTree"
            :disabled="isManagerSelected || selectedDetail.status !== 1"
          />

          <div class="role-main-foot">
            <span class="role-main-hint">保存后相关用户下一次操作即生效，无需重新登录</span>
            <el-button
              type="primary"
              :loading="saving"
              :disabled="isManagerSelected || selectedDetail.status !== 1"
              @click="handleSavePermissions"
            >
              保存权限
            </el-button>
          </div>
        </template>
        <div v-else class="role-main-empty">请在左侧选择角色查看与配置权限</div>
      </div>
    </div>

    <!-- 新建 / 编辑角色弹窗 -->
    <el-dialog
      :title="dialogMode === 'create' ? '新建角色' : '编辑角色'"
      :visible.sync="dialogVisible"
      width="760px"
      :close-on-click-modal="false"
    >
      <el-form ref="roleForm" :model="form" :rules="formRules" label-width="96px" size="small">
        <el-form-item label="角色编码" prop="roleCode">
          <el-input
            v-model="form.roleCode"
            :disabled="dialogMode === 'edit'"
            maxlength="32"
            placeholder="小写字母开头，仅含小写字母、数字、下划线，如 tester"
          />
        </el-form-item>
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="form.roleName" maxlength="50" placeholder="如 测试人员" />
        </el-form-item>
        <el-form-item label="数据范围" prop="dataScope">
          <el-radio-group v-model="form.dataScope">
            <el-radio v-for="item in dataScopeOptions" :key="item.value" :label="item.value">{{ item.label }}</el-radio>
          </el-radio-group>
          <p class="form-hint">{{ currentDataScopeDesc }}</p>
        </el-form-item>
        <el-form-item label="角色描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="200" placeholder="选填" />
        </el-form-item>
        <el-form-item label="权限点">
          <div class="dialog-tree">
            <permission-tree v-model="form.permissionCodes" :tree="permissionTree" />
          </div>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="dialogVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="dialogSaving" @click="submitDialog">确定</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import PermissionTree from '@/components/PermissionTree.vue';
import {
  createRole,
  deleteRole,
  getPermissionTree,
  getRoleDetail,
  listRole,
  setRoleStatus,
  updateRole
} from '@/api/roleApi';
import { CODE_SUCCESS, DATA_SCOPE_ALL, DATA_SCOPE_OPTIONS } from '@/constants';

/**
 * 角色权限页：左侧角色列表 + 右侧权限点分组配置；支持新建 / 编辑 / 停用 / 删除自定义角色。
 * manager 角色权限锁定全权（置灰）；内置角色不可停用/删除；有账号绑定的自定义角色不可停用/删除（后端同样校验）。
 */
export default {
  name: 'RoleList',
  components: { PermissionTree },
  data() {
    return {
      DATA_SCOPE_ALL,
      dataScopeOptions: DATA_SCOPE_OPTIONS,
      loading: false,
      roles: [],
      permissionTree: [],
      selectedRoleId: '',
      detail: null,
      draftPermissions: [],
      saving: false,
      dialogVisible: false,
      dialogMode: 'create',
      dialogSaving: false,
      form: {
        roleId: '',
        roleCode: '',
        roleName: '',
        dataScope: 'OWN',
        description: '',
        permissionCodes: []
      },
      formRules: {
        roleCode: [
          { required: true, message: '请输入角色编码', trigger: 'blur' },
          {
            pattern: /^[a-z][a-z0-9_]{1,31}$/,
            message: '小写字母开头，仅含小写字母、数字、下划线，长度 2~32 位',
            trigger: 'blur'
          }
        ],
        roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
        dataScope: [{ required: true, message: '请选择数据范围', trigger: 'change' }]
      }
    };
  },
  computed: {
    selectedRole() {
      return this.roles.filter(role => role.roleId === this.selectedRoleId)[0] || null;
    },
    selectedDetail() {
      return this.detail && this.detail.roleId === this.selectedRoleId ? this.detail : null;
    },
    selectedUserCount() {
      return this.selectedRole ? this.selectedRole.userCount : 0;
    },
    isManagerSelected() {
      return !!(this.selectedDetail && this.selectedDetail.roleCode === 'manager');
    },
    currentDataScopeDesc() {
      const matched = this.dataScopeOptions.filter(item => item.value === this.form.dataScope)[0];
      return matched ? matched.desc : '';
    }
  },
  created() {
    this.load();
  },
  methods: {
    dataScopeDesc(code) {
      const matched = this.dataScopeOptions.filter(item => item.value === code)[0];
      return matched ? matched.label : code;
    },

    load() {
      this.loading = true;
      Promise.all([listRole(), getPermissionTree()])
        .then(responses => {
          const roleRes = responses[0];
          const treeRes = responses[1];
          if (roleRes.code === CODE_SUCCESS) {
            this.roles = roleRes.data || [];
          } else {
            this.$message.error(roleRes.msg || '角色列表加载失败');
          }
          if (treeRes.code === CODE_SUCCESS) {
            this.permissionTree = treeRes.data || [];
          }
          this.ensureSelection();
        })
        .catch(() => {})
        .then(() => {
          this.loading = false;
        });
    },

    /** 维持当前选中角色；不存在则选第一个 */
    ensureSelection() {
      if (!this.roles.length) {
        this.selectedRoleId = '';
        this.detail = null;
        this.draftPermissions = [];
        return;
      }
      const exists = this.roles.some(role => role.roleId === this.selectedRoleId);
      if (!exists) {
        this.selectedRoleId = this.roles[0].roleId;
      }
      this.loadDetail();
    },

    selectRole(role) {
      if (role.roleId === this.selectedRoleId) {
        return;
      }
      this.selectedRoleId = role.roleId;
      this.detail = null;
      this.draftPermissions = [];
      this.loadDetail();
    },

    loadDetail() {
      const roleId = this.selectedRoleId;
      if (!roleId) {
        return;
      }
      getRoleDetail({ roleId })
        .then(res => {
          if (this.selectedRoleId !== roleId) {
            return;
          }
          if (res.code === CODE_SUCCESS && res.data) {
            this.detail = res.data;
            this.draftPermissions = (res.data.permissionCodes || []).slice();
          } else {
            this.$message.error(res.msg || '角色详情加载失败');
          }
        })
        .catch(() => {});
    },

    handleSavePermissions() {
      const detail = this.selectedDetail;
      if (!detail || this.isManagerSelected) {
        return;
      }
      this.saving = true;
      updateRole({
        roleId: detail.roleId,
        roleName: detail.roleName,
        description: detail.description || '',
        dataScope: detail.dataScope,
        permissionCodes: this.draftPermissions.slice()
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('权限已保存，相关用户下一次操作生效');
            this.refreshCurrent();
          } else {
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.saving = false;
        });
    },

    /** 重新加载列表与当前角色详情 */
    refreshCurrent() {
      const keepId = this.selectedRoleId;
      listRole()
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.roles = res.data || [];
            this.selectedRoleId = this.roles.some(role => role.roleId === keepId) ? keepId : this.selectedRoleId;
            this.ensureSelection();
          }
        })
        .catch(() => {});
    },

    resetForm() {
      this.form = {
        roleId: '',
        roleCode: '',
        roleName: '',
        dataScope: 'OWN',
        description: '',
        permissionCodes: []
      };
      this.$nextTick(() => {
        if (this.$refs.roleForm) {
          this.$refs.roleForm.clearValidate();
        }
      });
    },

    openCreate() {
      this.dialogMode = 'create';
      this.resetForm();
      this.dialogVisible = true;
    },

    openEdit() {
      const detail = this.selectedDetail;
      if (!detail || this.isManagerSelected) {
        return;
      }
      this.dialogMode = 'edit';
      this.form = {
        roleId: detail.roleId,
        roleCode: detail.roleCode,
        roleName: detail.roleName,
        dataScope: detail.dataScope,
        description: detail.description || '',
        permissionCodes: this.draftPermissions.slice()
      };
      this.dialogVisible = true;
      this.$nextTick(() => {
        if (this.$refs.roleForm) {
          this.$refs.roleForm.clearValidate();
        }
      });
    },

    submitDialog() {
      this.$refs.roleForm.validate(valid => {
        if (!valid) {
          return;
        }
        this.dialogSaving = true;
        const payload = {
          roleName: (this.form.roleName || '').trim(),
          dataScope: this.form.dataScope,
          description: (this.form.description || '').trim(),
          permissionCodes: (this.form.permissionCodes || []).slice()
        };
        const request = this.dialogMode === 'create'
          ? createRole(Object.assign({ roleCode: (this.form.roleCode || '').trim() }, payload))
          : updateRole(Object.assign({ roleId: this.form.roleId }, payload));
        request
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              this.$message.success(this.dialogMode === 'create' ? '角色已创建' : '角色已更新');
              this.dialogVisible = false;
              if (this.dialogMode === 'create' && res.data && res.data.roleId) {
                this.selectedRoleId = res.data.roleId;
              }
              this.refreshCurrent();
            } else {
              this.$message.error(res.msg || '保存失败');
            }
          })
          .catch(() => {})
          .then(() => {
            this.dialogSaving = false;
          });
      });
    },

    handleToggleStatus() {
      const detail = this.selectedDetail;
      if (!detail || detail.isSystem === 1) {
        return;
      }
      const next = detail.status === 1 ? 0 : 1;
      const text = next === 0 ? '确认停用角色「' + detail.roleName + '」？停用后绑定账号不再获得其权限。' : '确认启用角色「' + detail.roleName + '」？';
      this.$confirm(text, '提示', { type: 'warning' })
        .then(() => setRoleStatus({ roleId: detail.roleId, status: next }))
        .then(res => {
          if (res && res.code === CODE_SUCCESS) {
            this.$message.success(next === 1 ? '角色已启用' : '角色已停用');
            this.refreshCurrent();
          } else if (res) {
            this.$message.error(res.msg || '操作失败');
          }
        })
        .catch(() => {});
    },

    handleDelete() {
      const detail = this.selectedDetail;
      if (!detail || detail.isSystem === 1) {
        return;
      }
      this.$confirm('确认删除角色「' + detail.roleName + '」？删除后不可恢复。', '提示', { type: 'warning' })
        .then(() => deleteRole({ roleId: detail.roleId }))
        .then(res => {
          if (res && res.code === CODE_SUCCESS) {
            this.$message.success('角色已删除');
            this.selectedRoleId = '';
            this.detail = null;
            this.refreshCurrent();
          } else if (res) {
            this.$message.error(res.msg || '删除失败');
          }
        })
        .catch(() => {});
    }
  }
};
</script>

<style scoped>
.role-layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: var(--space-4);
  align-items: start;
  margin-top: var(--space-4);
}

.role-side,
.role-main {
  padding: var(--space-4);
}

.role-side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.role-side-title {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-neutral-800);
}

.role-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  min-height: 120px;
}

.role-empty {
  padding: var(--space-6) 0;
  text-align: center;
  font-size: var(--text-sm);
  color: var(--color-neutral-500);
}

.role-item {
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
  cursor: pointer;
  transition: border-color 0.15s, background-color 0.15s;
}

.role-item:hover {
  border-color: var(--color-primary-500);
  background-color: var(--color-primary-50);
}

.role-item.is-active {
  border-color: var(--color-primary-500);
  background-color: var(--color-primary-50);
}

.role-item.is-off {
  opacity: 0.62;
}

.role-item-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
}

.role-item-name {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.role-item-sub {
  margin-top: 2px;
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
}

.role-tag {
  display: inline-flex;
  align-items: center;
  height: 18px;
  padding: 0 6px;
  font-size: 11px;
  line-height: 1;
  border-radius: var(--radius-xs);
  border: 1px solid transparent;
  white-space: nowrap;
}

.role-tag--sys {
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-color: var(--color-primary-200);
}

.role-tag--custom {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
  border-color: var(--color-neutral-200);
}

.role-tag--off {
  color: var(--color-neutral-500);
  background-color: var(--color-neutral-100);
  border-color: var(--color-neutral-200);
}

.role-tag--all {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.role-tag--own {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-50);
  border-color: var(--color-neutral-200);
}

.role-main {
  min-height: 360px;
}

.role-main-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.role-main-title {
  margin: 0;
  font-size: var(--text-h3);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.role-code {
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
  font-family: Menlo, Consolas, monospace;
}

.role-main-desc {
  margin: var(--space-2) 0;
  font-size: var(--text-sm);
  color: var(--color-neutral-600);
}

.role-main-actions {
  display: flex;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
}

.role-main-tip {
  margin: 0 0 var(--space-3);
  font-size: var(--text-caption);
  color: var(--color-warning);
}

.manager-tip {
  margin-bottom: var(--space-3);
  padding: var(--space-2) var(--space-3);
  font-size: var(--text-sm);
  color: var(--color-neutral-700);
  background-color: var(--color-neutral-50);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
}

.manager-tip--off {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.role-main-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  margin-top: var(--space-4);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-neutral-200);
}

.role-main-hint {
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
}

.role-main-empty {
  padding: var(--space-8) 0;
  text-align: center;
  font-size: var(--text-sm);
  color: var(--color-neutral-500);
}

.form-hint {
  margin: var(--space-1) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.dialog-tree {
  max-height: 360px;
  overflow-y: auto;
  padding-right: var(--space-1);
}
</style>
