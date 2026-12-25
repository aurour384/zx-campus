package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.BatchCreateRequest;
import com.zxcampus.teaching.dto.BatchPatchRequest;
import com.zxcampus.teaching.dto.BatchSummaryView;
import com.zxcampus.teaching.dto.BatchView;
import com.zxcampus.teaching.dto.PublishView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.BatchReceiverEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.BatchReceiverMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.support.ChangeLogWriter;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙02：发布批次、接收名单、期限与交付清单。
 * 全班与单人任务分别成行，改期只写本批；空名单拒绝发布，越班接收人返回 403。
 */
@Service
public class AssignmentBatchService {

    private static final Set<String> SCOPE_TYPES = Set.of("WHOLE_CLASS", "PART_SELECTION", "SINGLE_STUDENT");
    private static final Set<String> ITEM_TYPES = Set.of("FILE", "TEXT", "REPO_URL", "BRANCH_URL", "LINK");
    private static final Set<String> BATCH_STATUSES = Set.of("DRAFT", "PUBLISHED", "CLOSED", "CANCELLED");

    private final AssignmentBatchMapper batchMapper;
    private final BatchReceiverMapper receiverMapper;
    private final BatchItemMapper itemMapper;
    private final SubmissionMapper submissionMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;
    private final ChangeLogWriter changeLogWriter;

    public AssignmentBatchService(
            AssignmentBatchMapper batchMapper,
            BatchReceiverMapper receiverMapper,
            BatchItemMapper itemMapper,
            SubmissionMapper submissionMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access,
            ChangeLogWriter changeLogWriter) {
        this.batchMapper = batchMapper;
        this.receiverMapper = receiverMapper;
        this.itemMapper = itemMapper;
        this.submissionMapper = submissionMapper;
        this.academicLookup = academicLookup;
        this.access = access;
        this.changeLogWriter = changeLogWriter;
    }

