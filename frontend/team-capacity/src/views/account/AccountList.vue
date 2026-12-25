<template>
  <div class="page">
    <div class="page-head">
      <h2 class="page-title">账号管理</h2>
      <p class="page-desc">管理登录账号、绑定人员与角色；初始密码仅在创建或重置时展示一次。</p>
    </div>

    <!-- 概览：四个数字全部取自 /user/stats，前端不重算口径 -->
    <div class="stat-row">
      <div v-for="item in statCards" :key="item.key" class="stat-item">
        <span class="stat-icon">
          <app-icon :name="item.icon" :size="20" />
        </span>
        <div class="stat-body">
          <div
            class="stat-value"
            :class="{ 'stat-value--warn': item.key === 'mustChangePwdCount' && stats.mustChangePwdCount > 0 }"
          >
            {{ stats[item.key] }}
          </div>
          <div class="stat-label">{{ item.label }}</div>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="toolbar">
        <div class="filters">
          <el-input
            v-model="query.keyword"
            placeholder="按账号搜索"
            clearable
            prefix-icon="el-icon-search"
            style="width: 200px"
            @keyup.enter.native="handleSearch"
            @clear="handleSearch"
          />
          <el-select v-model="query.roleId" placeholder="全部角色" clearable style="width: 140px" @change="handleSearch">
            <el-option v-for="role in roleOptions" :key="role.roleId" :label="role.roleName" :value="role.roleId" />
          </el-select>
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="handleSearch">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button type="text" class="reset-btn" @click="resetQuery">重置</el-button>
        </div>
        <div class="toolbar-actions">
          <el-button :loading="batchCreating" @click="handleBatchCreate">
            <app-icon name="plus" :size="14" class="btn-icon" />批量创建账号
          </el-button>
          <el-button type="primary" @click="openCreate">新建账号</el-button>
        </div>
      </div>

      <el-table
        v-loading="loading && rows.length > 0"
        :data="rows"
        border
        class="account-table"
        :row-class-name="rowClassName"
      >
        <template slot="empty">
          <table-empty
            :loading="loading"
            :error="loadError"
            error-title="账号列表加载失败"
            empty-text="暂无账号"
            empty-hint="当前筛选条件下没有账号；可为在岗自有人员批量创建账号，或手工新建账号。"
            action-text="新建账号"
            :show-action="true"
            @retry="load"
            @action="openCreate"
          />
        </template>

        <el-table-column label="账号" min-width="220">
          <template slot-scope="scope">
            <div class="acct-cell">
              <span class="acct-avatar" :class="avatarClass(scope.row)">{{ avatarText(scope.row) }}</span>
              <div class="acct-main">
                <div class="acct-name-line">
                  <span class="account-name">{{ scope.row.username }}</span>
                  <span v-if="isSelf(scope.row)" class="mini-tag mini-tag--self">当前</span>
                  <span v-if="scope.row.mustChangePwd" class="mini-tag mini-tag--warn">待改密</span>
                </div>
                <div class="acct-sub">创建于 {{ scope.row.createdAt || '—' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="绑定人员" min-width="120">
          <template slot-scope="scope">
            <span v-if="scope.row.personName" class="person-name">{{ scope.row.personName }}</span>
            <el-tag v-else-if="scope.row.personDeleted" size="mini" type="warning">人员已删除</el-tag>
            <span v-else class="unbound-text">未绑定</span>
          </template>
        </el-table-column>

        <el-table-column label="角色" min-width="210">
          <template slot-scope="scope">
            <span v-if="!scope.row.roles || !scope.row.roles.length" class="muted-text">— 无角色</span>
            <div v-else class="role-cell">
              <span
                v-for="role in scope.row.roles"
                :key="role.roleId"
                class="role-chip"
                :class="roleClass(role.roleCode)"
              >
                {{ role.roleName }}
              </span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="90">
          <template slot-scope="scope">
            <span class="status-cell" :class="scope.row.status === 1 ? 'is-on' : 'is-off'">
              <span class="status-dot"></span>{{ scope.row.status === 1 ? '启用' : '停用' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="最近登录" width="160">
          <template slot-scope="scope">
            <span v-if="scope.row.lastLoginAt" class="num time-text">{{ scope.row.lastLoginAt }}</span>
            <span v-else class="muted-text">从未登录</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="304" fixed="right">
          <template slot-scope="scope">
            <div class="op-cell">
              <el-button type="text" class="op-btn" @click="openRoles(scope.row)">改角色</el-button>
              <el-button type="text" class="op-btn" @click="openBind(scope.row)">改绑定</el-button>
              <el-button type="text" class="op-btn" @click="handleResetPassword(scope.row)">重置密码</el-button>
              <el-button
                type="text"
                class="op-btn"
                :class="{ 'danger-text': scope.row.status === 1 }"
                :disabled="scope.row.status === 1 && isSelf(scope.row)"
                @click="handleToggleStatus(scope.row)"
              >
                {{ scope.row.status === 1 ? '停用' : '启用' }}
              </el-button>
              <el-button
                type="text"
                class="op-btn danger-text"
                :disabled="isSelf(scope.row)"
                @click="openDelete(scope.row)"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          background
          :current-page="query.pageNo"
          :page-size="query.pageSize"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <!-- 新建账号 -->
    <el-dialog title="新建账号" :visible.sync="createVisible" width="560px" :close-on-click-modal="false">
      <el-form ref="createForm" :model="createForm" :rules="createRules" label-width="96px" size="small">
        <el-form-item label="账号" prop="username">
          <el-input
            v-model="createForm.username"
            maxlength="32"
            placeholder="如 zhangsan"
            @input="onUsernameInput"
          />
          <p class="form-hint">3~32 位小写字母、数字、下划线、点或连字符；自动转为小写，创建后不可修改。</p>
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input v-model="createForm.password" maxlength="32" placeholder="留空由系统生成随机密码" />
          <p class="form-hint">留空时生成 16 位随机强口令并一次性展示；填写须为 8~32 位且同时包含大写字母、小写字母、数字和特殊字符。</p>
        </el-form-item>
        <el-form-item label="绑定人员" prop="personId">
          <el-select
            v-model="createForm.personId"
            placeholder="选填；选择系统中的在岗自有人员"
            clearable
            filterable
            style="width: 100%"
          >
            <el-option
              v-for="person in personOptions"
              :key="person.personId"
              :label="person.personName"
              :value="person.personId"
            >
              <span class="opt-name">{{ person.personName }}</span>
              <span class="opt-sub">{{ person.personTypeDesc || '' }}</span>
            </el-option>
          </el-select>
          <p class="form-hint">仅列在岗自有人员（外援不建账号）；一个人员只能绑定一个账号；团队成员须绑定本人，否则无法操作「本人相关」任务。</p>
        </el-form-item>
        <el-form-item label="角色" prop="roleIds">
          <el-select v-model="createForm.roleIds" multiple placeholder="至少选择一个角色" style="width: 100%">
            <el-option v-for="role in roleOptions" :key="role.roleId" :label="role.roleName" :value="role.roleId" />
          </el-select>
          <p class="form-hint">可多选；权限取所选角色并集，数据范围取最宽（任一角色为「全部数据」即全部数据）。</p>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="createForm.remark" maxlength="200" placeholder="选填" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="createVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="createSaving" @click="submitCreate">确定</el-button>
      </div>
    </el-dialog>

    <!-- 修改角色 -->
    <el-dialog title="修改角色" :visible.sync="rolesVisible" width="480px" :close-on-click-modal="false">
      <el-form label-width="84px" size="small">
        <el-form-item label="账号">
          <div class="dialog-acct-line">
            <span class="account-name">{{ rolesForm.username }}</span>
            <span class="dialog-sub">{{ rolesForm.personName || '未绑定人员' }}</span>
          </div>
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="rolesForm.roleIds" multiple placeholder="请选择角色（可清空）" style="width: 100%">
            <el-option v-for="role in roleOptions" :key="role.roleId" :label="role.roleName" :value="role.roleId" />
          </el-select>
          <p v-if="!rolesForm.roleIds.length" class="form-hint form-hint--warn">
            清空角色后该账号将无法登录，需重新分配角色或删除账号
          </p>
          <p class="form-hint">权限为所选角色权限并集；数据范围取最宽（任一角色为「全部数据」即全部数据）。保存后相关用户下一次操作生效。</p>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="rolesVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="rolesSaving" @click="submitRoles">确定</el-button>
      </div>
    </el-dialog>

    <!-- 修改绑定人员 -->
    <el-dialog title="修改绑定人员" :visible.sync="bindVisible" width="480px" :close-on-click-modal="false">
      <el-form label-width="84px" size="small">
        <el-form-item label="账号">
          <div class="dialog-acct-line">
            <span class="account-name">{{ bindForm.username }}</span>
            <span class="dialog-sub">当前：{{ bindForm.currentLabel }}</span>
          </div>
        </el-form-item>
        <el-form-item label="绑定人员">
          <el-select
            v-model="bindForm.personId"
            placeholder="选择在岗自有人员；清空表示解绑"
            clearable
            filterable
            style="width: 100%"
          >
            <el-option
              v-for="person in personOptions"
              :key="person.personId"
              :label="person.personName"
              :value="person.personId"
              :disabled="isPersonBoundByOther(person, bindForm.userId)"
            >
              <span class="opt-name">{{ person.personName }}</span>
              <span class="opt-sub">
                {{ isPersonBoundByOther(person, bindForm.userId) ? '已被其他账号绑定' : (person.personTypeDesc || '') }}
              </span>
            </el-option>
          </el-select>
          <p class="form-hint">仅列在岗自有人员（外援不建账号）；一个人员只能绑定一个账号；清空并保存即解除绑定。成员角色的「本人相关」数据范围按绑定人员判定。</p>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button size="small" @click="bindVisible = false">取消</el-button>
        <el-button size="small" type="primary" :loading="bindSaving" @click="submitBind">确定</el-button>
      </div>
    </el-dialog>

    <!-- 删除账号二次确认 -->
    <el-dialog title="删除账号" :visible.sync="deleteVisible" width="480px" :close-on-click-modal="false">
      <p class="delete-confirm-text">确认删除账号「{{ deleteForm.username }}」？删除后该账号与角色关联将被永久移除，账号名与绑定人员「{{ deleteForm.personName || '无' }}」释放，可用于重新建号。此操作不可恢复。</p>
      <p v-if="deleteError" class="delete-error">{{ deleteError }}</p>
      <div slot="footer">
        <el-button size="small" @click="closeDelete">取消</el-button>
        <el-button size="small" type="danger" :loading="deleteSaving" @click="submitDelete">确认删除</el-button>
      </div>
    </el-dialog>

    <!-- 一次性密码结果（新建 / 重置 / 批量创建共用） -->
    <el-dialog
      title="一次性密码（请立即保存）"
      :visible.sync="secretVisible"
      width="600px"
      :close-on-click-modal="false"
      @close="clearSecret"
    >
      <div class="secret-alert">
        <app-icon name="key" :size="16" />
        <span>以下初始密码仅在本次显示，关闭后无法再次查看；请复制并转交本人，首次登录需修改密码。</span>
      </div>
      <div class="secret-list">
        <div v-for="(item, idx) in secretItems" :key="idx" class="secret-card">
          <div class="secret-who">
            <span class="secret-avatar">{{ secretAvatar(item) }}</span>
            <div class="secret-ident">
              <div class="secret-person">{{ item.personName || '未绑定人员' }}</div>
              <div class="secret-account">{{ item.username }}</div>
            </div>
          </div>
          <div class="secret-pwd-box">
            <span class="secret-pwd">{{ item.password }}</span>
            <el-button type="text" size="small" @click="copyText(item.password)">
              <app-icon name="copy" :size="14" class="btn-icon" />复制
            </el-button>
          </div>
        </div>
      </div>
      <div slot="footer">
        <el-button v-if="secretItems.length > 1" size="small" @click="copyAllSecrets">复制全部</el-button>
        <el-button size="small" type="primary" @click="secretVisible = false">我已保存</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import AppIcon from '@/components/AppIcon.vue';
import TableEmpty from '@/components/TableEmpty.vue';
import { listPerson } from '@/api/personApi';
import { getRoleOptions } from '@/api/roleApi';
import {
  batchCreateUser,
  bindUserPerson,
  createUser,
  deleteUser,
  getUserStats,
  listUser,
  resetUserPassword,
  setUserStatus,
  updateUserRoles
} from '@/api/userApi';
import {
  CODE_SUCCESS,
  PERSON_TYPE_SELF,
  ROLE_MANAGER,
  ROLE_TEAM_LEADER,
  ROLE_MEMBER,
  ROLE_VIEWER
} from '@/constants';

/**
 * 账号管理页：账号列表（多角色标签）、新建、改角色（多选，可清空）、改绑定人员、重置密码、启停用、删除、批量创建。
 * 一次性密码只在接口响应中出现一次，通过结果弹窗展示，不写入本地存储。
 */
export default {
  name: 'AccountList',
  components: { AppIcon, TableEmpty },
  data() {
    return {
      statCards: [
        { key: 'total', label: '账号总数', icon: 'people' },
        { key: 'enabledCount', label: '启用中', icon: 'shield' },
        { key: 'disabledCount', label: '已停用', icon: 'ban' },
        { key: 'mustChangePwdCount', label: '待改密', icon: 'key' }
      ],
      stats: {
        total: 0,
        enabledCount: 0,
        disabledCount: 0,
        mustChangePwdCount: 0
      },
      query: {
        keyword: '',
        roleId: '',
        status: null,
        pageNo: 1,
        pageSize: 20
      },
      rows: [],
      total: 0,
      loading: false,
      loadError: '',
      roleOptions: [],
      personOptions: [],
      batchCreating: false,
      // 新建账号
      createVisible: false,
      createSaving: false,
      createForm: {
        username: '',
        password: '',
        personId: '',
        roleIds: [],
        remark: ''
      },
      createRules: {
        username: [
          { required: true, message: '请输入账号', trigger: 'blur' },
          {
            pattern: /^[a-z0-9_.-]{3,32}$/,
            message: '账号名须为 3~32 位小写字母、数字、下划线、点或连字符',
            trigger: 'blur'
          }
        ],
        roleIds: [{ type: 'array', required: true, message: '请至少选择一个角色', trigger: 'change' }]
      },
      // 改角色
      rolesVisible: false,
      rolesSaving: false,
      rolesForm: {
        userId: '',
        username: '',
        personName: '',
        roleIds: []
      },
      // 改绑定人员
      bindVisible: false,
      bindSaving: false,
      bindForm: {
        userId: '',
        username: '',
        currentLabel: '',
        personId: ''
      },
      // 删除账号
      deleteVisible: false,
      deleteSaving: false,
      deleteForm: {
        userId: '',
        username: '',
        personName: ''
      },
      deleteError: '',
      // 一次性密码结果
      secretVisible: false,
      secretItems: []
    };
  },
  computed: {
    currentUserId() {
      return this.$store.getters.userInfo ? this.$store.getters.userInfo.userId : '';
    }
  },
  created() {
    this.loadRoleOptions();
    this.loadStats();
    this.load();
  },
  methods: {
    isSelf(row) {
      return !!row && row.userId === this.currentUserId;
    },

    avatarText(row) {
      return (row && row.username ? row.username : '?').slice(0, 1).toUpperCase();
    },

    avatarClass(row) {
      const roles = (row && row.roles) || [];
      const code = roles.length ? roles[0].roleCode : '';
      if (code === ROLE_MANAGER) {
        return 'acct-avatar--manager';
      }
      if (code === ROLE_TEAM_LEADER) {
        return 'acct-avatar--leader';
      }
      if (code === ROLE_MEMBER) {
        return 'acct-avatar--member';
      }
      return 'acct-avatar--default';
    },

    roleClass(roleCode) {
      if (roleCode === ROLE_MANAGER) {
        return 'role-chip--manager';
      }
      if (roleCode === ROLE_TEAM_LEADER) {
        return 'role-chip--leader';
      }
      if (roleCode === ROLE_MEMBER) {
        return 'role-chip--member';
      }
      if (roleCode === ROLE_VIEWER) {
        return 'role-chip--viewer';
      }
      return 'role-chip--custom';
    },

    rowClassName({ row }) {
      return row.status === 1 ? '' : 'row-disabled';
    },

    secretAvatar(item) {
      return ((item && (item.personName || item.username)) || '?').slice(0, 1).toUpperCase();
    },

    loadRoleOptions() {
      getRoleOptions()
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.roleOptions = res.data || [];
          }
        })
        .catch(() => {});
    },

    loadPersonOptions() {
      // 仅自有在岗人员可绑定账号；外援不建号（Q-M05-04）
      listPerson({ status: 1, personType: PERSON_TYPE_SELF, pageNo: 1, pageSize: 100, sortBy: 'personName', sortOrder: 'asc' })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.personOptions = (res.data && res.data.list) || [];
          }
        })
        .catch(() => {});
    },

    loadStats() {
      getUserStats()
        .then(res => {
          if (res.code === CODE_SUCCESS && res.data) {
            this.stats = {
              total: res.data.total || 0,
              enabledCount: res.data.enabledCount || 0,
              disabledCount: res.data.disabledCount || 0,
              mustChangePwdCount: res.data.mustChangePwdCount || 0
            };
          }
        })
        .catch(() => {});
    },

    load() {
      this.loading = true;
      this.loadError = '';
      const params = Object.assign({}, this.query, {
        keyword: (this.query.keyword || '').trim(),
        roleId: this.query.roleId || '',
        status: this.query.status === null || this.query.status === '' ? null : this.query.status
      });
      listUser(params)
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.rows = (res.data && res.data.list) || [];
            this.total = (res.data && res.data.total) || 0;
          } else {
            this.loadError = res.msg || '账号列表加载失败';
          }
        })
        .catch(err => {
          this.loadError = (err && err.message) || '账号列表加载失败';
        })
        .then(() => {
          this.loading = false;
        });
    },

    reloadAll() {
      this.load();
      this.loadStats();
    },

    handleSearch() {
      this.query.pageNo = 1;
      this.load();
    },

    resetQuery() {
      this.query.keyword = '';
      this.query.roleId = '';
      this.query.status = null;
      this.query.pageNo = 1;
      this.load();
    },

    handlePageChange(pageNo) {
      this.query.pageNo = pageNo;
      this.load();
    },

    handleSizeChange(pageSize) {
      this.query.pageSize = pageSize;
      this.query.pageNo = 1;
      this.load();
    },

    onUsernameInput(val) {
      const lower = (val || '').toLowerCase();
      if (lower !== val) {
        this.createForm.username = lower;
      }
    },

    openCreate() {
      this.createForm = {
        username: '',
        password: '',
        personId: '',
        roleIds: [],
        remark: ''
      };
      this.createVisible = true;
      this.loadPersonOptions();
      this.$nextTick(() => {
        if (this.$refs.createForm) {
          this.$refs.createForm.clearValidate();
        }
      });
    },

    submitCreate() {
      this.$refs.createForm.validate(valid => {
        if (!valid) {
          return;
        }
        this.createSaving = true;
        createUser({
          username: (this.createForm.username || '').trim().toLowerCase(),
          password: this.createForm.password || '',
          personId: this.createForm.personId || null,
          roleIds: this.createForm.roleIds,
          remark: this.createForm.remark || ''
        })
          .then(res => {
            if (res.code === CODE_SUCCESS) {
              this.createVisible = false;
              this.$message.success('账号已创建');
              if (res.data && res.data.initialPassword) {
                const personName = this.findPersonName(this.createForm.personId);
                this.showSecret([{ username: res.data.username, personName: personName, password: res.data.initialPassword }]);
              }
              this.query.pageNo = 1;
              this.reloadAll();
            } else {
              this.$message.error(res.msg || '创建失败');
            }
          })
          .catch(() => {})
          .then(() => {
            this.createSaving = false;
          });
      });
    },

    findPersonName(personId) {
      if (!personId) {
        return '';
      }
      for (let i = 0; i < this.personOptions.length; i++) {
        if (this.personOptions[i].personId === personId) {
          return this.personOptions[i].personName || '';
        }
      }
      return '';
    },

    openRoles(row) {
      this.rolesForm = {
        userId: row.userId,
        username: row.username,
        personName: row.personName || '',
        roleIds: (row.roles || []).map(role => role.roleId)
      };
      this.rolesVisible = true;
    },

    submitRoles() {
      this.rolesSaving = true;
      const cleared = !this.rolesForm.roleIds.length;
      updateUserRoles({ userId: this.rolesForm.userId, roleIds: this.rolesForm.roleIds })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success(cleared
              ? '角色已清空，该账号将无法登录；重新分配角色后恢复'
              : '角色已更新，相关用户下一次操作生效');
            this.rolesVisible = false;
            this.reloadAll();
          } else {
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.rolesSaving = false;
        });
    },

    openBind(row) {
      this.bindForm = {
        userId: row.userId,
        username: row.username,
        currentLabel: row.personName || (row.personDeleted ? '人员已删除' : '未绑定'),
        personId: row.personId || ''
      };
      this.bindVisible = true;
      this.loadPersonOptions();
    },

    isPersonBoundByOther(person, userId) {
      if (!person || !person.personId) {
        return false;
      }
      return this.rows.some(row => row.personId === person.personId && row.userId !== userId);
    },

    submitBind() {
      this.bindSaving = true;
      bindUserPerson({
        userId: this.bindForm.userId,
        personId: this.bindForm.personId || null
      })
        .then(res => {
          if (res.code === CODE_SUCCESS) {
            this.$message.success('绑定关系已更新');
            this.bindVisible = false;
            this.reloadAll();
          } else {
            this.$message.error(res.msg || '保存失败');
          }
        })
        .catch(() => {})
        .then(() => {
          this.bindSaving = false;
        });
    },

    handleResetPassword(row) {
      this.$confirm('确认重置账号「' + row.username + '」的密码？重置后旧令牌立即失效，需使用临时密码重新登录。', '提示', {
        type: 'warning'
      })
        .then(() => resetUserPassword({ userId: row.userId }))
        .then(res => {
          if (res && res.code === CODE_SUCCESS) {
            this.showSecret([{ username: row.username, personName: row.personName || '', password: res.data.tempPassword }]);
            this.reloadAll();
          } else if (res) {
            this.$message.error(res.msg || '重置失败');
          }
        })
        .catch(() => {});
    },

    handleToggleStatus(row) {
      const next = row.status === 1 ? 0 : 1;
      const text = next === 0
        ? '确认停用账号「' + row.username + '」？停用后该账号立即无法访问系统。'
        : '确认启用账号「' + row.username + '」？';
      this.$confirm(text, '提示', { type: 'warning' })
        .then(() => setUserStatus({ userId: row.userId, status: next }))
        .then(res => {
          if (res && res.code === CODE_SUCCESS) {
            this.$message.success(next === 1 ? '账号已启用' : '账号已停用');
            this.reloadAll();
          } else if (res) {
            this.$message.error(res.msg || '操作失败');
          }
        })
        .catch(() => {});
    },

    openDelete(row) {
      this.deleteForm = {
        userId: row.userId,
        username: row.username,
        personName: row.personName || ''
      };
      this.deleteError = '';
      this.deleteVisible = true;
    },

    closeDelete() {
      this.deleteVisible = false;
      this.deleteError = '';
    },

    submitDelete() {
      this.deleteSaving = true;
      this.deleteError = '';
      deleteUser({ userId: this.deleteForm.userId })
        .then(res => {
          if (res && res.code === CODE_SUCCESS) {
            this.closeDelete();
            this.$message.success('账号已删除');
            this.reloadAll();
          } else {
            this.deleteError = (res && res.msg) || '删除失败，请重试';
          }
        })
        .catch(err => {
          this.deleteError = (err && err.message) || '删除失败，请重试';
        })
        .then(() => {
          this.deleteSaving = false;
        });
    },

    handleBatchCreate() {
      this.$confirm('为尚未绑定账号的在岗自有人员批量创建「团队成员」账号（不含外援）？账号名取姓名拼音（重名追加 01、02…），系统将生成随机强口令并一次性展示。', '提示', {
        type: 'warning'
      })
        .then(() => {
          this.batchCreating = true;
          return batchCreateUser();
        })
        .then(res => {
          this.batchCreating = false;
          if (!res || res.code !== CODE_SUCCESS) {
            if (res) {
              this.$message.error(res.msg || '批量创建失败');
            }
            return;
          }
          const accounts = (res.data && res.data.accounts) || [];
          if (!accounts.length) {
            this.$message.info('所有在岗自有人员均已绑定账号，无需创建');
            return;
          }
          this.$message.success('已创建 ' + accounts.length + ' 个账号');
          this.showSecret(accounts.map(item => ({
            username: item.username,
            personName: item.personName,
            password: item.initialPassword
          })));
          this.query.pageNo = 1;
          this.reloadAll();
        })
        .catch(() => {
          this.batchCreating = false;
        });
    },

    showSecret(items) {
      this.secretItems = items || [];
      this.secretVisible = true;
    },

    clearSecret() {
      this.secretItems = [];
    },

    copyText(text) {
      const fallback = () => {
        const ta = document.createElement('textarea');
        ta.value = text;
        ta.style.position = 'fixed';
        ta.style.opacity = '0';
        document.body.appendChild(ta);
        ta.select();
        try {
          document.execCommand('copy');
          this.$message.success('已复制');
        } catch (e) {
          this.$message.warning('复制失败，请手动复制');
        }
        document.body.removeChild(ta);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(() => this.$message.success('已复制')).catch(fallback);
      } else {
        fallback();
      }
    },

    copyAllSecrets() {
      const lines = this.secretItems.map(item =>
        (item.personName ? item.personName + ' ' : '') + item.username + ' / ' + item.password
      );
      this.copyText(lines.join('\n'));
    }
  }
};
</script>

