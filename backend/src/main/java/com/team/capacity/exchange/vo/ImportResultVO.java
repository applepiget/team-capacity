package com.team.capacity.exchange.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 导入结果。
 *
 * <p>失败时也返回这个结构（{@code created=0}、{@code failed} 非空），
 * 因为前端要拿 {@code failed} 画表格：只给一句 msg 的话，用户还得自己回头找是哪几行。</p>
 */
@Data
public class ImportResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 回显上传的文件名：用户可能连着传几个文件，回显能确认处理的是哪一个 */
    private String fileName;

    /** 有效数据行数（不含表头、不含整行空行） */
    private Integer total;

    /** 本次新建的任务数；失败时恒为 0 */
    private Integer created;

    /** 本次追加需求项的已有任务数（任务编号已存在） */
    private Integer appended;

    /** 本次写入的需求项总数（成功时等于 total） */
    private Integer itemCreated;

    /** 因库中已存在同名任务而跳过的条数 */
    private Integer skipped;

    /** 被跳过的任务名，最多 100 条（超出只给计数，避免响应体过大） */
    private List<String> skippedNames = new ArrayList<>();

    /** 行级错误，最多 100 条，按行号升序 */
    private List<ImportFailureVO> failed = new ArrayList<>();

    /**
     * 行级错误的<b>总数</b>（可能大于 {@code failed.size()}）。
     *
     * <p>为什么单独给一个总数：{@code failed} 截断到 100 条是为了控制响应体，
     * 但「总共错了 37 处」和「只错了 3 处」对用户的决策完全不同（改一批再传 vs 整体重做）。
     * 让前端拿截断后的长度当总数，等于把 100 说成 500。</p>
     */
    private Integer failedCount;

    /**
     * 全零的结果，用于文件级失败（2007）时的响应体占位。
     *
     * @param fileName 文件名
     * @return 结果对象
     */
    public static ImportResultVO empty(String fileName) {
        ImportResultVO vo = new ImportResultVO();
        vo.setFileName(fileName);
        vo.setTotal(0);
        vo.setCreated(0);
        vo.setSkipped(0);
        vo.setFailedCount(0);
        return vo;
    }
}
