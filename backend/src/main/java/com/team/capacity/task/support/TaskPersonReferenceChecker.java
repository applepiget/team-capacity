package com.team.capacity.task.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.person.support.PersonReferenceChecker;
import com.team.capacity.task.entity.TaskMemberEntity;
import com.team.capacity.task.mapper.TaskMemberMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 人员删除前的引用校验：实现 M-01 声明的端口，销掉 NoopPersonReferenceChecker。
 *
 * <p>只读、单条查询、不抛业务异常——是否拒绝删除由 M-01 决定，本类只回答「有没有引用」。</p>
 */
@Component
public class TaskPersonReferenceChecker implements PersonReferenceChecker {

    private final TaskMemberMapper taskMemberMapper;

    public TaskPersonReferenceChecker(TaskMemberMapper taskMemberMapper) {
        this.taskMemberMapper = taskMemberMapper;
    }

    @Override
    public boolean hasTaskReference(String personId) {
        List<TaskMemberEntity> rows = taskMemberMapper.selectList(Wrappers.<TaskMemberEntity>lambdaQuery()
                .select(TaskMemberEntity::getId)
                .eq(TaskMemberEntity::getPersonId, personId));
        return !rows.isEmpty();
    }
}
