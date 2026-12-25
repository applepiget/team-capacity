<template>
  <div class="perm-tree">
    <div v-for="group in tree" :key="group.groupCode" class="perm-group">
      <div class="perm-group-head">
        <el-checkbox
          :value="groupAllChecked(group)"
          :indeterminate="groupIndeterminate(group)"
          :disabled="disabled"
          @input="toggleGroup(group, $event)"
        >
          <span class="perm-group-name">{{ group.groupName }}</span>
        </el-checkbox>
        <span class="perm-group-count">{{ groupCheckedCount(group) }} / {{ group.permissions.length }}</span>
      </div>
      <div class="perm-group-body">
        <el-checkbox
          v-for="item in group.permissions"
          :key="item.permCode"
          :value="isChecked(item.permCode)"
          :disabled="disabled"
          class="perm-item"
          @input="toggleItem(item.permCode, $event)"
        >
          <span class="perm-name">{{ item.permName }}</span>
          <span class="perm-code">{{ item.permCode }}</span>
        </el-checkbox>
      </div>
    </div>
  </div>
</template>

<script>
/**
 * 权限点分组勾选组件：受控组件（value + input 事件），角色权限页与新建/编辑角色弹窗共用。
 * 每组支持全选 / 半选；manager 角色由调用方传 disabled 置灰。
 */
export default {
  name: 'PermissionTree',
  props: {
    /** 权限分组树：[{ groupCode, groupName, permissions: [{ permCode, permName, description }] }] */
    tree: { type: Array, default: () => [] },
    /** 已勾选权限点编码数组 */
    value: { type: Array, default: () => [] },
    /** 是否禁用（manager 角色锁定全权） */
    disabled: { type: Boolean, default: false }
  },
  methods: {
    has(code) {
      return (this.value || []).indexOf(code) > -1;
    },
    isChecked(code) {
      return this.has(code);
    },
    groupCheckedCount(group) {
      return (group.permissions || []).filter(item => this.has(item.permCode)).length;
    },
    groupAllChecked(group) {
      const list = group.permissions || [];
      return list.length > 0 && this.groupCheckedCount(group) === list.length;
    },
    groupIndeterminate(group) {
      const count = this.groupCheckedCount(group);
      const total = (group.permissions || []).length;
      return count > 0 && count < total;
    },
    emit(next) {
      this.$emit('input', next);
    },
    toggleItem(code, checked) {
      const next = (this.value || []).slice();
      const idx = next.indexOf(code);
      if (checked && idx === -1) {
        next.push(code);
      }
      if (!checked && idx > -1) {
        next.splice(idx, 1);
      }
      this.emit(next);
    },
    toggleGroup(group, checked) {
      const codes = (group.permissions || []).map(item => item.permCode);
      let next = (this.value || []).filter(code => codes.indexOf(code) === -1);
      if (checked) {
        next = next.concat(codes);
      }
      this.emit(next);
    }
  }
};
</script>

<style scoped>
.perm-tree {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.perm-group {
  border: 1px solid var(--color-neutral-200);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.perm-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-2) var(--space-3);
  background-color: var(--color-neutral-50);
  border-bottom: 1px solid var(--color-neutral-200);
}

.perm-group-name {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-neutral-800);
}

.perm-group-count {
  font-size: var(--text-caption);
  color: var(--color-neutral-500);
  font-variant-numeric: tabular-nums;
}

.perm-group-body {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-1) var(--space-3);
  padding: var(--space-2) var(--space-3);
}

.perm-item {
  margin-right: 0;
  min-width: 0;
}

.perm-name {
  font-size: var(--text-sm);
  color: var(--color-neutral-800);
}

.perm-code {
  margin-left: var(--space-1);
  font-size: var(--text-caption);
  color: var(--color-neutral-400);
  font-family: Menlo, Consolas, monospace;
}
</style>
