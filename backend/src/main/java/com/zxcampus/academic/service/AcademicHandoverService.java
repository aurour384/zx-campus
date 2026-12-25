package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.TeacherHandoverRequest;
import com.zxcampus.academic.dto.TeacherHandoverView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.SessionEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.SessionMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.LessonPrepEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.LessonPrepMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 甲01 / 甲02：教师交接与转班的职责移交。
 *
 * <p>只转移「当前职责」：班主任班级、生效教学分工、待批作业批次与待确认备课包；
 * 旧排课授课人、旧审核记录、已确认备课包与提交班级快照全部保留原值，不改写历史证据。
 * 学生转班沿用 {@link AcademicDirectoryService#assignStudentClass}，只更新当前 class_id。
 */
@Service
public class AcademicHandoverService {

    private final TeacherMapper teacherMapper;
    private final ClassMapper classMapper;
    private final TeachingAssignmentMapper assignmentMapper;
    private final SessionMapper sessionMapper;
    private final AssignmentBatchMapper batchMapper;
    private final SubmissionMapper submissionMapper;
    private final SubmissionReviewMapper reviewMapper;
    private final LessonPrepMapper lessonPrepMapper;

    public AcademicHandoverService(TeacherMapper teacherMapper, ClassMapper classMapper,
            TeachingAssignmentMapper assignmentMapper, SessionMapper sessionMapper,
            AssignmentBatchMapper batchMapper, SubmissionMapper submissionMapper,
            SubmissionReviewMapper reviewMapper, LessonPrepMapper lessonPrepMapper) {
        this.teacherMapper = teacherMapper;
        this.classMapper = classMapper;
        this.assignmentMapper = assignmentMapper;
        this.sessionMapper = sessionMapper;
        this.batchMapper = batchMapper;
        this.submissionMapper = submissionMapper;
        this.reviewMapper = reviewMapper;
        this.lessonPrepMapper = lessonPrepMapper;
    }

    public TeacherHandoverView preview(String teacherId) {
        Long fromId = parseId(teacherId, "teacherId");
        TeacherEntity from = requireTeacher(fromId);
        return buildView(from, null, null,
                currentClasses(fromId).stream().map(e -> String.valueOf(e.getId())).toList(),
                currentAssignments(fromId).stream().map(e -> String.valueOf(e.getId())).toList(),
                List.of(),
                pendingBatches(fromId).stream().map(e -> String.valueOf(e.getId())).toList(),
                pendingPreps(fromId).stream().map(e -> String.valueOf(e.getId())).toList());
    }

    @Transactional
    public TeacherHandoverView handover(String teacherId, TeacherHandoverRequest request) {
        Long fromId = parseId(teacherId, "teacherId");
        Long successorId = parseId(request.successorTeacherId(), "successorTeacherId");
        if (successorId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "successorTeacherId 不能为空");
        }
        if (fromId.equals(successorId)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "接任教师不能与移交教师相同");
        }
        TeacherEntity from = requireTeacher(fromId);
        TeacherEntity successor = requireTeacher(successorId);
        requireActive(from, "移交教师");
        requireActive(successor, "接任教师");

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<String> transferredClassIds = new ArrayList<>();
        List<String> transferredAssignmentIds = new ArrayList<>();
        List<String> skippedAssignmentIds = new ArrayList<>();
        List<String> transferredBatchIds = new ArrayList<>();
        List<String> transferredPrepIds = new ArrayList<>();

        // 1. 班主任职责
        for (ClassEntity entity : currentClasses(fromId)) {
            entity.setHeadTeacherId(successorId);
            entity.setUpdatedAt(now);
            classMapper.updateById(entity);
            transferredClassIds.add(String.valueOf(entity.getId()));
        }

        // 2. 生效教学分工；接任教师已有相同 plan+item 分工时撤销旧行，避免撞唯一键
        for (TeachingAssignmentEntity entity : currentAssignments(fromId)) {
            Long conflict = assignmentMapper.selectCount(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                    .eq(TeachingAssignmentEntity::getTrainingPlanId, entity.getTrainingPlanId())
                    .eq(TeachingAssignmentEntity::getOutlineItemId, entity.getOutlineItemId())
                    .eq(TeachingAssignmentEntity::getTeacherId, successorId)
                    .eq(TeachingAssignmentEntity::getStatus, "ACTIVE"));
            if (conflict > 0) {
                entity.setStatus("REVOKED");
                entity.setUpdatedAt(now);
                assignmentMapper.updateById(entity);
                skippedAssignmentIds.add(String.valueOf(entity.getId()));
            } else {
                entity.setTeacherId(successorId);
                entity.setUpdatedAt(now);
                assignmentMapper.updateById(entity);
                transferredAssignmentIds.add(String.valueOf(entity.getId()));
            }
        }

        // 3. 待批事项：仍有 SUBMITTED 提交的已发布批次，审核授权依据随交接转移
        for (AssignmentBatchEntity batch : pendingBatches(fromId)) {
            batch.setTeacherId(successorId);
            batch.setUpdatedAt(now);
            batchMapper.updateById(batch);
            transferredBatchIds.add(String.valueOf(batch.getId()));
        }

        // 4. 待确认备课包：仅 SUBMITTED 状态转移；CONFIRMED 确认版与 created_by 保留原值
        for (LessonPrepEntity prep : pendingPreps(fromId)) {
            prep.setTeacherId(successorId);
            prep.setUpdatedAt(now);
            lessonPrepMapper.updateById(prep);
            transferredPrepIds.add(String.valueOf(prep.getId()));
        }

        return buildView(from, successor, trimToNull(request.reason()),
                transferredClassIds, transferredAssignmentIds, skippedAssignmentIds,
                transferredBatchIds, transferredPrepIds);
    }

    private TeacherHandoverView buildView(TeacherEntity from, TeacherEntity successor, String reason,
            List<String> transferredClassIds, List<String> transferredAssignmentIds,
            List<String> skippedAssignmentIds, List<String> transferredBatchIds, List<String> transferredPrepIds) {
        return new TeacherHandoverView(
                String.valueOf(from.getId()), from.getName(),
                successor == null ? null : String.valueOf(successor.getId()),
                successor == null ? null : successor.getName(),
                reason,
                transferredClassIds,
                transferredAssignmentIds,
                skippedAssignmentIds,
                transferredBatchIds,
                transferredPrepIds,
                sessionMapper.selectCount(Wrappers.lambdaQuery(SessionEntity.class)
                        .eq(SessionEntity::getTeacherId, from.getId())),
                reviewMapper.selectCount(Wrappers.lambdaQuery(SubmissionReviewEntity.class)
                        .eq(SubmissionReviewEntity::getReviewerId, from.getId())),
                lessonPrepMapper.selectCount(Wrappers.lambdaQuery(LessonPrepEntity.class)
                        .eq(LessonPrepEntity::getTeacherId, from.getId())
                        .eq(LessonPrepEntity::getStatus, "CONFIRMED")));
    }

    private List<ClassEntity> currentClasses(Long teacherId) {
        return classMapper.selectList(Wrappers.lambdaQuery(ClassEntity.class)
                .eq(ClassEntity::getHeadTeacherId, teacherId)
                .eq(ClassEntity::getStatus, "ACTIVE")
                .orderByAsc(ClassEntity::getClassCode));
    }

    private List<TeachingAssignmentEntity> currentAssignments(Long teacherId) {
        return assignmentMapper.selectList(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                .eq(TeachingAssignmentEntity::getTeacherId, teacherId)
                .eq(TeachingAssignmentEntity::getStatus, "ACTIVE")
                .orderByAsc(TeachingAssignmentEntity::getId));
    }

    private List<AssignmentBatchEntity> pendingBatches(Long teacherId) {
        return batchMapper.selectList(Wrappers.lambdaQuery(AssignmentBatchEntity.class)
                .eq(AssignmentBatchEntity::getTeacherId, teacherId)
                .eq(AssignmentBatchEntity::getStatus, "PUBLISHED")
                .orderByAsc(AssignmentBatchEntity::getId))
                .stream()
                .filter(batch -> submissionMapper.selectCount(Wrappers.lambdaQuery(SubmissionEntity.class)
                        .eq(SubmissionEntity::getBatchId, batch.getId())
                        .eq(SubmissionEntity::getStatus, "SUBMITTED")) > 0)
                .toList();
    }

    private List<LessonPrepEntity> pendingPreps(Long teacherId) {
        return lessonPrepMapper.selectList(Wrappers.lambdaQuery(LessonPrepEntity.class)
                .eq(LessonPrepEntity::getTeacherId, teacherId)
                .eq(LessonPrepEntity::getStatus, "SUBMITTED")
                .orderByAsc(LessonPrepEntity::getId));
    }

    private TeacherEntity requireTeacher(Long teacherId) {
        TeacherEntity entity = teacherMapper.selectById(teacherId);
        if (entity == null) {
            throw ApiException.notFound("TEACHER_NOT_FOUND", "未找到该教师");
        }
        return entity;
    }

    private static void requireActive(TeacherEntity teacher, String label) {
        if (!"ACTIVE".equals(teacher.getStatus())) {
            throw ApiException.badRequest("VALIDATION_ERROR", label + "非在职状态，不能参与交接");
        }
    }

    private static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 不能为空");
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字");
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
