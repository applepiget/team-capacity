package com.team.capacity.exchange.service;

import com.team.capacity.exchange.vo.ImportResultVO;
import com.team.capacity.task.dto.TaskListQueryDTO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 数据交换服务：模板下载、任务导入、任务导出、全量备份。
 *
 * <p>四个能力里只有<b>导入</b>有副作用，其余三个都是只读生成字节流。
 * 模块本身零表：导入不记录批次（PRD 无要求，见方案 §3.1）。</p>
 */
public interface ExchangeService {

    /**
     * 生成任务导入模板（两个 sheet：任务导入 / 填写说明）。
     *
     * @return xlsx 字节
     */
    byte[] buildTaskTemplate();

    /**
     * 导入任务：解析 → 校验 → 批量创建。
     *
     * <p>文件级问题直接抛 {@code 2007}；行级问题<b>不抛异常</b>，而是回填到返回值的
     * {@code failed} 里（{@code created=0}），由 Controller 用三参 {@code Result} 构造 2004 ——
     * {@code BizException} 只带 code+msg，抛异常会让前端拿不到行级明细。</p>
     *
     * @param file 上传的 xlsx
     * @return 导入结果
     * @throws com.team.capacity.common.exception.BizException 文件级失败 {@code 2007}；
     *                                                        写阶段并发冲突 {@code 2004}
     */
    ImportResultVO importTasks(MultipartFile file);

    /**
     * 按列表筛选条件导出任务（14 列，前 11 列与模板同序）。
     *
     * @param query 与列表接口同一套筛选，{@code pageNo/pageSize} 被忽略
     * @return xlsx 字节
     * @throws com.team.capacity.common.exception.BizException 结果超过 10000 行 {@code 2004}
     */
    byte[] exportTasks(TaskListQueryDTO query);

    /**
     * 全量数据备份（5 个 sheet，只读快照，不承诺可回灌）。
     *
     * @return xlsx 字节
     */
    byte[] exportBackup();

    /**
     * 模板下载的文件名，形如 {@code 任务导入模板_20261208.xlsx}。
     *
     * <p>文件名由服务端给：三个下载接口的文件名格式必须一致（日期后缀、中文前缀），
     * 放在 Controller 里各写一遍就会出现「模板带日期、导出不带」这种不整齐。</p>
     *
     * @return 文件名
     */
    String templateFileName();

    /**
     * 任务导出的文件名，形如 {@code 任务导出_202612081635.xlsx}。
     *
     * @return 文件名
     */
    String exportFileName();

    /**
     * 备份导出的文件名，形如 {@code 团队产能数据备份_202612081635.xlsx}。
     *
     * @return 文件名
     */
    String backupFileName();
}