<style scoped>
.page-head {
  margin-bottom: var(--space-4);
}

.page-head .page-title {
  margin-bottom: var(--space-1);
}

.page-desc {
  margin: 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

/* ---------- 概览卡片（与人员管理页同一套规范） ---------- */
.stat-row {
  display: flex;
  gap: var(--space-4);
  margin-bottom: var(--space-4);
}

.stat-item {
  display: flex;
  flex: 1 1 0;
  align-items: center;
  gap: var(--space-4);
  min-width: 0;
  padding: var(--space-5) var(--space-6);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-lg);
}

.stat-icon {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  color: var(--color-primary-600);
  background-color: var(--color-primary-50);
  border-radius: var(--radius-md);
}

.stat-body {
  min-width: 0;
}

.stat-value {
  font-size: var(--text-h2);
  line-height: var(--lh-h2);
  font-weight: 600;
  color: var(--color-primary-600);
  font-variant-numeric: tabular-nums;
}

.stat-value--warn {
  color: var(--color-warning);
}

.stat-label {
  margin-top: var(--space-1);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-500);
}

/* ---------- 工具栏 ---------- */
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  margin-bottom: var(--space-4);
}

.filters {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.toolbar-actions {
  display: flex;
  gap: var(--space-3);
}

.reset-btn {
  padding-left: var(--space-1);
  padding-right: var(--space-1);
  color: var(--color-neutral-500);
}

.btn-icon {
  margin-right: var(--space-1);
  vertical-align: -2px;
}

/* ---------- 表格 ---------- */
.account-table >>> .el-table__body td {
  padding: 10px 0;
}

.account-table >>> .el-table__body tr.row-disabled td {
  color: var(--color-neutral-400);
}

.account-table >>> .el-table__body tr.row-disabled .account-name,
.account-table >>> .el-table__body tr.row-disabled .acct-sub {
  color: var(--color-neutral-400);
}

.account-table >>> .el-table__body tr.row-disabled .acct-avatar {
  background-color: var(--color-neutral-100);
  color: var(--color-neutral-400);
}

.acct-cell {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.acct-avatar {
  display: inline-flex;
  flex: 0 0 32px;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: var(--radius-md);
  font-size: var(--text-sm);
  font-weight: 600;
}

.acct-avatar--manager {
  color: var(--color-primary-700);
  background-color: var(--color-primary-50);
}

.acct-avatar--leader {
  color: var(--color-info);
  background-color: var(--color-info-bg);
}

.acct-avatar--member {
  color: var(--color-success);
  background-color: var(--color-success-bg);
}

.acct-avatar--default {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
}

.acct-main {
  min-width: 0;
}

.acct-name-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
  line-height: 20px;
}

.account-name {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-neutral-900);
}

