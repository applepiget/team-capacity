package com.team.capacity.task.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;

/**
 * 新建任务入参。
 *
 * <p>不含状态字段：任务状态 10~50 由四个日期在落库后自动判定，不接收录入时选择。
 * 数值区间、0.5 步进、日期先后顺序不在注解里表达：这些规则的错误码是 2001（业务规则）
 * 而不是 1001（入参格式），由 TaskWriteService 统一判定，避免同类错误出现两种码。</p>
 */
@Data
public class TaskCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务编号，手工录入或导入模板提供，全局唯一，创建后不可修改 */
    @NotBlank(message = "任务编号不能为空")
    @Size(max = 24, message = "任务编号不能超过24个字符")
    private String taskNo;

    /** 任务名称，落库前 trim */
    @NotBlank(message = "任务名称不能为空")
    @Size(max = 100, message = "任务名称不能超过100个字符")
    private String taskName;

    /** 任务分类 */
    @Size(max = 32, message = "任务分类不能超过32个字符")
    private String taskCategory;

    /** 任务类型 */
    @Size(max = 32, message = "任务类型不能超过32个字符")
    private String taskType;

    /** 软件中心需求编号 */
    @Size(max = 64, message = "软件中心需求编号不能超过64个字符")
    private String softwareCenterReqNo;

    /** 牵头部门 */
    @Size(max = 100, message = "牵头部门不能超过100个字符")
    private String leadDeptName;

    /** 牵头产品 */
    @Size(max = 100, message = "牵头产品不能超过100个字符")
    private String leadProductName;

    /** 拟定批次 */
    @Size(max = 50, message = "拟定批次不能超过50个字符")
    private String plannedBatch;

    /** 任务单状态（新建/导入填写，如 归档；与任务流转状态 status 无关） */
    @Size(max = 32, message = "任务单状态不能超过32个字符")
    private String taskSheetStatus;

    /** 产品英文名称 */
    @Size(max = 100, message = "产品英文名称不能超过100个字符")
    private String productEnName;

    /** 版本情况：有版本 / 仅配合测试，新建/编辑必填（取值合法性由服务层校验） */
    @NotBlank(message = "版本情况不能为空")
    private String versionDesc;

    /** 实施部门名称 */
    @Size(max = 100, message = "实施部门名称不能超过100个字符")
    private String implDeptName;

    /** 实施团队名称 */
    @Size(max = 100, message = "实施团队名称不能超过100个字符")
    private String implTeamName;

    /** 描述 */
    @Size(max = 1000, message = "任务描述不能超过1000个字符")
    private String description;

    /** 计划开始日期（选填：导入任务模板不含该列；未填时测试版本时间前按开发中处理） */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate planStartDate;

    /** 计划结束日期（选填：导入任务模板不含该列） */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate planEndDate;

    /** 功能测试版本交付日期 */
    @NotNull(message = "功能测试交付日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate ftDate;

    /** 正式版本交付日期 */
    @NotNull(message = "正式版本交付日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate releaseDate;

    /** 投产日期 */
    @NotNull(message = "投产日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate prodDate;

    /**
     * 需求项集合：至少 1 项；任务级工作量（总工作量、功能/非功能/管控）由各需求项汇总计算，不接受直接录入。
     */
    @Valid
    private List<TaskItemDTO> items;

    /** 优先级，缺省按中处理 */
    private Integer priority;

    /**
     * 参与人集合，全量语义。
     *
     * <p>不加 {@code @NotEmpty}：任务写服务本身会校验（新建时为空返回 2002），
     * 而编辑导入任务时沿用「暂无参与人」的现状也必须能保存，否则改一个分类字段
     * 都会被要求先补参与人。</p>
     */
    @Valid
    private List<TaskMemberDTO> members;
}
