package com.team.capacity.line.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.common.api.Result;
import com.team.capacity.line.dto.ComprehensiveQueryDTO;
import com.team.capacity.line.dto.LineCreateDTO;
import com.team.capacity.line.dto.LineIdDTO;
import com.team.capacity.line.dto.LineOverviewQueryDTO;
import com.team.capacity.line.dto.LinePerfQueryDTO;
import com.team.capacity.line.dto.LinePerfSaveDTO;
import com.team.capacity.line.dto.LineUpdateDTO;
import com.team.capacity.line.dto.ProofFileQueryDTO;
import com.team.capacity.line.dto.SettingSaveDTO;
import com.team.capacity.line.dto.YearQueryDTO;
import com.team.capacity.line.service.LineManageService;
import com.team.capacity.line.service.LinePerfService;
import com.team.capacity.line.service.LineProofService;
import com.team.capacity.line.service.LineRankingService;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.support.ProofFileData;
import com.team.capacity.line.vo.ComprehensiveRankingVO;
import com.team.capacity.line.vo.LineCreateVO;
import com.team.capacity.line.vo.LineOverviewVO;
import com.team.capacity.line.vo.LinePerfVO;
import com.team.capacity.line.vo.ProofUploadVO;
import com.team.capacity.line.vo.SettingVO;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import java.io.IOException;
import java.net.URLEncoder;

/**
 * 条线管理（维度、排名、年度规则、证明图片）：全部 POST，令牌请求头 token。
 */
@RestController
@RequestMapping("/udp-aplt/team/line")
public class LineController {

    private final LineManageService manageService;

    private final LineRankingService rankingService;

    private final LineSettingService settingService;

    private final LineProofService proofService;

    private final LinePerfService perfService;

    public LineController(LineManageService manageService, LineRankingService rankingService,
                          LineSettingService settingService, LineProofService proofService,
                          LinePerfService perfService) {
        this.manageService = manageService;
        this.rankingService = rankingService;
        this.settingService = settingService;
        this.proofService = proofService;
        this.perfService = perfService;
    }

    /**
     * 维度总览与所选维度排名（全部登录角色可查看）。
     *
     * @param dto 年度与选中维度
     * @return 总览视图
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/overview")
    public Result<LineOverviewVO> overview(@RequestBody(required = false) LineOverviewQueryDTO dto) {
        return Result.ok(rankingService.overview(dto == null ? new LineOverviewQueryDTO() : dto));
    }

    /**
     * 综合排名（全部登录角色可查看；支持年度/季度/月度周期）。
     *
     * @param dto 年度与周期
     * @return 综合排名视图
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/comprehensiveRanking")
    public Result<ComprehensiveRankingVO> comprehensiveRanking(@RequestBody(required = false) ComprehensiveQueryDTO dto) {
        return Result.ok(rankingService.comprehensive(dto == null ? new ComprehensiveQueryDTO() : dto));
    }

    /**
     * 新增维度（仅系统管理员）。
     *
     * @param dto 入参
     * @return 新维度 ID
     */
    @RequirePermission(PermissionCodes.LINE_MANAGE)
    @PostMapping("/create")
    public Result<LineCreateVO> create(@Valid @RequestBody LineCreateDTO dto) {
        return Result.ok(manageService.create(dto));
    }

    /**
     * 编辑维度（仅系统管理员）。
     *
     * @param dto 入参
     * @return 空
     */
    @RequirePermission(PermissionCodes.LINE_MANAGE)
    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody LineUpdateDTO dto) {
        manageService.update(dto);
        return Result.ok();
    }

    /**
     * 逻辑删除维度（仅系统管理员，幂等）。
     *
     * @param dto 入参
     * @return 空
     */
    @RequirePermission(PermissionCodes.LINE_MANAGE)
    @PostMapping("/delete")
    public Result<Void> delete(@Valid @RequestBody LineIdDTO dto) {
        manageService.delete(dto);
        return Result.ok();
    }

    /**
     * 读取年度评分与排名规则（全部登录角色可查看）。
     *
     * @param dto 年度
     * @return 配置视图
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/settingGet")
    public Result<SettingVO> settingGet(@RequestBody(required = false) YearQueryDTO dto) {
        return Result.ok(settingService.get(dto == null ? null : dto.getYear()));
    }

    /**
     * 保存当前年度评分与排名规则（仅系统管理员）。
     *
     * @param dto 配置入参
     * @return 保存后的配置视图
     */
    @RequirePermission(PermissionCodes.LINE_MANAGE)
    @PostMapping("/settingSave")
    public Result<SettingVO> settingSave(@RequestBody SettingSaveDTO dto) {
        return Result.ok(settingService.save(dto));
    }

    /**
     * 读取条线某年度的绩效指标与积分规则（全部登录角色可查看）。
     *
     * @param dto 条线 ID 与年度
     * @return 配置视图
     */
    @RequirePermission(PermissionCodes.LOGIN)
    @PostMapping("/perfGet")
    public Result<LinePerfVO> perfGet(@RequestBody(required = false) LinePerfQueryDTO dto) {
        return Result.ok(perfService.get(dto == null ? new LinePerfQueryDTO() : dto));
    }

    /**
     * 保存当前年度条线绩效指标与积分规则（仅系统管理员；仅作展示与人工加减分参考）。
     *
     * @param dto 保存入参
     * @return 保存后的配置视图
     */
    @RequirePermission(PermissionCodes.LINE_MANAGE)
    @PostMapping("/perfSave")
    public Result<LinePerfVO> perfSave(@RequestBody LinePerfSaveDTO dto) {
        return Result.ok(perfService.save(dto));
    }

    /**
     * 上传证明图片（选填；jpg/jpeg/png/webp，≤5MB）。
     *
     * @param file 图片文件
     * @return 文件 ID 与元数据
     */
    @RequirePermission(PermissionCodes.LINE_SCORE)
    @PostMapping(value = "/proofUpload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ProofUploadVO> proofUpload(@RequestParam("file") MultipartFile file) {
        return Result.ok(proofService.upload(file));
    }

    /**
     * 读取证明图片（按绑定记录的数据范围校验）。
     *
     * @param dto      文件 ID
     * @param response HTTP 响应
     * @throws IOException 写流失败
     */
    @RequirePermission(PermissionCodes.LINE_RECORD_VIEW)
    @PostMapping("/proofFile")
    public void proofFile(@Valid @RequestBody ProofFileQueryDTO dto, HttpServletResponse response) throws IOException {
        ProofFileData data = proofService.load(dto.getFileId());
        response.setContentType(data.getContentType());
        response.setHeader("Content-Disposition",
                "inline; filename=\"" + URLEncoder.encode(data.getFileName(), "UTF-8") + "\"");
        response.setContentLength(data.getContent().length);
        response.getOutputStream().write(data.getContent());
    }
}
