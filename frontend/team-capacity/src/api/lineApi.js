import request from '@/plugins/axios';

const PREFIX = '/udp-aplt/team/line';

/**
 * 条线总览（年度 + 所选维度排名 + 参评成员）
 * @param {Object} params {year?, lineId?}
 * @returns {Promise} {code, msg, data}
 */
export const getLineOverview = params => request.post(PREFIX + '/overview', params || {});

/**
 * 综合排名
 * @param {Object} params {year?}
 * @returns {Promise} {code, msg, data}
 */
export const getComprehensiveRanking = params => request.post(PREFIX + '/comprehensiveRanking', params || {});

/**
 * 新增条线
 * @param {Object} params {lineName, leaderPersonId?, description?}
 * @returns {Promise} {code, msg, data:{lineId}}
 */
export const createLine = params => request.post(PREFIX + '/create', params);

/**
 * 编辑条线
 * @param {Object} params {lineId, lineName, leaderPersonId?, description?}
 * @returns {Promise} {code, msg, data:null}
 */
export const updateLine = params => request.post(PREFIX + '/update', params);

/**
 * 逻辑删除条线
 * @param {Object} params {lineId}
 * @returns {Promise} {code, msg, data:null}
 */
export const deleteLine = params => request.post(PREFIX + '/delete', params);

/**
 * 读取年度规则
 * @param {Object} params {year?}
 * @returns {Promise} {code, msg, data:SettingVO}
 */
export const getLineSetting = params => request.post(PREFIX + '/settingGet', params || {});

/**
 * 读取条线某年度的绩效指标与积分规则（全员可见）
 * @param {Object} params {lineId, year?}
 * @returns {Promise} {code, msg, data:LinePerfVO}
 */
export const getLinePerf = params => request.post(PREFIX + '/perfGet', params || {});

/**
 * 保存当前年度条线绩效指标与积分规则（仅管理员；仅作展示与人工加减分参考）
 * @param {Object} params {lineId, year, indicators:[{indicatorName,targetText,description}], rules:[{ruleName,ruleDesc}]}
 * @returns {Promise} {code, msg, data:LinePerfVO}
 */
export const saveLinePerf = params => request.post(PREFIX + '/perfSave', params);

/**
 * 保存当前年度规则（仅管理员）
 * @param {Object} params SettingSaveDTO
 * @returns {Promise} {code, msg, data:SettingVO}
 */
export const saveLineSetting = params => request.post(PREFIX + '/settingSave', params);

/**
 * 主观评价成员总览（全部参评成员 + 当前周期主观分与评价入口）
 * @param {Object} params {year?, periodType?, periodNo?}
 * @returns {Promise} {code, msg, data:EvaluationOverviewVO}
 */
export const getEvaluationOverview = params => request.post(PREFIX + '/evaluationOverview', params || {});

/**
 * 保存当前周期主观评价成员排名（仅管理员/团队负责人；允许并列名次）
 * @param {Object} params {year?, periodType?, periodNo?, items:[{personId, rankNo}]}
 * @returns {Promise} {code, msg, data:null}
 */
export const saveEvaluationRank = params => request.post(PREFIX + '/evaluationRankSave', params);

/**
 * 主观评价记录列表（支持 periodType/periodNo 周期过滤）
 * @param {Object} params EvaluationListQueryDTO
 * @returns {Promise} {code, msg, data:PageResult}
 */
export const listEvaluations = params => request.post(PREFIX + '/evaluationList', params || {});

/**
 * 提交主观评价（团队负责人或系统管理员）
 * @param {Object} params {evaluateePersonId, score, remark?, requestId?}
 * @returns {Promise} {code, msg, data:EvaluationVO}
 */
export const createEvaluation = params => request.post(PREFIX + '/evaluationCreate', params);

/**
 * 加减分记录列表
 * @param {Object} params ScoreListQueryDTO
 * @returns {Promise} {code, msg, data:PageResult}
 */
export const listScoreRecords = params => request.post(PREFIX + '/scoreRecordList', params || {});

/**
 * 新增加减分（仅该维度合格负责人）
 * @param {Object} params ScoreCreateDTO
 * @returns {Promise} {code, msg, data:ScoreRecordVO}
 */
export const createScoreRecord = params => request.post(PREFIX + '/scoreRecordCreate', params);

/**
 * 撤销加减分记录
 * @param {Object} params {recordId, reason}
 * @returns {Promise} {code, msg, data:null}
 */
export const revokeScoreRecord = params => request.post(PREFIX + '/scoreRecordRevoke', params);

/**
 * 上传证明图片（选填）
 * @param {File} file 图片文件
 * @returns {Promise} {code, msg, data:{fileId, fileName, contentType, size}}
 */
export const uploadProof = file => {
  const formData = new FormData();
  formData.append('file', file);
  return request.post(PREFIX + '/proofUpload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  });
};

/**
 * 读取证明图片二进制（axios 拦截器对 blob 原样返回 response）
 * @param {String} fileId 文件 ID
 * @returns {Promise} axios response（data 为 Blob）
 */
export const fetchProofFile = fileId =>
  request.post(PREFIX + '/proofFile', { fileId }, { responseType: 'blob' });