    @Transactional
    public BatchView create(PlatformUserPrincipal principal, BatchCreateRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long classId = TeachingIds.parse(request.classId(), "classId");
        if (!classExists(classId)) {
            throw ApiException.notFound("CLASS_NOT_FOUND", "未找到该班级");
        }
        access.requireClassTeacher(principal, classId);

        String scopeType = request.scopeType().trim().toUpperCase();
        if (!SCOPE_TYPES.contains(scopeType)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "scopeType 必须为 WHOLE_CLASS / PART_SELECTION / SINGLE_STUDENT");
        }
        LocalDateTime dueAt = TeachingTime.parseToUtc(request.dueAt(), "dueAt");
        if (dueAt == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "dueAt 不能为空");
        }
        Long courseVersionId = TeachingIds.parseOptional(request.courseVersionId(), "courseVersionId");
        if (courseVersionId == null) {
            courseVersionId = academicLookup.findClassCourseVersionId(classId);
        }
        if (courseVersionId == null) {
            throw ApiException.badRequest("COURSE_VERSION_REQUIRED", "请指定课程版本，班级尚未绑定课程");
        }
        Long sessionId = TeachingIds.parseOptional(request.sessionId(), "sessionId");

        List<BatchCreateRequest.Item> items = validateItems(request.items());
        List<Long> receiverIds = distinctReceiverIds(request.receiverStudentIds());
        for (Long studentId : receiverIds) {
            requireSameClassStudent(classId, studentId);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        AssignmentBatchEntity batch = new AssignmentBatchEntity();
        batch.setBatchNo(nextBatchNo());
        batch.setClassId(classId);
        batch.setCourseVersionId(courseVersionId);
        batch.setSessionId(sessionId);
        batch.setTeacherId(teacherId);
        batch.setTitle(request.title().trim());
        batch.setTaskDescription(request.taskDescription().trim());
        batch.setEvaluationCriteria(TeachingIds.blankToNull(request.evaluationCriteria()));
        batch.setReferenceRepoUrl(TeachingIds.blankToNull(request.referenceRepoUrl()));
        batch.setReferenceMaterial(TeachingIds.blankToNull(request.referenceMaterial()));
        batch.setIndependentNote(TeachingIds.blankToNull(request.independentNote()));
        batch.setScopeType(scopeType);
        batch.setReceiverCount(0);
        batch.setStatus("DRAFT");
        batch.setDueAt(dueAt);
        batch.setVersion(0);
        batch.setCreatedBy(teacherId);
        batch.setCreatedAt(now);
        batch.setUpdatedAt(now);
        try {
            batchMapper.insert(batch);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_BATCH_NO", "批次业务号已存在，请重试");
        }

        for (Long studentId : receiverIds) {
            BatchReceiverEntity receiver = new BatchReceiverEntity();
            receiver.setBatchId(batch.getId());
            receiver.setStudentId(studentId);
            receiver.setClassId(classId);
            receiver.setReceivedAt(now);
            try {
                receiverMapper.insert(receiver);
            } catch (DataIntegrityViolationException ex) {
                throw conflict("DUPLICATE_RECEIVER", "接收名单中存在重复学生");
            }
        }

        int sortNo = 0;
        for (BatchCreateRequest.Item item : items) {
            BatchItemEntity entity = new BatchItemEntity();
            entity.setBatchId(batch.getId());
            entity.setItemCode(item.itemCode().trim().toUpperCase());
            entity.setItemName(item.itemName().trim());
            entity.setItemType(item.itemType().trim().toUpperCase());
            entity.setRequiredFlag(item.required() == null || item.required());
            entity.setSortNo(item.sortNo() == null ? sortNo : item.sortNo());
            entity.setRemark(TeachingIds.blankToNull(item.remark()));
            itemMapper.insert(entity);
            sortNo++;
        }
        return toView(batch);
    }

    @Transactional
    public PublishView publish(PlatformUserPrincipal principal, String batchIdText) {
        Long teacherId = access.requireTeacher(principal);
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        AssignmentBatchEntity batch = requireBatch(batchId);
        access.requireClassTeacher(principal, batch.getClassId());
        if (!"DRAFT".equals(batch.getStatus())) {
            throw conflict("BATCH_STATUS_CONFLICT", "只有草稿批次可以发布");
        }

        List<BatchReceiverEntity> receivers = receiverMapper.selectList(Wrappers.lambdaQuery(BatchReceiverEntity.class)
                .eq(BatchReceiverEntity::getBatchId, batchId));
        if (receivers.isEmpty()) {
            throw ApiException.badRequest("EMPTY_RECEIVER_LIST", "接收名单为空，不能发布");
        }
        for (BatchReceiverEntity receiver : receivers) {
            Long currentClass = academicLookup.findStudentClassId(receiver.getStudentId());
            if (currentClass == null || !currentClass.equals(batch.getClassId())) {
                throw TeachingAccess.forbidden("CROSS_CLASS_RECEIVER", "接收学生已不在本班，不能发布越班批次");
            }
        }
        validateScopeAgainstRoster(batch, receivers);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int rows = batchMapper.update(null, Wrappers.lambdaUpdate(AssignmentBatchEntity.class)
                .eq(AssignmentBatchEntity::getId, batchId)
                .eq(AssignmentBatchEntity::getVersion, batch.getVersion())
                .eq(AssignmentBatchEntity::getStatus, "DRAFT")
                .set(AssignmentBatchEntity::getStatus, "PUBLISHED")
                .set(AssignmentBatchEntity::getPublishedAt, now)
                .set(AssignmentBatchEntity::getReceiverCount, receivers.size())
                .set(AssignmentBatchEntity::getVersion, batch.getVersion() + 1)
                .set(AssignmentBatchEntity::getUpdatedBy, teacherId)
                .set(AssignmentBatchEntity::getUpdatedAt, now));
        if (rows == 0) {
            throw conflict("BATCH_VERSION_CONFLICT", "批次已被修改，请刷新后重试");
        }
        return new PublishView(String.valueOf(batchId), batch.getBatchNo(), "PUBLISHED",
                receivers.size(), TeachingTime.toView(now));
    }

    @Transactional
    public BatchView patch(PlatformUserPrincipal principal, String batchIdText, BatchPatchRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long batchId = TeachingIds.parse(batchIdText, "batchId");
        AssignmentBatchEntity batch = requireBatch(batchId);
        access.requireClassTeacher(principal, batch.getClassId());
        if ("CLOSED".equals(batch.getStatus()) || "CANCELLED".equals(batch.getStatus())) {
            throw conflict("BATCH_STATUS_CONFLICT", "已结课或已取消的批次不能再修改");
        }
        if (request.version() != null && !request.version().equals(batch.getVersion())) {
            throw conflict("BATCH_VERSION_CONFLICT", "批次已被修改，请刷新后重试");
        }

        boolean published = "PUBLISHED".equals(batch.getStatus());
        if (published && (request.title() != null || request.taskDescription() != null
                || request.evaluationCriteria() != null || request.referenceRepoUrl() != null
                || request.independentNote() != null)) {
            throw ApiException.badRequest("PUBLISHED_FIELD_NOT_EDITABLE", "已发布批次只允许修改截止时间");
        }
        LocalDateTime newDueAt = request.dueAt() == null ? null : TeachingTime.parseToUtc(request.dueAt(), "dueAt");
        String reason = TeachingIds.blankToNull(request.reason());
        if (published && newDueAt != null && !newDueAt.equals(batch.getDueAt()) && reason == null) {
            throw ApiException.badRequest("REASON_REQUIRED", "修改已发布批次的截止时间必须填写原因");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        var update = Wrappers.lambdaUpdate(AssignmentBatchEntity.class)
                .eq(AssignmentBatchEntity::getId, batchId)
                .eq(AssignmentBatchEntity::getVersion, batch.getVersion())
                .set(AssignmentBatchEntity::getVersion, batch.getVersion() + 1)
                .set(AssignmentBatchEntity::getUpdatedBy, teacherId)
                .set(AssignmentBatchEntity::getUpdatedAt, now);
        if (request.title() != null) {
            update.set(AssignmentBatchEntity::getTitle, request.title().trim());
        }
        if (request.taskDescription() != null) {
            update.set(AssignmentBatchEntity::getTaskDescription, request.taskDescription().trim());
        }
        if (request.evaluationCriteria() != null) {
            update.set(AssignmentBatchEntity::getEvaluationCriteria, TeachingIds.blankToNull(request.evaluationCriteria()));
        }
        if (request.referenceRepoUrl() != null) {
            update.set(AssignmentBatchEntity::getReferenceRepoUrl, TeachingIds.blankToNull(request.referenceRepoUrl()));
        }
        if (request.independentNote() != null) {
            update.set(AssignmentBatchEntity::getIndependentNote, TeachingIds.blankToNull(request.independentNote()));
        }
        if (newDueAt != null) {
            update.set(AssignmentBatchEntity::getDueAt, newDueAt);
        }
        if (batchMapper.update(null, update) == 0) {
            throw conflict("BATCH_VERSION_CONFLICT", "批次已被修改，请刷新后重试");
        }
        if (newDueAt != null && !newDueAt.equals(batch.getDueAt())) {
            changeLogWriter.write("ASSIGNMENT_BATCH", batchId, "due_at",
                    TeachingTime.format(batch.getDueAt()), TeachingTime.format(newDueAt),
                    reason == null ? "草稿修改截止时间" : reason, teacherId);
        }
        return toView(requireBatch(batchId));
    }

    public List<BatchSummaryView> list(PlatformUserPrincipal principal, String classIdText, String statusText) {
        access.requireTeacher(principal);
        List<Long> classIds = access.accessibleClassIds(principal);
        if (classIds.isEmpty()) {
            return List.of();
        }
        if (classIdText != null && !classIdText.isBlank()) {
            Long classId = TeachingIds.parse(classIdText, "classId");
            if (!classIds.contains(classId)) {
                throw TeachingAccess.forbidden("NOT_CLASS_TEACHER", "无权查看其他班级的作业批次");
            }
            classIds = List.of(classId);
        }
        String status = TeachingIds.blankToNull(statusText);
        if (status != null && !BATCH_STATUSES.contains(status.toUpperCase())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "status 必须为 DRAFT / PUBLISHED / CLOSED / CANCELLED");
        }
        var query = Wrappers.lambdaQuery(AssignmentBatchEntity.class)
                .in(AssignmentBatchEntity::getClassId, classIds)
                .orderByDesc(AssignmentBatchEntity::getCreatedAt);
        if (status != null) {
            query.eq(AssignmentBatchEntity::getStatus, status.toUpperCase());
        }
        return batchMapper.selectList(query).stream()
                .map(batch -> new BatchSummaryView(
                        String.valueOf(batch.getId()), batch.getBatchNo(), String.valueOf(batch.getClassId()),
                        batch.getTitle(), batch.getScopeType(), batch.getStatus(),
                        TeachingTime.toView(batch.getDueAt()), TeachingTime.toView(batch.getPublishedAt()),
                        batch.getReceiverCount(), pendingCount(batch.getId())))
                .toList();
    }

    public BatchView detail(PlatformUserPrincipal principal, String batchIdText) {
        Long teacherId = access.requireTeacher(principal);
        AssignmentBatchEntity batch = requireBatch(TeachingIds.parse(batchIdText, "batchId"));
        access.requireClassTeacher(principal, batch.getClassId());
        return toView(batch);
    }

    public AssignmentBatchEntity requireBatch(Long batchId) {
        AssignmentBatchEntity batch = batchMapper.selectById(batchId);
        if (batch == null) {
            throw ApiException.notFound("BATCH_NOT_FOUND", "未找到该作业批次");
        }
        return batch;
    }

    private void validateScopeAgainstRoster(AssignmentBatchEntity batch, List<BatchReceiverEntity> receivers) {
        Set<Long> receiverIds = new HashSet<>();
        receivers.forEach(receiver -> receiverIds.add(receiver.getStudentId()));
        if ("SINGLE_STUDENT".equals(batch.getScopeType()) && receiverIds.size() != 1) {
            throw ApiException.badRequest("RECEIVER_LIST_MISMATCH", "单人任务只能指定一名接收学生");
        }
        if ("WHOLE_CLASS".equals(batch.getScopeType())) {
            Set<Long> roster = new LinkedHashSet<>(academicLookup.findStudentIdsByClass(batch.getClassId()));
            if (!roster.equals(receiverIds)) {
                throw ApiException.badRequest("RECEIVER_LIST_MISMATCH", "全班发布须包含当前班级全部在册学生");
            }
        }
    }

    private BatchView toView(AssignmentBatchEntity batch) {
        List<BatchView.Item> items = itemMapper.selectList(Wrappers.lambdaQuery(BatchItemEntity.class)
                        .eq(BatchItemEntity::getBatchId, batch.getId())
                        .orderByAsc(BatchItemEntity::getSortNo))
                .stream()
                .map(item -> new BatchView.Item(
                        String.valueOf(item.getId()), item.getItemCode(), item.getItemName(), item.getItemType(),
                        Boolean.TRUE.equals(item.getRequiredFlag()), item.getSortNo(), item.getRemark()))
                .toList();
        List<BatchView.Receiver> receivers = receiverMapper.selectList(Wrappers.lambdaQuery(BatchReceiverEntity.class)
                        .eq(BatchReceiverEntity::getBatchId, batch.getId())
                        .orderByAsc(BatchReceiverEntity::getId))
                .stream()
                .map(receiver -> new BatchView.Receiver(
                        String.valueOf(receiver.getStudentId()),
                        academicLookup.findStudentName(receiver.getStudentId()),
                        String.valueOf(receiver.getClassId()),
                        TeachingTime.toView(receiver.getReceivedAt()),
                        TeachingTime.toView(receiver.getRevokedAt())))
                .toList();
        return new BatchView(
                String.valueOf(batch.getId()), batch.getBatchNo(), String.valueOf(batch.getClassId()),
                TeachingIds.str(batch.getCourseVersionId()), TeachingIds.str(batch.getSessionId()),
                TeachingIds.str(batch.getTeacherId()), batch.getTitle(), batch.getTaskDescription(),
                batch.getEvaluationCriteria(), batch.getReferenceRepoUrl(), batch.getReferenceMaterial(),
                batch.getIndependentNote(), batch.getScopeType(), batch.getReceiverCount(), batch.getStatus(),
                TeachingTime.toView(batch.getPublishedAt()), TeachingTime.toView(batch.getDueAt()),
                batch.getVersion(), items, receivers);
    }

    private int pendingCount(Long batchId) {
        return submissionMapper.selectCount(Wrappers.lambdaQuery(SubmissionEntity.class)
                .eq(SubmissionEntity::getBatchId, batchId)
                .eq(SubmissionEntity::getStatus, "SUBMITTED")).intValue();
    }

    private List<BatchCreateRequest.Item> validateItems(List<BatchCreateRequest.Item> items) {
        Set<String> codes = new HashSet<>();
        for (BatchCreateRequest.Item item : items) {
            String code = item.itemCode().trim().toUpperCase();
            if (!codes.add(code)) {
                throw ApiException.badRequest("DUPLICATE_ITEM_CODE", "交付项编码重复：" + code);
            }
            String type = item.itemType().trim().toUpperCase();
            if (!ITEM_TYPES.contains(type)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "交付项类型必须为 FILE / TEXT / REPO_URL / BRANCH_URL / LINK");
            }
        }
        return items;
    }

    private List<Long> distinctReceiverIds(List<String> receiverStudentIds) {
        if (receiverStudentIds == null || receiverStudentIds.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (String text : receiverStudentIds) {
            Long id = TeachingIds.parse(text, "receiverStudentIds");
            if (!ids.add(id)) {
                throw ApiException.badRequest("DUPLICATE_RECEIVER", "接收名单中存在重复学生");
            }
        }
        return new ArrayList<>(ids);
    }

    private void requireSameClassStudent(Long classId, Long studentId) {
        if (academicLookup.findStudentName(studentId) == null) {
            throw ApiException.notFound("STUDENT_NOT_FOUND", "未找到接收学生：" + studentId);
        }
        Long studentClassId = academicLookup.findStudentClassId(studentId);
        if (studentClassId == null || !studentClassId.equals(classId)) {
            throw TeachingAccess.forbidden("CROSS_CLASS_RECEIVER", "接收学生不属于该班级，不能发布");
        }
    }

    private boolean classExists(Long classId) {
        Long count = academicLookup.countClass(classId);
        return count != null && count > 0;
    }

    private String nextBatchNo() {
        String prefix = "AB-" + LocalDate.now(TeachingTime.DISPLAY_ZONE).format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        String max = batchMapper.findMaxBatchNo(prefix);
        int sequence = 1;
        if (max != null && max.length() > prefix.length()) {
            try {
                sequence = Integer.parseInt(max.substring(prefix.length())) + 1;
            } catch (NumberFormatException ignored) {
                sequence = 1;
            }
        }
        return prefix + String.format("%03d", sequence);
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
