package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.common.api.MissingItemsException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformFileService;
import com.zxcampus.teaching.dto.MyAssignmentView;
import com.zxcampus.teaching.dto.PendingSubmissionView;
import com.zxcampus.teaching.dto.SubmissionReceiptView;
import com.zxcampus.teaching.dto.SubmissionRequest;
import com.zxcampus.teaching.dto.SubmissionReviewRequest;
import com.zxcampus.teaching.dto.SubmissionReviewView;
import com.zxcampus.teaching.dto.SubmissionView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.BatchReceiverEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionItemEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.BatchReceiverMapper;
import com.zxcampus.teaching.mapper.SubmissionItemMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙03 提交 / 续补交、乙04 退回与通过、乙05 历史回看。
 * 首次提交只校验本次指定的必交项；被退回后补交追加版本，旧版本与旧结论不覆盖。
 * 分支地址只记录地址本身，snapshotSaved=false 时界面必须如实显示未留存快照。
 */
@Service
public class AssignmentSubmissionService {

    private static final String SNAPSHOT_NOTE = "仅记录分支地址，未留存当时的代码快照";
    private static final Set<String> DECISIONS = Set.of("PASSED", "RETURNED");

    private final SubmissionMapper submissionMapper;
    private final SubmissionItemMapper submissionItemMapper;
    private final SubmissionReviewMapper reviewMapper;
    private final BatchItemMapper batchItemMapper;
    private final BatchReceiverMapper receiverMapper;
    private final AssignmentBatchMapper batchMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;
    private final PlatformFileService fileService;

    public AssignmentSubmissionService(
            SubmissionMapper submissionMapper,
            SubmissionItemMapper submissionItemMapper,
            SubmissionReviewMapper reviewMapper,
            BatchItemMapper batchItemMapper,
            BatchReceiverMapper receiverMapper,
            AssignmentBatchMapper batchMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access,
            PlatformFileService fileService) {
        this.submissionMapper = submissionMapper;
        this.submissionItemMapper = submissionItemMapper;
        this.reviewMapper = reviewMapper;
        this.batchItemMapper = batchItemMapper;
        this.receiverMapper = receiverMapper;
        this.batchMapper = batchMapper;
        this.academicLookup = academicLookup;
        this.access = access;
        this.fileService = fileService;
    }

