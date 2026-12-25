package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.common.api.MissingItemsException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.MyAssignmentView;
import com.zxcampus.teaching.dto.PendingSubmissionView;
import com.zxcampus.teaching.dto.SubmissionReceiptView;
import com.zxcampus.teaching.dto.SubmissionRequest;
import com.zxcampus.teaching.dto.SubmissionView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.BatchReceiverEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionItemEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.BatchReceiverMapper;
import com.zxcampus.teaching.mapper.SubmissionItemMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙03：首次提交。只校验本次指定的必交项；缺项返回清单且不落库（前端保留已填内容）。
 * 分支地址只记录地址本身，snapshotSaved=false 时界面必须如实显示未留存快照。
 */
@Service
public class AssignmentSubmissionService {

    private static final String SNAPSHOT_NOTE = "仅记录分支地址，未留存当时的代码快照";

    private final SubmissionMapper submissionMapper;
    private final SubmissionItemMapper submissionItemMapper;
    private final BatchItemMapper batchItemMapper;
    private final BatchReceiverMapper receiverMapper;
    private final AssignmentBatchMapper batchMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;

    public AssignmentSubmissionService(
            SubmissionMapper submissionMapper,
            SubmissionItemMapper submissionItemMapper,
            BatchItemMapper batchItemMapper,
            BatchReceiverMapper receiverMapper,
            AssignmentBatchMapper batchMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access) {
        this.submissionMapper = submissionMapper;
        this.submissionItemMapper = submissionItemMapper;
        this.batchItemMapper = batchItemMapper;
        this.receiverMapper = receiverMapper;
        this.batchMapper = batchMapper;
        this.academicLookup = academicLookup;
        this.access = access;
    }

    @Transactional
    public SubmissionReceiptView submit(PlatformUserPrincipal principal, String batchIdText, SubmissionRequest request) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        AssignmentBatchEntity batch = requireBatch(batchId);
        if (!"PUBLISHED".equals(batch.getStatus())) {
            throw conflict("BATCH_NOT_OPEN", "该批次未发布或已结束，不能提交");
        }
        BatchReceiverEntity receiver = receiverMapper.selectOne(Wrappers.lambdaQuery(BatchReceiverEntity.class)
                .eq(BatchReceiverEntity::getBatchId, batchId)
                .eq(BatchReceiverEntity::getStudentId, me.studentId())
                .last("LIMIT 1"));
        if (receiver == null || receiver.getRevokedAt() != null) {
            throw TeachingAccess.forbidden("NOT_RECEIVER", "当前学生不在该批次接收名单内");
        }
        long existing = submissionMapper.selectCount(Wrappers.lambdaQuery(SubmissionEntity.class)
                .eq(SubmissionEntity::getBatchId, batchId)
                .eq(SubmissionEntity::getStudentId, me.studentId()));
        if (existing > 0) {
            throw conflict("SUBMISSION_ALREADY_EXISTS", "已提交过该批次，补交在下一阶段开放");
        }

        List<BatchItemEntity> batchItems = batchItemMapper.selectList(Wrappers.lambdaQuery(BatchItemEntity.class)
                .eq(BatchItemEntity::getBatchId, batchId)
                .orderByAsc(BatchItemEntity::getSortNo));
        Map<Long, BatchItemEntity> itemById = new HashMap<>();
        batchItems.forEach(item -> itemById.put(item.getId(), item));
        Map<Long, SubmissionRequest.Item> provided = validateProvidedItems(request.items(), itemById);

        List<String> missingCodes = new ArrayList<>();
        for (BatchItemEntity item : batchItems) {
            if (!Boolean.TRUE.equals(item.getRequiredFlag())) {
                continue;
            }
            SubmissionRequest.Item submitted = provided.get(item.getId());
            if (submitted == null || !hasContent(item.getItemType(), submitted)) {
                missingCodes.add(item.getItemCode());
            }
        }
        if (!missingCodes.isEmpty()) {
            throw new MissingItemsException(missingCodes);
        }