.acct-sub {
  margin-top: 2px;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-400);
  font-variant-numeric: tabular-nums;
}

.mini-tag {
  display: inline-flex;
  align-items: center;
  height: 18px;
  padding: 0 6px;
  font-size: var(--text-caption);
  line-height: 18px;
  border-radius: var(--radius-sm);
  white-space: nowrap;
}

.mini-tag--self {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
}

.mini-tag--warn {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
}

.person-name {
  font-size: var(--text-sm);
  color: var(--color-neutral-800);
}

.unbound-text {
  font-size: var(--text-sm);
  color: var(--color-neutral-400);
}

.muted-text {
  color: var(--color-neutral-400);
}

.role-cell {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
}

.role-chip {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  font-size: var(--text-caption);
  line-height: 22px;
  border: 1px solid transparent;
  border-radius: var(--radius-full);
  white-space: nowrap;
}

.role-chip--manager {
  color: var(--color-primary-700);
  background-color: var(--color-primary-50);
  border-color: var(--color-primary-200);
}

.role-chip--leader {
  color: var(--color-info);
  background-color: var(--color-info-bg);
  border-color: var(--color-info-border);
}

.role-chip--member {
  color: var(--color-success);
  background-color: var(--color-success-bg);
  border-color: var(--color-success-border);
}