    /**
     * 首次提交与被退回后的补交共用同一入口：
     * 无提交记录时按首次提交校验截止时间；上一版为 RETURNED 时追加版本并指向被补交版本；
     * 上一版待审核或已通过时拒绝，避免同一版本重复落库。
     */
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
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SubmissionEntity latest = latestSubmission(batchId, me.studentId());
        if (latest == null) {
            if (batch.getDueAt() != null && now.isAfter(batch.getDueAt())) {
                throw conflict("DEADLINE_PASSED", "已过截止时间，首次提交不再接收");
            }
        } else if ("SUBMITTED".equals(latest.getStatus())) {
            throw conflict("SUBMISSION_ALREADY_EXISTS", "第 " + latest.getVersionNo() + " 版待审核，不能重复提交");
        } else if ("PASSED".equals(latest.getStatus())) {
            throw conflict("SUBMISSION_ALREADY_PASSED", "该批次已通过，无需再提交");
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

        for (Map.Entry<Long, SubmissionRequest.Item> entry : provided.entrySet()) {
            BatchItemEntity batchItem = itemById.get(entry.getKey());
            String fileId = TeachingIds.blankToNull(entry.getValue().fileId());
            if ("FILE".equals(batchItem.getItemType()) && fileId != null) {
                fileService.requireOwnedSubmissionFile(principal, fileId, receiver.getClassId());
            }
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

        int versionNo = latest == null ? 1 : latest.getVersionNo() + 1;
        SubmissionEntity submission = new SubmissionEntity();
        submission.setBatchId(batchId);
        submission.setStudentId(me.studentId());
        submission.setClassId(receiver.getClassId());
        submission.setVersionNo(versionNo);
        submission.setStatus("SUBMITTED");
        submission.setSubmittedAt(now);
        submission.setFirstSubmissionFlag(latest == null);
        submission.setPreviousSubmissionId(latest == null ? null : latest.getId());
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
            throw conflict("SUBMISSION_ALREADY_EXISTS", "该批次已存在同版本提交，请刷新后重试");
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

    /**
     * 乙04：通过或退回。只允许该批负责老师在本人班级范围内下结论，且只能对最新版本下结论；
     * 对已下结论的版本再次提交结论视为改判：新增一轮，旧结论标记 superseded_by_id，不改写原件。
     */
    @Transactional
    public SubmissionReviewView review(PlatformUserPrincipal principal, String batchIdText, String submissionIdText,
            SubmissionReviewRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        Long submissionId = TeachingIds.parse(submissionIdText, "submissionId");
        AssignmentBatchEntity batch = requireBatch(batchId);
        access.requireClassTeacher(principal, batch.getClassId());

        SubmissionEntity submission = submissionMapper.selectById(submissionId);
        if (submission == null || !submission.getBatchId().equals(batchId)) {
            throw ApiException.notFound("SUBMISSION_NOT_FOUND", "未找到该提交记录");
        }
        String decision = request.decision().trim().toUpperCase(java.util.Locale.ROOT);
        if (!DECISIONS.contains(decision)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "decision 必须为 PASSED 或 RETURNED");
        }
        String comment = request.comment().trim();
        if (comment.isEmpty()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "审核意见不能为空");
        }
        String requiredFix = TeachingIds.blankToNull(request.requiredFix());
        if ("RETURNED".equals(decision) && requiredFix == null) {
            throw ApiException.badRequest("REQUIRED_FIX_REQUIRED", "退回时必须写明需补齐的材料");
        }
        long newer = submissionMapper.selectCount(Wrappers.lambdaQuery(SubmissionEntity.class)
                .eq(SubmissionEntity::getBatchId, batchId)
                .eq(SubmissionEntity::getStudentId, submission.getStudentId())
                .gt(SubmissionEntity::getVersionNo, submission.getVersionNo()));
        if (newer > 0) {
            throw conflict("SUBMISSION_SUPERSEDED", "该生已补交更新版本，请审核最新版本");
        }

        List<SubmissionReviewEntity> existing = reviewMapper.selectList(Wrappers.lambdaQuery(SubmissionReviewEntity.class)
                .eq(SubmissionReviewEntity::getSubmissionId, submissionId)
                .orderByAsc(SubmissionReviewEntity::getRoundNo));
        int roundNo = existing.stream()
                .map(SubmissionReviewEntity::getRoundNo)
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(0) + 1;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SubmissionReviewEntity review = new SubmissionReviewEntity();
        review.setSubmissionId(submissionId);
        review.setBatchId(batchId);
        review.setStudentId(submission.getStudentId());
        review.setVersionNo(submission.getVersionNo());
        review.setReviewerId(teacherId);
        review.setDecision(decision);
        review.setComment(comment);
        review.setRequiredFix(requiredFix);
        review.setRoundNo(roundNo);
        review.setReviewedAt(now);
        review.setCreatedAt(now);
        try {
            reviewMapper.insert(review);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("REVIEW_ROUND_CONFLICT", "该版本已产生并发结论，请刷新后重试");
        }
        existing.stream()
                .filter(item -> item.getSupersededById() == null)
                .max(Comparator.comparing(SubmissionReviewEntity::getRoundNo))
                .ifPresent(previous -> {
                    previous.setSupersededById(review.getId());
                    previous.setSupersededAt(now);
                    reviewMapper.updateById(previous);
                });
        submission.setStatus(decision);
        submission.setLatestReviewId(review.getId());
        submission.setUpdatedAt(now);
        submissionMapper.updateById(submission);
        return new SubmissionReviewView(
                String.valueOf(review.getId()), String.valueOf(submissionId), String.valueOf(submission.getStudentId()),
                submission.getVersionNo(), decision, comment, requiredFix, roundNo,
                TeachingTime.toView(now), String.valueOf(teacherId), academicLookup.findTeacherName(teacherId),
                null, null, decision);
    }

