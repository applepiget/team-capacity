package com.team.capacity.exchange.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.common.api.Result;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.exchange.domain.DownloadWriter;
import com.team.capacity.exchange.service.ExchangeService;
import com.team.capacity.exchange.vo.ImportResultVO;
import com.team.capacity.task.dto.TaskListQueryDTO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 数据交换入口：模板下载 / 任务导入 / 任务导出 / 全量备份。
 *
 * <p>四条全部 {@code POST}（ADR-005），全部限系统管理员（R-X20）。</p>
 *
 * <p>三条下载接口的签名是 {@code void + HttpServletResponse}：成功时响应体是 xlsx 二进制，
 * <b>不走 {code,msg,data} 信封</b>；失败时异常冒到 {@code GlobalExceptionHandler}，
 * 返回 HTTP 200 + JSON 信封（R-X21）。这样前端拦截器只有一条分支：
 * 看 {@code Content-Type}，是 JSON 就当业务失败处理。</p>
 */
@RestController
@RequestMapping("/udp-aplt/team/exchange")
public class ExchangeController {

    /** 模板下载的 ASCII 回退名，给不认 {@code filename*} 的老客户端 */
    private static final String ASCII_TEMPLATE = "task-template.xlsx";

    /** 任务导出的 ASCII 回退名 */
    private static final String ASCII_EXPORT = "task-export.xlsx";

    /** 备份导出的 ASCII 回退名 */
    private static final String ASCII_BACKUP = "team-capacity-backup.xlsx";

    /** 导入成功时的提示 */
    private static final String MSG_IMPORTED = "导入成功";

    private final ExchangeService exchangeService;

    private final DownloadWriter downloadWriter = new DownloadWriter();

    public ExchangeController(ExchangeService exchangeService) {
        this.exchangeService = exchangeService;
    }

    /**
     * API-23 模板下载。
     *
     * @param response HTTP 响应
     * @throws IOException 写流失败
     */
    @RequirePermission(PermissionCodes.EXCHANGE_IMPORT)
    @PostMapping("/taskTemplate")
    public void taskTemplate(HttpServletResponse response) throws IOException {
        byte[] content = exchangeService.buildTaskTemplate();
        downloadWriter.writeXlsx(response, exchangeService.templateFileName(), ASCII_TEMPLATE, content);
    }

    /**
     * API-24 任务导入。
     *
     * <p>行级失败用 {@code new Result<>(2004, msg, vo)} 三参构造返回：
     * 抛 {@code BizException} 只能带 code+msg，前端就拿不到 {@code failed} 明细了。</p>
     *
     * @param file 上传的 xlsx，字段名固定 {@code file}
     * @return 导入结果；行级失败时 code=2004 且 data 里有完整明细
     */
    @RequirePermission(PermissionCodes.EXCHANGE_IMPORT)
    @PostMapping("/taskImport")
    public Result<ImportResultVO> taskImport(@RequestParam("file") MultipartFile file) {
        ImportResultVO vo = exchangeService.importTasks(file);
        int failedCount = vo.getFailedCount() == null ? 0 : vo.getFailedCount();
        if (failedCount > 0) {
            StringBuilder msg = new StringBuilder("导入文件校验失败：")
                    .append(failedCount).append(" 处问题，本批未写入任何任务");
            if (vo.getFailed() != null && failedCount > vo.getFailed().size()) {
                msg.append("（仅列出前 ").append(vo.getFailed().size()).append(" 条）");
            }
            return new Result<>(ErrorCode.IMPORT_INVALID.getCode(), msg.toString(), vo);
        }
        return new Result<>(Result.SUCCESS_CODE, MSG_IMPORTED, vo);
    }

    /**
     * API-25 任务导出。
     *
     * @param query  与列表接口同一套筛选，{@code pageNo/pageSize} 被忽略
     * @param response HTTP 响应
     * @throws IOException 写流失败
     */
    @RequirePermission(PermissionCodes.EXCHANGE_EXPORT)
    @PostMapping("/taskExport")
    public void taskExport(@RequestBody(required = false) TaskListQueryDTO query,
                           HttpServletResponse response) throws IOException {
        byte[] content = exchangeService.exportTasks(query);
        downloadWriter.writeXlsx(response, exchangeService.exportFileName(), ASCII_EXPORT, content);
    }

    /**
     * API-26 全量备份导出。
     *
     * @param response HTTP 响应
     * @throws IOException 写流失败
     */
    @RequirePermission(PermissionCodes.EXCHANGE_BACKUP)
    @PostMapping("/backupExport")
    public void backupExport(HttpServletResponse response) throws IOException {
        byte[] content = exchangeService.exportBackup();
        downloadWriter.writeXlsx(response, exchangeService.backupFileName(), ASCII_BACKUP, content);
    }
}