.role-chip--viewer {
  color: var(--color-neutral-600);
  background-color: var(--color-neutral-100);
  border-color: var(--color-neutral-200);
}

.role-chip--custom {
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border-color: var(--color-warning-border);
}

.status-cell {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--text-sm);
  white-space: nowrap;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: var(--radius-full);
  background-color: currentColor;
}

.status-cell.is-on {
  color: var(--color-success);
}

.status-cell.is-off {
  color: var(--color-neutral-400);
}

.time-text {
  font-size: var(--text-sm);
  color: var(--color-neutral-600);
  white-space: nowrap;
}

.op-cell {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  white-space: nowrap;
}

.op-btn {
  padding: 0;
  font-size: var(--text-sm);
}

/* ---------- 分页 ---------- */
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--space-4);
}

/* ---------- 表单与弹窗 ---------- */
.form-hint {
  margin: var(--space-1) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}

.form-hint--warn {
  color: var(--color-warning);
}

.delete-confirm-text {
  margin: 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-neutral-800);
}

.delete-error {
  margin: var(--space-2) 0 0;
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-danger);
}

.opt-name {
  float: left;
}

.opt-sub {
  float: right;
  font-size: var(--text-caption);
  color: var(--color-neutral-400);
}

.dialog-acct-line {
  display: flex;
  align-items: baseline;
  gap: var(--space-2);
  line-height: 32px;
}