        String repoUrl = TeachingIds.blankToNull(request.repoUrl());
        String branchUrl = TeachingIds.blankToNull(request.branchUrl());
        if (repoUrl != null) {
            requireHttpUrl(repoUrl, "repoUrl");
        }
        if (branchUrl != null) {
            requireHttpUrl(branchUrl, "branchUrl");
        }
        if (repoUrl != null && batch.getReferenceRepoUrl() != null
                && normalizeUrl(repoUrl).equalsIgnoreCase(normalizeUrl(batch.getReferenceRepoUrl()))) {
            throw ApiException.badRequest("REFERENCE_REPO_NOT_ALLOWED", "参考项目地址不能充当个人作品，请提交个人仓库或分支");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SubmissionEntity submission = new SubmissionEntity();
        submission.setBatchId(batchId);
        submission.setStudentId(me.studentId());
        submission.setClassId(receiver.getClassId());
        submission.setVersionNo(1);
        submission.setStatus("SUBMITTED");
        submission.setSubmittedAt(now);
        submission.setFirstSubmissionFlag(true);
        submission.setSummary(TeachingIds.blankToNull(request.summary()));
        submission.setRepoUrl(repoUrl);
        submission.setBranchUrl(branchUrl);
        submission.setSnapshotSaved(false);
        submission.setSnapshotNote(branchUrl == null ? "未提交分支地址" : SNAPSHOT_NOTE);
        submission.setCreatedAt(now);
        submission.setUpdatedAt(now);
        try {
            submissionMapper.insert(submission);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("SUBMISSION_ALREADY_EXISTS", "已提交过该批次，补交在下一阶段开放");
        }

        for (BatchItemEntity item : batchItems) {
            SubmissionRequest.Item submitted = provided.get(item.getId());
            if (submitted == null) {
                continue;
            }
            SubmissionItemEntity entity = new SubmissionItemEntity();
            entity.setSubmissionId(submission.getId());
            entity.setBatchItemId(item.getId());
            entity.setItemType(item.getItemType());
            entity.setTextContent(TeachingIds.blankToNull(submitted.textContent()));
            entity.setFileId(TeachingIds.blankToNull(submitted.fileId()));
            entity.setExternalUrl(TeachingIds.blankToNull(submitted.externalUrl()));
            entity.setMissingFlag(false);
            entity.setSortNo(item.getSortNo());
            submissionItemMapper.insert(entity);
        }
        return new SubmissionReceiptView(
                String.valueOf(submission.getId()), String.valueOf(batchId), submission.getVersionNo(),
                submission.getStatus(), TeachingTime.toView(now), false, submission.getSnapshotNote());
    }

