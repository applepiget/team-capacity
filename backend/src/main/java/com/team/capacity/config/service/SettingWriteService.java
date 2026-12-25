package com.team.capacity.config.service;

import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.dto.SettingSaveDTO;

/**
 * 配置写服务：保存与懒初始化。
 *
 * <p>懒初始化放在写服务而不是读服务，是因为「无配置行」的处理本质是一次写：
 * 读路径只负责把结果交出去，不该顺手改库。</p>
 */
public interface SettingWriteService {

    /**
     * 确保配置行存在并返回快照：无行时按默认值插入并回写。
     *
     * <p>并发下两个请求同时插入，后到的会撞主键 {@code DuplicateKeyException} ——
     * 这不是错误，只是初始化竞争，吞掉后重查即可拿到对方写的行。</p>
     *
     * @return 配置快照，永不为 null
     */
    SettingSnapshot ensureInitialized();

    /**
     * 整体覆盖保存配置。三个字段全传，不做部分更新。
     *
     * @param saveDTO 保存入参
     * @return 保存后的最新快照
     * @throws com.team.capacity.common.exception.BizException 缺参或取值越界 {@code 1001}
     */
    SettingSnapshot save(SettingSaveDTO saveDTO);
}
