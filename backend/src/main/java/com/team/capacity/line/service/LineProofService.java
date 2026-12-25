package com.team.capacity.line.service;

import com.team.capacity.line.support.ProofFileData;
import com.team.capacity.line.vo.ProofUploadVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 条线证明图片服务：上传、存储与按记录数据范围读取。
 */
public interface LineProofService {

    /**
     * 上传证明图片（jpg/jpeg/png/webp，≤5MB；仅登录且绑定人员可上传）。
     *
     * @param file 上传文件
     * @return 文件 ID 与元数据
     */
    ProofUploadVO upload(MultipartFile file);

    /**
     * 读取证明图片（按绑定记录的数据范围校验可见性）。
     *
     * @param fileId 文件 ID
     * @return 二进制内容；文件不存在 1005、越权 1003
     */
    ProofFileData load(String fileId);
}
