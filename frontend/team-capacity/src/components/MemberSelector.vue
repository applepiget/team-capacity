<template>
  <div class="member-selector">
    <el-select
      v-model="selectedIds"
      multiple
      filterable
      placeholder="选择参与人"
      style="width: 100%"
    >
      <el-option
        v-for="item in options"
        :key="item.personId"
        :label="optionLabel(item)"
        :value="item.personId"
      />
    </el-select>

    <!-- 负责人用单选决定：后端要求「必须且只能有一个」，这里不给多选的机会 -->
    <el-table v-if="value.length" :data="value" size="mini" border class="member-table">
      <el-table-column label="参与人" min-width="160">
        <template slot-scope="scope">
          <span>{{ nameOf(scope.row.personId) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="开发任务" min-width="240">
        <template slot-scope="scope">
          <el-input
            size="mini"
            :value="scope.row.devTask"
            maxlength="500"
            placeholder="描述该成员在任务中的具体工作"
            @input="onDevTaskInput(scope.row.personId, $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="设为负责人" width="110" align="center">
        <template slot-scope="scope">
          <el-radio v-model="ownerId" :label="scope.row.personId">&nbsp;</el-radio>
        </template>
      </el-table-column>
    </el-table>
    <p v-if="!value.length" class="member-tip">
      {{ optional ? '当前版本情况为「仅配合测试」，可不选择参与人；如需指定负责人，至少选择 1 名并设为负责人' : '至少选择 1 名参与人，其中 1 人设为负责人' }}
    </p>
  </div>
</template>

<script>
export default {
  name: 'MemberSelector',
  props: {
    // [{ personId, isOwner }]，isOwner 只有一个是 1
    value: {
      type: Array,
      default: () => []
    },
    // [{ personId, personName, status, statusDesc }]，含编辑时任务已有的离场人员
    persons: {
      type: Array,
      default: () => []
    },
    // 是否允许不选参与人（版本情况为「仅配合测试」时为 true）
    optional: {
      type: Boolean,
      default: false
    }
  },
  computed: {
    options() {
      return this.persons;
    },
    selectedIds: {
      get() {
        return this.value.map(item => item.personId);
      },
      set(ids) {
        const kept = this.value.filter(item => ids.indexOf(item.personId) > -1);
        const added = ids
          .filter(id => !this.value.some(item => item.personId === id))
          .map(personId => ({ personId, isOwner: 0, devTask: '' }));
        const next = kept.concat(added);
        // 负责人被移除时自动把第一个选中的设为负责人，避免提交必然失败的 2002
        if (next.length && !next.some(item => item.isOwner === 1)) {
          next[0].isOwner = 1;
        }
        this.$emit('input', next);
      }
    },
    ownerId: {
      get() {
        const owner = this.value.filter(item => item.isOwner === 1)[0];
        return owner ? owner.personId : '';
      },
      set(personId) {
        this.$emit('input', this.value.map(item => Object.assign({}, item, {
          isOwner: item.personId === personId ? 1 : 0
        })));
      }
    }
  },
  methods: {
    optionLabel(item) {
      // 离场人员仍可保留在历史任务里，但要显式标注，避免误以为是可新增的人
      return item.status === 2 ? item.personName + '（已离场）' : item.personName;
    },
    nameOf(personId) {
      const matched = this.persons.filter(item => item.personId === personId)[0];
      return matched ? matched.personName : '未知人员';
    },
    onDevTaskInput(personId, value) {
      this.$emit('input', this.value.map(item => Object.assign({}, item, {
        devTask: item.personId === personId ? (value || '') : (item.devTask || '')
      })));
    }
  }
};
</script>

<style scoped>
.member-table {
  margin-top: var(--space-2);
}

.member-tip {
  margin: var(--space-2) 0 0;
  font-size: var(--text-caption);
  line-height: var(--lh-caption);
  color: var(--color-neutral-500);
}
</style>
