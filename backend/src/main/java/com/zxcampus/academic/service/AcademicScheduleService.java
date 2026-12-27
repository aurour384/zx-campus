package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.SessionRequest;
import com.zxcampus.academic.dto.SessionRescheduleRequest;
import com.zxcampus.academic.dto.SessionView;
import com.zxcampus.academic.dto.RescheduleRecordView;
import com.zxcampus.academic.dto.TeacherAssignmentRequest;
import com.zxcampus.academic.dto.TeacherAssignmentView;
import com.zxcampus.academic.dto.TrainingPlanRequest;
import com.zxcampus.academic.dto.TrainingPlanView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.entity.SessionEntity;
import com.zxcampus.academic.entity.SessionRescheduleEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.entity.TrainingPlanEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.academic.mapper.SessionMapper;
import com.zxcampus.academic.mapper.SessionRescheduleMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.academic.mapper.TrainingPlanMapper;
import com.zxcampus.common.api.ApiException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 甲04（D2）：培养计划绑定、教师分工与排课；同日时段重叠且班级/教师/教室任一相同时拒绝，首尾相接允许。 */
@Service
public class AcademicScheduleService {

    private final TrainingPlanMapper planMapper;
    private final TeachingAssignmentMapper assignmentMapper;
    private final SessionMapper sessionMapper;
    private final SessionRescheduleMapper sessionRescheduleMapper;
    private final CourseVersionMapper versionMapper;
    private final CourseOutlineItemMapper itemMapper;
    private final ClassMapper classMapper;
    private final TeacherMapper teacherMapper;

    public AcademicScheduleService(
            TrainingPlanMapper planMapper,
            TeachingAssignmentMapper assignmentMapper,
            SessionMapper sessionMapper,
            SessionRescheduleMapper sessionRescheduleMapper,
            CourseVersionMapper versionMapper,
            CourseOutlineItemMapper itemMapper,
            ClassMapper classMapper,
            TeacherMapper teacherMapper) {
        this.planMapper = planMapper;
        this.assignmentMapper = assignmentMapper;
        this.sessionMapper = sessionMapper;
        this.sessionRescheduleMapper = sessionRescheduleMapper;
        this.versionMapper = versionMapper;
        this.itemMapper = itemMapper;
        this.classMapper = classMapper;
        this.teacherMapper = teacherMapper;
    }

