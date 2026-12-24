package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

/**
 * 读取作业批次、接收人与提交/审核记录的只读端口。
 * 业务状态由 teaching 模块维护（乙），insight 只读取，不另存第二份状态。
 * 当前由 {@link com.zxcampus.insight.adapter.SampleBatchRecordAdapter} 提供样例数据，
 * 待 teaching 模块提供公开查询接口后替换为真实适配器。
 */
public interface BatchRecordQueryPort {

    List<BatchSummary> listBatches();

    Optional<BatchRecord> findBatch(String batchId);
}
