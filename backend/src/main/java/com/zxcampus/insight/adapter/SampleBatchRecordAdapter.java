package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.ReceiverRecord;
import com.zxcampus.insight.port.ReviewRecord;
import com.zxcampus.insight.port.ReviewRecord.ReviewResult;
import com.zxcampus.insight.port.SubmissionRecord;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 样例数据适配器（模拟，不是真实教学数据）。
 * 验收样例见需求 3.15 / 设计规范第 5、18 页：20 人接收，4 人待提交、3 人待审核、
 * 1 人待修改、12 人已通过；16 人提交过，其中 2 次补交，共 18 次提交。
 * 待 teaching 模块提供真实查询接口后替换为真实适配器。
 */
@Component
public class SampleBatchRecordAdapter implements BatchRecordQueryPort {

    public static final String SAMPLE_BATCH_ID = "sample-batch-01";
    public static final String EMPTY_BATCH_ID = "sample-batch-empty";

    private static final ZoneOffset CST = ZoneOffset.ofHours(8);

    private final Map<String, BatchRecord> batches;

    public SampleBatchRecordAdapter() {
        this.batches = Map.of(
                SAMPLE_BATCH_ID, sampleBatch(),
                EMPTY_BATCH_ID, emptyBatch()
        );
    }

    @Override
    public List<BatchSummary> listBatches() {
        return batches.values().stream()
                .map(batch -> new BatchSummary(
                        batch.batchId(),
                        batch.batchName(),
                        batch.className(),
                        batch.courseName(),
                        batch.deadline(),
                        batch.simulated()))
                .toList();
    }

    @Override
    public Optional<BatchRecord> findBatch(String batchId) {
        return Optional.ofNullable(batches.get(batchId));
    }

    private static BatchRecord sampleBatch() {
        List<ReceiverRecord> receivers = List.of(
                // 待审核：v1 退回后补交 v2
                receiver("s001", "20260101", "陈思宁",
                        reviewed(1, at(23, 14, 10), ReviewResult.RETURNED, at(23, 16, 30),
                                "缺少个人分支地址，补交时请填写本次作业仓库中的分支"),
                        submitted(2, at(24, 9, 5))),
                // 已通过：v1 退回，v2 通过
                receiver("s002", "20260102", "周子墨",
                        reviewed(1, at(23, 10, 5), ReviewResult.RETURNED, at(23, 11, 20),
                                "需求文档缺少验收范围，请补充后补交"),
                        reviewed(2, at(23, 15, 0), ReviewResult.PASSED, at(23, 16, 10), null)),
                receiver("s003", "20260103", "林可欣",
                        reviewed(1, at(23, 9, 40), ReviewResult.PASSED, at(23, 10, 50), null)),
                receiver("s004", "20260104", "黄泽宇",
                        reviewed(1, at(23, 20, 15), ReviewResult.PASSED, at(24, 9, 30), null)),
                receiver("s005", "20260105", "苏晓萌",
                        reviewed(1, at(24, 8, 50), ReviewResult.PASSED, at(24, 9, 40), null)),
                receiver("s006", "20260106", "吴嘉豪",
                        reviewed(1, at(24, 10, 10), ReviewResult.PASSED, at(24, 11, 5), null)),
                receiver("s007", "20260107", "郑婉清",
                        reviewed(1, at(24, 12, 20), ReviewResult.PASSED, at(24, 13, 15), null)),
                receiver("s008", "20260108", "冯浩然",
                        reviewed(1, at(24, 14, 0), ReviewResult.PASSED, at(24, 15, 20), null)),
                receiver("s009", "20260109", "蒋思远",
                        reviewed(1, at(24, 16, 45), ReviewResult.PASSED, at(24, 17, 40), null)),
                receiver("s010", "20260110", "沈雨桐",
                        reviewed(1, at(24, 19, 30), ReviewResult.PASSED, at(25, 8, 50), null)),
                receiver("s011", "20260111", "韩明哲",
                        reviewed(1, at(25, 9, 10), ReviewResult.PASSED, at(25, 9, 50), null)),
                receiver("s012", "20260112", "曹诗涵",
                        reviewed(1, at(25, 10, 30), ReviewResult.PASSED, at(25, 11, 20), null)),
                receiver("s013", "20260113", "许一鸣",
                        reviewed(1, at(25, 13, 0), ReviewResult.PASSED, at(25, 13, 45), null)),
                // 待审核：首次提交
                receiver("s014", "20260114", "邓欣怡",
                        submitted(1, at(25, 15, 20))),
                receiver("s015", "20260115", "罗天宇",
                        submitted(1, at(25, 18, 5))),
                // 待修改
                receiver("s016", "20260116", "高梓涵",
                        reviewed(1, at(24, 20, 40), ReviewResult.RETURNED, at(25, 8, 30),
                                "原型未标注核心流程，修改后补交")),
                // 待提交
                receiver("s017", "20260117", "梁博文"),
                receiver("s018", "20260118", "谢梦琪"),
                receiver("s019", "20260119", "唐健"),
                receiver("s020", "20260120", "严若溪")
        );
        return new BatchRecord(
                SAMPLE_BATCH_ID,
                "样例作业批次 · 需求文档与原型",
                "01 班",
                "Web 全栈实战",
                OffsetDateTime.of(2026, 12, 26, 18, 0, 0, 0, CST),
                true,
                receivers
        );
    }

    private static BatchRecord emptyBatch() {
        return new BatchRecord(
                EMPTY_BATCH_ID,
                "样例作业批次 · 空名单",
                "02 班",
                "Web 全栈实战",
                OffsetDateTime.of(2026, 12, 27, 18, 0, 0, 0, CST),
                true,
                List.of()
        );
    }

    private static OffsetDateTime at(int day, int hour, int minute) {
        return OffsetDateTime.of(2026, 12, day, hour, minute, 0, 0, CST);
    }

    private static ReceiverRecord receiver(String studentId, String studentNo, String studentName,
            SubmissionRecord... submissions) {
        return new ReceiverRecord(studentId, studentNo, studentName, List.of(submissions));
    }

    private static SubmissionRecord submitted(int versionNo, OffsetDateTime submittedAt) {
        return new SubmissionRecord(versionNo, submittedAt, null);
    }

    private static SubmissionRecord reviewed(int versionNo, OffsetDateTime submittedAt,
            ReviewResult result, OffsetDateTime decidedAt, String comment) {
        return new SubmissionRecord(versionNo, submittedAt, new ReviewRecord(result, decidedAt, comment));
    }
}