    public List<PendingSubmissionView> listForTeacher(
            PlatformUserPrincipal principal, String batchIdText, String statusText) {
        Long teacherId = access.requireTeacher(principal);
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        AssignmentBatchEntity batch = requireBatch(batchId);
        access.requireClassTeacher(principal, batch.getClassId());

        String status = TeachingIds.blankToNull(statusText);
        if (status != null && !Set.of("SUBMITTED", "RETURNED", "PASSED").contains(status.toUpperCase())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "status 必须为 SUBMITTED / RETURNED / PASSED");
        }
        var query = Wrappers.lambdaQuery(SubmissionEntity.class)
                .eq(SubmissionEntity::getBatchId, batchId)
                .orderByDesc(SubmissionEntity::getSubmittedAt);
        if (status != null) {
            query.eq(SubmissionEntity::getStatus, status.toUpperCase());
        }
        return submissionMapper.selectList(query).stream()
                .map(submission -> new PendingSubmissionView(
                        String.valueOf(submission.getId()), String.valueOf(submission.getStudentId()),
                        academicLookup.findStudentName(submission.getStudentId()), submission.getVersionNo(),
                        submission.getStatus(), TeachingTime.toView(submission.getSubmittedAt()),
                        Boolean.TRUE.equals(submission.getFirstSubmissionFlag())))
                .toList();
    }

    public SubmissionView detail(
            PlatformUserPrincipal principal, String batchIdText, String submissionIdText) {
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        Long submissionId = TeachingIds.parse(submissionIdText, "submissionId");
        SubmissionEntity submission = submissionMapper.selectById(submissionId);
        if (submission == null || !submission.getBatchId().equals(batchId)) {
            throw ApiException.notFound("SUBMISSION_NOT_FOUND", "未找到该提交记录");
        }
        AssignmentBatchEntity batch = requireBatch(batchId);
        if (access.isStudent(principal)) {
            TeachingAccess.StudentIdentity me = access.requireStudent(principal);
            if (!me.studentId().equals(submission.getStudentId())) {
                throw TeachingAccess.forbidden("NOT_SUBMISSION_OWNER", "只能查看本人的提交记录");
            }
        } else {
            Long teacherId = access.requireTeacher(principal);
            access.requireClassTeacher(principal, batch.getClassId());
        }

        Map<Long, BatchItemEntity> itemById = new HashMap<>();
        batchItemMapper.selectList(Wrappers.lambdaQuery(BatchItemEntity.class)
                        .eq(BatchItemEntity::getBatchId, batchId))
                .forEach(item -> itemById.put(item.getId(), item));
        List<SubmissionView.Item> items = submissionItemMapper.selectList(Wrappers.lambdaQuery(SubmissionItemEntity.class)
                        .eq(SubmissionItemEntity::getSubmissionId, submissionId)
                        .orderByAsc(SubmissionItemEntity::getSortNo))
                .stream()
                .map(item -> {
                    BatchItemEntity batchItem = itemById.get(item.getBatchItemId());
                    return new SubmissionView.Item(
                            String.valueOf(item.getBatchItemId()),
                            batchItem == null ? null : batchItem.getItemCode(),
                            batchItem == null ? null : batchItem.getItemName(),
                            item.getItemType(), item.getTextContent(), item.getFileId(), item.getExternalUrl(),
                            Boolean.TRUE.equals(item.getMissingFlag()));
                })
                .toList();
        List<SubmissionView.Version> versions = submissionMapper.selectList(Wrappers.lambdaQuery(SubmissionEntity.class)
                        .eq(SubmissionEntity::getBatchId, batchId)
                        .eq(SubmissionEntity::getStudentId, submission.getStudentId())
                        .orderByAsc(SubmissionEntity::getVersionNo))
                .stream()
                .map(version -> new SubmissionView.Version(
                        String.valueOf(version.getId()), version.getVersionNo(), version.getStatus(),
                        TeachingTime.toView(version.getSubmittedAt())))
                .toList();
        return new SubmissionView(
                String.valueOf(submission.getId()), String.valueOf(batchId),
                String.valueOf(submission.getStudentId()),
                academicLookup.findStudentName(submission.getStudentId()),
                String.valueOf(submission.getClassId()), submission.getVersionNo(), submission.getStatus(),
                TeachingTime.toView(submission.getSubmittedAt()), submission.getSummary(),
                submission.getRepoUrl(), submission.getBranchUrl(), Boolean.TRUE.equals(submission.getSnapshotSaved()),
                submission.getSnapshotNote(), items, versions);
    }

    public List<MyAssignmentView> myAssignments(PlatformUserPrincipal principal) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        List<BatchReceiverEntity> receivers = receiverMapper.selectList(Wrappers.lambdaQuery(BatchReceiverEntity.class)
                .eq(BatchReceiverEntity::getStudentId, me.studentId())
                .isNull(BatchReceiverEntity::getRevokedAt)
                .orderByDesc(BatchReceiverEntity::getReceivedAt));
        if (receivers.isEmpty()) {
            return List.of();
        }
        Set<Long> batchIds = new LinkedHashSet<>();
        receivers.forEach(receiver -> batchIds.add(receiver.getBatchId()));
        List<AssignmentBatchEntity> batches = batchMapper.selectList(Wrappers.lambdaQuery(AssignmentBatchEntity.class)
                .in(AssignmentBatchEntity::getId, batchIds)
                .in(AssignmentBatchEntity::getStatus, List.of("PUBLISHED", "CLOSED"))
                .orderByAsc(AssignmentBatchEntity::getDueAt));
        List<MyAssignmentView> views = new ArrayList<>();
        for (AssignmentBatchEntity batch : batches) {
            List<MyAssignmentView.Item> items = batchItemMapper.selectList(Wrappers.lambdaQuery(BatchItemEntity.class)
                            .eq(BatchItemEntity::getBatchId, batch.getId())
                            .orderByAsc(BatchItemEntity::getSortNo))
                    .stream()
                    .map(item -> new MyAssignmentView.Item(
                            String.valueOf(item.getId()), item.getItemCode(), item.getItemName(), item.getItemType(),
                            Boolean.TRUE.equals(item.getRequiredFlag()), item.getRemark()))
                    .toList();
            SubmissionEntity latest = submissionMapper.selectList(Wrappers.lambdaQuery(SubmissionEntity.class)
                            .eq(SubmissionEntity::getBatchId, batch.getId())
                            .eq(SubmissionEntity::getStudentId, me.studentId())
                            .orderByDesc(SubmissionEntity::getVersionNo)
                            .last("LIMIT 1"))
                    .stream().findFirst().orElse(null);
            views.add(new MyAssignmentView(
                    String.valueOf(batch.getId()), batch.getBatchNo(), batch.getTitle(),
                    batch.getTaskDescription(), batch.getScopeType(), TeachingTime.toView(batch.getDueAt()),
                    TeachingTime.toView(batch.getPublishedAt()),
                    latest == null ? null : latest.getStatus(),
                    latest == null ? null : latest.getVersionNo(), items));
        }
        return views;
    }

    private Map<Long, SubmissionRequest.Item> validateProvidedItems(
            List<SubmissionRequest.Item> items, Map<Long, BatchItemEntity> itemById) {
        Map<Long, SubmissionRequest.Item> provided = new HashMap<>();
        for (SubmissionRequest.Item item : items) {
            Long batchItemId = TeachingIds.parse(item.batchItemId(), "batchItemId");
            BatchItemEntity batchItem = itemById.get(batchItemId);
            if (batchItem == null) {
                throw ApiException.badRequest("UNKNOWN_BATCH_ITEM", "交付项不属于该批次：" + batchItemId);
            }
            if (provided.put(batchItemId, item) != null) {
                throw ApiException.badRequest("DUPLICATE_BATCH_ITEM", "同一交付项重复提交：" + batchItem.getItemCode());
            }
            String externalUrl = TeachingIds.blankToNull(item.externalUrl());
            if (externalUrl != null && Set.of("REPO_URL", "BRANCH_URL", "LINK").contains(batchItem.getItemType())) {
                requireHttpUrl(externalUrl, "items.externalUrl");
            }
        }
        return provided;
    }

    private static boolean hasContent(String itemType, SubmissionRequest.Item item) {
        return switch (itemType) {
            case "TEXT" -> TeachingIds.blankToNull(item.textContent()) != null;
            case "FILE" -> TeachingIds.blankToNull(item.fileId()) != null;
            case "REPO_URL", "BRANCH_URL", "LINK" -> TeachingIds.blankToNull(item.externalUrl()) != null;
            default -> false;
        };
    }

    private static void requireHttpUrl(String url, String fieldName) {
        String text = url.trim();
        if (!text.startsWith("http://") && !text.startsWith("https://")) {
            throw ApiException.badRequest("URL_INVALID", fieldName + " 必须为 http(s) 地址");
        }
    }

    private static String normalizeUrl(String url) {
        String text = url.trim();
        while (text.endsWith("/")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private AssignmentBatchEntity requireBatch(Long batchId) {
        AssignmentBatchEntity batch = batchMapper.selectById(batchId);
        if (batch == null) {
            throw ApiException.notFound("BATCH_NOT_FOUND", "未找到该作业批次");
        }
        return batch;
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