    @Transactional
    public TrainingPlanView createTrainingPlan(TrainingPlanRequest request) {
        Long classId = parseId(request.classId(), "classId");
        Long versionId = parseId(request.courseVersionId(), "courseVersionId");
        if (classId == null || versionId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "classId 与 courseVersionId 不能为空");
        }
        requireClass(classId);
        CourseVersionEntity version = requireVersion(versionId);
        if (!"PUBLISHED".equals(version.getStatus())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "课程版本尚未整稿发布，不能绑定培养计划");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        TrainingPlanEntity active = planMapper.selectOne(Wrappers.lambdaQuery(TrainingPlanEntity.class)
                .eq(TrainingPlanEntity::getClassId, classId)
                .eq(TrainingPlanEntity::getStatus, "ACTIVE"));
        if (active != null && versionId.equals(active.getCourseVersionId())) {
            throw conflict("DUPLICATE_TRAINING_PLAN", "该班级已绑定此课程版本");
        }
        TrainingPlanEntity archivedSameVersion = planMapper.selectOne(Wrappers.lambdaQuery(TrainingPlanEntity.class)
                .eq(TrainingPlanEntity::getClassId, classId)
                .eq(TrainingPlanEntity::getCourseVersionId, versionId)
                .eq(TrainingPlanEntity::getStatus, "ARCHIVED"));
        // 换版只归档旧计划，不改写旧场次与旧授课记录；回退旧版时恢复原计划行（保留原 ID 与历史引用）
        if (active != null) {
            active.setStatus("ARCHIVED");
            active.setUpdatedAt(now);
            planMapper.updateById(active);
        }
        if (archivedSameVersion != null) {
            archivedSameVersion.setName(request.name().trim());
            archivedSameVersion.setStatus("ACTIVE");
            archivedSameVersion.setUpdatedAt(now);
            planMapper.updateById(archivedSameVersion);
            return toPlanView(archivedSameVersion);
        }
        TrainingPlanEntity entity = new TrainingPlanEntity();
        entity.setClassId(classId);
        entity.setCourseVersionId(versionId);
        entity.setName(request.name().trim());
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            planMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            if (isForeignKeyError(ex)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "培养计划引用的班级或课程版本不存在");
            }
            throw conflict("DUPLICATE_TRAINING_PLAN", "该班级已绑定此课程版本");
        }
        return toPlanView(entity);
    }

    public List<TrainingPlanView> listTrainingPlans(String classId) {
        Long classFilter = parseId(classId, "classId");
        return planMapper.selectList(Wrappers.lambdaQuery(TrainingPlanEntity.class)
                        .eq(classFilter != null, TrainingPlanEntity::getClassId, classFilter)
                        .orderByDesc(TrainingPlanEntity::getId))
                .stream()
                .map(AcademicScheduleService::toPlanView)
                .toList();
    }

    @Transactional
    public TeacherAssignmentView assignTeacher(TeacherAssignmentRequest request) {
        TrainingPlanEntity plan = requirePlan(parseId(request.trainingPlanId(), "trainingPlanId"));
        if (!"ACTIVE".equals(plan.getStatus())) {
            throw conflict("TRAINING_PLAN_ARCHIVED", "已归档的培养计划不能再分配教师");
        }
        CourseOutlineItemEntity item = requireItem(parseId(request.outlineItemId(), "outlineItemId"));
        if (!plan.getCourseVersionId().equals(item.getCourseVersionId())
                || !"LESSON".equals(item.getLevel()) || !AcademicCourseService.isEligible(item)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "只能在该计划版本内分工到已发布的有效课题（停用及未核对 AI 课题不可分工）");
        }
        TeacherEntity teacher = requireTeacher(parseId(request.teacherId(), "teacherId"));
        if (!"ACTIVE".equals(teacher.getStatus())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "只能为在职教师分工");
        }
        if (assignmentMapper.selectCount(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                .eq(TeachingAssignmentEntity::getTrainingPlanId, plan.getId())
                .eq(TeachingAssignmentEntity::getOutlineItemId, item.getId())
                .eq(TeachingAssignmentEntity::getTeacherId, teacher.getId())) > 0) {
            throw conflict("DUPLICATE_ASSIGNMENT", "该课题已分配到此教师");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        TeachingAssignmentEntity entity = new TeachingAssignmentEntity();
        entity.setTrainingPlanId(plan.getId());
        entity.setCourseVersionId(plan.getCourseVersionId());
        entity.setOutlineItemId(item.getId());
        entity.setTeacherId(teacher.getId());
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            assignmentMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            if (isForeignKeyError(ex)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "教师分工引用的计划、课题或教师不存在");
            }
            throw conflict("DUPLICATE_ASSIGNMENT", "该课题已分配到此教师");
        }
        return toAssignmentView(entity);
    }

    public List<TeacherAssignmentView> listAssignments(String trainingPlanId) {
        Long planId = parseId(trainingPlanId, "trainingPlanId");
        if (planId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "trainingPlanId 不能为空");
        }
        requirePlan(planId);
        return assignmentMapper.selectList(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                        .eq(TeachingAssignmentEntity::getTrainingPlanId, planId)
                        .orderByAsc(TeachingAssignmentEntity::getId))
                .stream()
                .map(AcademicScheduleService::toAssignmentView)
                .toList();
    }

    @Transactional
    public SessionView createSession(SessionRequest request) {
        validateTimeRange(request.startTime(), request.endTime());
        lockScheduleWrite();
        TrainingPlanEntity plan = requirePlan(parseId(request.trainingPlanId(), "trainingPlanId"));
        if (!"ACTIVE".equals(plan.getStatus())) {
            throw conflict("TRAINING_PLAN_ARCHIVED", "已归档的培养计划不能排课");
        }
        CourseOutlineItemEntity item = requireItem(parseId(request.outlineItemId(), "outlineItemId"));
        if (!plan.getCourseVersionId().equals(item.getCourseVersionId())
                || !"LESSON".equals(item.getLevel()) || !AcademicCourseService.isEligible(item)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "只能为计划版本内已发布的有效课题排课（停用及未核对 AI 课题不可排课）");
        }
        Long teacherId = parseId(request.teacherId(), "teacherId");
        if (teacherId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "teacherId 不能为空");
        }
        if (assignmentMapper.selectCount(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                .eq(TeachingAssignmentEntity::getTrainingPlanId, plan.getId())
                .eq(TeachingAssignmentEntity::getOutlineItemId, item.getId())
                .eq(TeachingAssignmentEntity::getTeacherId, teacherId)
                .eq(TeachingAssignmentEntity::getStatus, "ACTIVE")) == 0) {
            throw ApiException.badRequest("VALIDATION_ERROR", "教师未分工到该课题，不能排课");
        }
        String classroom = request.classroom().trim();
        ensureNoConflict(plan.getClassId(), teacherId, classroom, request.sessionDate(),
                request.startTime(), request.endTime(), null);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SessionEntity entity = new SessionEntity();
        entity.setTrainingPlanId(plan.getId());
        entity.setClassId(plan.getClassId());
        entity.setTeacherId(teacherId);
        entity.setOutlineItemId(item.getId());
        entity.setClassroom(classroom);
        entity.setSessionDate(request.sessionDate());
        entity.setStartTime(request.startTime());
        entity.setEndTime(request.endTime());
        entity.setStatus("SCHEDULED");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            sessionMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            if (isForeignKeyError(ex)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "排课引用的计划、课题、教师或班级不存在");
            }
            throw conflict("SESSION_CONFLICT", "排课冲突：同日时段重叠且班级、教师或教室相同");
        }
        return toSessionView(entity);
    }

    public List<SessionView> listSessions(String classId) {
        Long classFilter = parseId(classId, "classId");
        return sessionMapper.selectList(Wrappers.lambdaQuery(SessionEntity.class)
                        .eq(classFilter != null, SessionEntity::getClassId, classFilter)
                        .orderByAsc(SessionEntity::getSessionDate)
                        .orderByAsc(SessionEntity::getStartTime)
                        .orderByAsc(SessionEntity::getId))
                .stream()
                .map(AcademicScheduleService::toSessionView)
                .toList();
    }

    @Transactional
    public SessionView rescheduleSession(String sessionId, SessionRescheduleRequest request, String operator) {
        validateTimeRange(request.startTime(), request.endTime());
        lockScheduleWrite();
        SessionEntity entity = requireSession(parseId(sessionId, "sessionId"));
        if (!"SCHEDULED".equals(entity.getStatus())) {
            throw conflict("SESSION_NOT_RESCHEDULABLE", "仅待上课场次可调课，已授或已取消场次不改写");
        }
        String classroom = request.classroom().trim();
        ensureNoConflict(entity.getClassId(), entity.getTeacherId(), classroom, request.sessionDate(),
                request.startTime(), request.endTime(), entity.getId());
        // 甲04：先按原时间留痕（旧值+新值+原因+操作人），再更新当前场次；历史只增不改。
        SessionRescheduleEntity record = new SessionRescheduleEntity();
        record.setSessionId(entity.getId());
        record.setClassId(entity.getClassId());
        record.setOldSessionDate(entity.getSessionDate());
        record.setOldStartTime(entity.getStartTime());
        record.setOldEndTime(entity.getEndTime());
        record.setOldClassroom(entity.getClassroom() == null ? "" : entity.getClassroom());
        record.setNewSessionDate(request.sessionDate());
        record.setNewStartTime(request.startTime());
        record.setNewEndTime(request.endTime());
        record.setNewClassroom(classroom);
        record.setReason(request.reason().trim());
        record.setOperator(operator == null ? "" : operator);
        record.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        sessionRescheduleMapper.insert(record);
        entity.setClassroom(classroom);
        entity.setSessionDate(request.sessionDate());
        entity.setStartTime(request.startTime());
        entity.setEndTime(request.endTime());
        entity.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        sessionMapper.updateById(entity);
        return toSessionView(entity);
    }

    /** 甲04：按场次倒序返回改期留痕（旧时间、原因、操作人），供「调课记录」与审计追溯。 */
    public List<RescheduleRecordView> listSessionReschedules(String sessionId) {
        Long sessionPk = parseId(sessionId, "sessionId");
        requireSession(sessionPk);
        return sessionRescheduleMapper.selectList(Wrappers.lambdaQuery(SessionRescheduleEntity.class)
                        .eq(SessionRescheduleEntity::getSessionId, sessionPk)
                        .orderByDesc(SessionRescheduleEntity::getId))
                .stream()
                .map(AcademicScheduleService::toRescheduleView)
                .toList();
    }

    @Transactional
    public SessionView cancelSession(String sessionId) {
        SessionEntity entity = requireSession(parseId(sessionId, "sessionId"));
        if (!"SCHEDULED".equals(entity.getStatus())) {
            throw conflict("SESSION_NOT_CANCELLABLE", "仅待上课场次可取消");
        }
        entity.setStatus("CANCELLED");
        entity.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        sessionMapper.updateById(entity);
        return toSessionView(entity);
    }

    /**
     * 排课/调课在同一事务内先按班级主键升序加行级悲观锁，串行化所有排课写操作。
     * 冲突判定同时涉及班级、教师、教室三个维度，且教室不是独立实体行，因此以全部班级行作为排课写锁；
     * 排课属低频管理操作，按主键升序固定加锁顺序避免死锁。MySQL 8.0/8.4 无 exclusion constraint
     * 可直接约束时间区间重叠，故需要该锁消除「先查后插/改」的并发竞态窗口。
     */
    private void lockScheduleWrite() {
        classMapper.selectList(Wrappers.lambdaQuery(ClassEntity.class)
                .orderByAsc(ClassEntity::getId)
                .last("FOR UPDATE"));
    }

    private void ensureNoConflict(Long classId, Long teacherId, String classroom, LocalDate date,
            LocalTime startTime, LocalTime endTime, Long excludeSessionId) {
        List<SessionEntity> candidates = sessionMapper.selectList(Wrappers.lambdaQuery(SessionEntity.class)
                .eq(SessionEntity::getSessionDate, date)
                .ne(SessionEntity::getStatus, "CANCELLED")
                .and(q -> q.eq(SessionEntity::getClassId, classId)
                        .or().eq(SessionEntity::getTeacherId, teacherId)
                        .or().eq(SessionEntity::getClassroom, classroom)));
        for (SessionEntity existing : candidates) {
            if (excludeSessionId != null && excludeSessionId.equals(existing.getId())) {
                continue;
            }
            // 半开区间 [start, end)：前一节结束与后一节开始同一时刻时允许
            if (startTime.isBefore(existing.getEndTime()) && existing.getStartTime().isBefore(endTime)) {
                String dimension = existing.getClassId().equals(classId) ? "班级"
                        : existing.getTeacherId().equals(teacherId) ? "教师" : "教室";
                throw conflict("SESSION_CONFLICT", "排课冲突：" + dimension + "在同时段已有场次");
            }
        }
    }

    private static void validateTimeRange(LocalTime startTime, LocalTime endTime) {
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "结束时间必须晚于开始时间");
        }
    }

    private TrainingPlanEntity requirePlan(Long planId) {
        if (planId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "trainingPlanId 不能为空");
        }
        TrainingPlanEntity entity = planMapper.selectById(planId);
        if (entity == null) {
            throw ApiException.notFound("TRAINING_PLAN_NOT_FOUND", "未找到该培养计划");
        }
        return entity;
    }

    private CourseVersionEntity requireVersion(Long versionId) {
        CourseVersionEntity entity = versionMapper.selectById(versionId);
        if (entity == null) {
            throw ApiException.notFound("COURSE_VERSION_NOT_FOUND", "未找到该课程版本");
        }
        return entity;
    }

    private CourseOutlineItemEntity requireItem(Long itemId) {
        if (itemId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "outlineItemId 不能为空");
        }
        CourseOutlineItemEntity entity = itemMapper.selectById(itemId);
        if (entity == null) {
            throw ApiException.notFound("OUTLINE_ITEM_NOT_FOUND", "未找到该目录项");
        }
        return entity;
    }

    private TeacherEntity requireTeacher(Long teacherId) {
        if (teacherId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "teacherId 不能为空");
        }
        TeacherEntity entity = teacherMapper.selectById(teacherId);
        if (entity == null) {
            throw ApiException.notFound("TEACHER_NOT_FOUND", "未找到该教师");
        }
        return entity;
    }

    private void requireClass(Long classId) {
        if (classMapper.selectById(classId) == null) {
            throw ApiException.notFound("CLASS_NOT_FOUND", "未找到该班级");
        }
    }

    private SessionEntity requireSession(Long sessionId) {
        if (sessionId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "sessionId 不能为空");
        }
        SessionEntity entity = sessionMapper.selectById(sessionId);
        if (entity == null) {
            throw ApiException.notFound("SESSION_NOT_FOUND", "未找到该排课场次");
        }
        return entity;
    }

    private static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字");
        }
    }

    private static boolean isForeignKeyError(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.sql.SQLException sqlEx && sqlEx.getErrorCode() == 1452) {
                return true;
            }
        }
        return false;
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private static TrainingPlanView toPlanView(TrainingPlanEntity entity) {
        return new TrainingPlanView(
                String.valueOf(entity.getId()), String.valueOf(entity.getClassId()),
                String.valueOf(entity.getCourseVersionId()), entity.getName(), entity.getStatus());
    }

    private static TeacherAssignmentView toAssignmentView(TeachingAssignmentEntity entity) {
        return new TeacherAssignmentView(
                String.valueOf(entity.getId()), String.valueOf(entity.getTrainingPlanId()),
                String.valueOf(entity.getOutlineItemId()), String.valueOf(entity.getTeacherId()),
                entity.getStatus());
    }

    private static SessionView toSessionView(SessionEntity entity) {
        return new SessionView(
                String.valueOf(entity.getId()), String.valueOf(entity.getTrainingPlanId()),
                String.valueOf(entity.getClassId()), String.valueOf(entity.getTeacherId()),
                String.valueOf(entity.getOutlineItemId()), entity.getClassroom(),
                entity.getSessionDate(), entity.getStartTime(), entity.getEndTime(), entity.getStatus());
    }

    private static RescheduleRecordView toRescheduleView(SessionRescheduleEntity entity) {
        return new RescheduleRecordView(
                String.valueOf(entity.getId()),
                String.valueOf(entity.getSessionId()),
                entity.getOldSessionDate(),
                entity.getOldStartTime(),
                entity.getOldEndTime(),
                entity.getOldClassroom(),
                entity.getNewSessionDate(),
                entity.getNewStartTime(),
                entity.getNewEndTime(),
                entity.getNewClassroom(),
                entity.getReason(),
                entity.getOperator(),
                entity.getCreatedAt());
    }
}