.dialog-sub {
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
}

/* ---------- 一次性密码 ---------- */
.secret-alert {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  padding: var(--space-3) var(--space-4);
  font-size: var(--text-sm);
  line-height: var(--lh-sm);
  color: var(--color-warning);
  background-color: var(--color-warning-bg);
  border: 1px solid var(--color-warning-border);
  border-radius: var(--radius-md);
}

.secret-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  max-height: 340px;
  overflow-y: auto;
  margin-top: var(--space-3);
}

.secret-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  background-color: var(--color-neutral-0);
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
}

.secret-who {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.secret-avatar {
  display: inline-flex;
  flex: 0 0 32px;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-primary-700);
  background-color: var(--color-primary-50);
  border-radius: var(--radius-md);
}

.secret-ident {
  min-width: 0;
}

.secret-person {
  font-size: var(--text-sm);
  font-weight: 600;
  line-height: 20px;
  color: var(--color-neutral-900);
}

.secret-account {
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
  font-family: var(--font-num);
}

.secret-pwd-box {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-1) var(--space-2) var(--space-1) var(--space-3);
  background-color: var(--color-neutral-50);
  border: 1px dashed var(--color-neutral-300);
  border-radius: var(--radius-md);
}

.secret-pwd {
  font-size: var(--text-body);
  font-weight: 600;
  line-height: 24px;
  letter-spacing: 0.5px;
  color: var(--color-neutral-900);
  font-family: Menlo, Consolas, monospace;
  word-break: break-all;
}
</style>