    /**
     * 待审/已审提交列表：教师按班级范围，管理员全量（丙01 管理待办与统计）。
     */
    public List<PendingSubmissionView> listForTeacher(
            PlatformUserPrincipal principal, String batchIdText, String statusText) {
        access.requireTeacherOrAdmin(principal);
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        AssignmentBatchEntity batch = requireBatch(batchId);
        if (!access.isAdmin(principal)) {
            access.requireClassTeacher(principal, batch.getClassId());
        }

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

    /** 乙05：本版原件 + 该生该批全部版本 + 每版全部审核结论；补交后旧版本仍可按 submissionId 打开。 */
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
            access.requireTeacherOrAdmin(principal);
            if (!access.isAdmin(principal)) {
                access.requireClassTeacher(principal, batch.getClassId());
            }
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

        List<SubmissionEntity> history = submissionMapper.selectList(Wrappers.lambdaQuery(SubmissionEntity.class)
                .eq(SubmissionEntity::getBatchId, batchId)
                .eq(SubmissionEntity::getStudentId, submission.getStudentId())
                .orderByAsc(SubmissionEntity::getVersionNo));
        Map<Long, List<SubmissionReviewEntity>> reviewsBySubmission =
                loadReviews(history.stream().map(SubmissionEntity::getId).toList());
        Map<Long, String> reviewerNames = new HashMap<>();
        List<SubmissionView.Version> versions = history.stream()
                .map(version -> new SubmissionView.Version(
                        String.valueOf(version.getId()), version.getVersionNo(),
                        version.getPreviousSubmissionId() == null ? null : String.valueOf(version.getPreviousSubmissionId()),
                        version.getStatus(), TeachingTime.toView(version.getSubmittedAt()),
                        reviewsBySubmission.getOrDefault(version.getId(), List.of()).stream()
                                .map(item -> toReview(item, reviewerNames))
                                .toList()))
                .toList();
        boolean latestVersion = history.stream()
                .map(SubmissionEntity::getVersionNo)
                .max(Comparator.naturalOrder())
                .map(versionNo -> versionNo.equals(submission.getVersionNo()))
                .orElse(true);
        List<SubmissionReviewEntity> ownReviews = reviewsBySubmission.getOrDefault(submissionId, List.of());
        SubmissionView.Review latestReview = ownReviews.stream()
                .filter(item -> item.getSupersededById() == null)
                .max(Comparator.comparing(SubmissionReviewEntity::getRoundNo))
                .map(item -> toReview(item, reviewerNames))
                .orElse(null);
        return new SubmissionView(
                String.valueOf(submission.getId()), String.valueOf(batchId),
                String.valueOf(submission.getStudentId()),
                academicLookup.findStudentName(submission.getStudentId()),
                String.valueOf(submission.getClassId()), submission.getVersionNo(), submission.getStatus(),
                TeachingTime.toView(submission.getSubmittedAt()), submission.getSummary(),
                submission.getRepoUrl(), submission.getBranchUrl(), Boolean.TRUE.equals(submission.getSnapshotSaved()),
                submission.getSnapshotNote(), latestVersion,
                latestVersion && "RETURNED".equals(submission.getStatus()),
                items, versions, latestReview);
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
            SubmissionEntity latest = latestSubmission(batch.getId(), me.studentId());
            SubmissionReviewEntity review = latest == null || latest.getLatestReviewId() == null
                    ? null : reviewMapper.selectById(latest.getLatestReviewId());
            views.add(new MyAssignmentView(
                    String.valueOf(batch.getId()), batch.getBatchNo(), batch.getTitle(),
                    batch.getTaskDescription(), batch.getScopeType(), TeachingTime.toView(batch.getDueAt()),
                    TeachingTime.toView(batch.getPublishedAt()),
                    latest == null ? null : String.valueOf(latest.getId()),
                    latest == null ? null : latest.getStatus(),
                    latest == null ? null : latest.getVersionNo(),
                    review == null ? null : review.getDecision(),
                    review == null ? null : review.getComment(),
                    review == null ? null : review.getRequiredFix(),
                    review == null ? null : TeachingTime.toView(review.getReviewedAt()),
                    latest != null && "RETURNED".equals(latest.getStatus()) && "PUBLISHED".equals(batch.getStatus()),
                    items));
        }
        return views;
    }

    private SubmissionEntity latestSubmission(Long batchId, Long studentId) {
        return submissionMapper.selectList(Wrappers.lambdaQuery(SubmissionEntity.class)
                        .eq(SubmissionEntity::getBatchId, batchId)
                        .eq(SubmissionEntity::getStudentId, studentId)
                        .orderByDesc(SubmissionEntity::getVersionNo)
                        .last("LIMIT 1"))
                .stream().findFirst().orElse(null);
    }

    private Map<Long, List<SubmissionReviewEntity>> loadReviews(Collection<Long> submissionIds) {
        if (submissionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<SubmissionReviewEntity>> grouped = new HashMap<>();
        reviewMapper.selectList(Wrappers.lambdaQuery(SubmissionReviewEntity.class)
                        .in(SubmissionReviewEntity::getSubmissionId, submissionIds)
                        .orderByAsc(SubmissionReviewEntity::getRoundNo))
                .forEach(review -> grouped.computeIfAbsent(review.getSubmissionId(), key -> new ArrayList<>())
                        .add(review));
        return grouped;
    }

    private SubmissionView.Review toReview(SubmissionReviewEntity review, Map<Long, String> reviewerNames) {
        String reviewerName = review.getReviewerId() == null ? null
                : reviewerNames.computeIfAbsent(review.getReviewerId(), academicLookup::findTeacherName);
        return new SubmissionView.Review(
                String.valueOf(review.getId()), review.getDecision(), review.getComment(), review.getRequiredFix(),
                review.getRoundNo() == null ? 1 : review.getRoundNo(),
                TeachingTime.toView(review.getReviewedAt()), String.valueOf(review.getReviewerId()), reviewerName,
                review.getSupersededById() == null ? null : String.valueOf(review.getSupersededById()),
                review.getSupersededAt() == null ? null : TeachingTime.toView(review.getSupersededAt()));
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
