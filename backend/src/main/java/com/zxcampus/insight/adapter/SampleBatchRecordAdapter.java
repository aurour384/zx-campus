package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.ReceiverRecord;
import com.zxcampus.insight.port.ReviewRecord;
import com.zxcampus.insight.port.ReviewRecord.ReviewResult;
import com.zxcampus.insight.port.SubmissionRecord;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 样例数据适配器（模拟，不是真实教学数据）。
 * 批次 6500（统计口径样例）与 6600（零接收）的编号、学生编号、提交与审核时间对齐
 * docs/teaching/samples/statistics-contract.json：20 人接收，16 人提交过，其中 2 次补交，
 * 共 18 次提交，12 人通过；提交率 80%、通过率 60%。学生姓名与 Sxxxx 学号为演示占位。
 * 默认启用（application.yml 中 zx.insight.batch.source 默认 sample），保持演示/验收的 6500/6600 口径；
 * zx.insight.batch.source=teaching 时切换为 {@link TeachingBatchRecordQueryAdapter} 读取真实批次。
 */
@Component
@ConditionalOnProperty(prefix = "zx.insight.batch", name = "source", havingValue = "sample")
public class SampleBatchRecordAdapter implements BatchRecordQueryPort {

    public static final String SAMPLE_BATCH_ID = "6500";
    public static final String EMPTY_BATCH_ID = "6600";

    private static final ZoneOffset CST = ZoneOffset.ofHours(8);

    private final Map<String, BatchRecord> batches;

    public SampleBatchRecordAdapter() {
        // 用有序 Map 固定批次顺序：6500（统计口径样例，20 人）在前，6600（零接收）在后，
        // 避免 Map.of 顺序随 JVM 重启变化导致页面默认选中零接收批次。
        Map<String, BatchRecord> ordered = new LinkedHashMap<>();
        ordered.put(SAMPLE_BATCH_ID, sampleBatch());
        ordered.put(EMPTY_BATCH_ID, emptyBatch());
        this.batches = Collections.unmodifiableMap(ordered);
    }

    @Override
    public List<BatchSummary> listBatches() {
        return batches.values().stream()
                .map(batch -> new BatchSummary(
                        batch.batchId(),
                        batch.batchName(),
                        null,
                        batch.className(),
                        batch.courseName(),
                        batch.deadline(),
                        batch.receivers().size(),
                        batch.simulated()))
                .toList();
    }

    @Override
    public Optional<BatchRecord> findBatch(String batchId) {
        return Optional.ofNullable(batches.get(batchId));
    }

    @Override
    public List<BatchSummary> listBatches(PlatformUserPrincipal principal) {
        requireTeacherViewer(principal);
        return listBatches();
    }

    @Override
    public Optional<BatchRecord> findBatch(PlatformUserPrincipal principal, String batchId) {
        requireTeacherViewer(principal);
        return findBatch(batchId);
    }

    private static void requireTeacherViewer(PlatformUserPrincipal principal) {
        boolean allowed = principal != null && (principal.getRoleCodes().contains("TEACHER")
                || principal.getRoleCodes().contains("ADMIN"));
        if (!allowed) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED",
                    "批次统计仅支持教师或管理员账号");
        }
    }

    private static BatchRecord sampleBatch() {
        List<ReceiverRecord> receivers = List.of(
                // 3101：v1 退回，v2 通过（补交 1 次）
                receiver("3101", "S3101", "陈思宁",
                        reviewed(1, at(21, 10, 0), ReviewResult.RETURNED, at(21, 15, 0),
                                "缺少个人分支地址，补交时请填写本次作业仓库中的分支"),
                        reviewed(2, at(22, 9, 0), ReviewResult.PASSED, at(22, 10, 0), null)),
                receiver("3102", "S3102", "周子墨",
                        reviewed(1, at(21, 10, 10), ReviewResult.PASSED, at(21, 15, 10), null)),
                receiver("3103", "S3103", "林可欣",
                        reviewed(1, at(21, 10, 20), ReviewResult.PASSED, at(21, 15, 20), null)),
                receiver("3104", "S3104", "黄泽宇",
                        reviewed(1, at(21, 10, 30), ReviewResult.PASSED, at(21, 15, 30), null)),
                receiver("3105", "S3105", "苏晓萌",
                        reviewed(1, at(21, 10, 40), ReviewResult.PASSED, at(21, 15, 40), null)),
                receiver("3106", "S3106", "吴嘉豪",
                        reviewed(1, at(21, 10, 50), ReviewResult.PASSED, at(21, 15, 50), null)),
                receiver("3107", "S3107", "郑婉清",
                        reviewed(1, at(21, 11, 0), ReviewResult.PASSED, at(21, 16, 0), null)),
                receiver("3108", "S3108", "冯浩然",
                        reviewed(1, at(21, 11, 10), ReviewResult.PASSED, at(21, 16, 10), null)),
                receiver("3109", "S3109", "蒋思远",
                        reviewed(1, at(21, 11, 20), ReviewResult.PASSED, at(21, 16, 20), null)),
                receiver("3110", "S3110", "沈雨桐",
                        reviewed(1, at(21, 11, 30), ReviewResult.PASSED, at(21, 16, 30), null)),
                receiver("3111", "S3111", "韩明哲",
                        reviewed(1, at(21, 11, 40), ReviewResult.PASSED, at(21, 17, 0), null)),
                receiver("3112", "S3112", "曹诗涵",
                        reviewed(1, at(21, 11, 50), ReviewResult.PASSED, at(21, 16, 50), null)),
                // 3113：v1 退回，v2 已提交待审核（补交 1 次）
                receiver("3113", "S3113", "许一鸣",
                        reviewed(1, at(21, 12, 0), ReviewResult.RETURNED, at(22, 9, 0),
                                "原型未标注核心流程，修改后补交"),
                        submitted(2, at(22, 15, 0))),
                // 3114、3115：首次提交待审核
                receiver("3114", "S3114", "邓欣怡",
                        submitted(1, at(21, 13, 0))),
                receiver("3115", "S3115", "罗天宇",
                        submitted(1, at(21, 13, 30))),
                // 3116：已退回待修改
                receiver("3116", "S3116", "高梓涵",
                        reviewed(1, at(21, 14, 0), ReviewResult.RETURNED, at(22, 9, 30),
                                "需求文档缺少验收范围，修改后补交")),
                // 3117–3120：待提交
                receiver("3117", "S3117", "梁博文"),
                receiver("3118", "S3118", "谢梦琪"),
                receiver("3119", "S3119", "唐健"),
                receiver("3120", "S3120", "严若溪")
        );
        return new BatchRecord(
                SAMPLE_BATCH_ID,
                "统计口径样例批次",
                "知行课堂-2026春-软件2班",
                "Web 全栈实战",
                OffsetDateTime.of(2026, 12, 22, 23, 59, 59, 0, CST),
                true,
                receivers
        );
    }

    private static BatchRecord emptyBatch() {
        return new BatchRecord(
                EMPTY_BATCH_ID,
                "零接收样例批次",
                "知行课堂-2026春-软件2班",
                "Web 全栈实战",
                OffsetDateTime.of(2026, 12, 22, 23, 59, 59, 0, CST),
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
