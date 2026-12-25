package com.zxcampus.insight.port;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import java.util.Optional;

/**
 * 读取作业批次、接收人与提交/审核记录的只读端口。
 * 业务状态由 teaching 模块维护（乙），insight 只读取，不另存第二份状态。
 * 默认由 {@link com.zxcampus.insight.adapter.SampleBatchRecordAdapter} 提供样例数据（批次 6500/6600，忽略当前登录人）；
 * zx.insight.batch.source=teaching 时由 TeachingBatchRecordQueryAdapter 复用乙的教学服务读取真实批次，
 * 并按当前登录教师的教学范围过滤。
 */
public interface BatchRecordQueryPort {

    List<BatchSummary> listBatches();

    Optional<BatchRecord> findBatch(String batchId);

    /** 按当前登录人范围列出批次；样例适配器忽略登录人，真实适配器按负责教师范围过滤。 */
    default List<BatchSummary> listBatches(PlatformUserPrincipal principal) {
        return listBatches();
    }

    /** 按当前登录人范围读取批次明细；样例适配器忽略登录人，真实适配器校验教学范围。 */
    default Optional<BatchRecord> findBatch(PlatformUserPrincipal principal, String batchId) {
        return findBatch(batchId);
    }
}
