package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.ProgressConfirmRequest;
import com.zxcampus.teaching.dto.SessionRecordCorrectionRequest;
import com.zxcampus.teaching.dto.SessionRecordRequest;
import com.zxcampus.teaching.dto.SessionRecordView;
import com.zxcampus.teaching.dto.SessionStudentView;
import com.zxcampus.teaching.dto.StudentProgressView;
import com.zxcampus.teaching.entity.CourseStudentProgressEntity;
import com.zxcampus.teaching.entity.SessionRecordEntity;
import com.zxcampus.teaching.entity.SessionStudentStatusEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.CourseStudentProgressMapper;
import com.zxcampus.teaching.mapper.SessionRecordMapper;
import com.zxcampus.teaching.mapper.SessionStudentStatusMapper;
import com.zxcampus.teaching.support.ChangeLogWriter;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙01：保存计划与实际授课、逐人确认本节完成与课程已学。
 * 课程已学只由负责老师明确确认；本节完成、作业通过都不会自动改动课程进度。
 */
@Service
public class TeachingSessionService {

    private final SessionRecordMapper sessionRecordMapper;
    private final SessionStudentStatusMapper studentStatusMapper;
    private final CourseStudentProgressMapper progressMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;
    private final ChangeLogWriter changeLogWriter;

    public TeachingSessionService(
            SessionRecordMapper sessionRecordMapper,
            SessionStudentStatusMapper studentStatusMapper,
            CourseStudentProgressMapper progressMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access,
            ChangeLogWriter changeLogWriter) {
        this.sessionRecordMapper = sessionRecordMapper;
        this.studentStatusMapper = studentStatusMapper;
        this.progressMapper = progressMapper;
        this.academicLookup = academicLookup;
        this.access = access;
        this.changeLogWriter = changeLogWriter;
    }

    @Transactional
    public SessionRecordView record(PlatformUserPrincipal principal, String sessionIdText, SessionRecordRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long sessionId = TeachingIds.parse(sessionIdText, "sessionId");
        Long classId = TeachingIds.parse(request.classId(), "classId");
        Long classCount = academicLookup.countClass(classId);
        if (classCount == null || classCount == 0) {
            throw ApiException.notFound("CLASS_NOT_FOUND", "未找到该班级");
        }
        access.requireClassTeacher(principal, classId);
        long existing = sessionRecordMapper.selectCount(Wrappers.lambdaQuery(SessionRecordEntity.class)
                .eq(SessionRecordEntity::getSessionId, sessionId));
        if (existing > 0) {
            throw conflict("SESSION_RECORD_EXISTS", "该场次已有实际授课记录，请使用更正");
        }

        LocalDateTime actualStart = TeachingTime.parseToUtc(request.actualStartAt(), "actualStartAt");
        LocalDateTime actualEnd = TeachingTime.parseToUtc(request.actualEndAt(), "actualEndAt");
        LocalDateTime plannedStart = TeachingTime.parseToUtc(request.plannedStartAt(), "plannedStartAt");
        LocalDateTime plannedEnd = TeachingTime.parseToUtc(request.plannedEndAt(), "plannedEndAt");
        if (actualStart == null || actualEnd == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "实际开始与结束时间不能为空");
        }
        if (actualEnd.isBefore(actualStart)) {
            throw ApiException.badRequest("TIME_RANGE_INVALID", "实际结束时间不能早于开始时间");
        }
        if (plannedStart != null && plannedEnd != null && plannedEnd.isBefore(plannedStart)) {
            throw ApiException.badRequest("TIME_RANGE_INVALID", "计划结束时间不能早于开始时间");
        }
        Long courseVersionId = TeachingIds.parseOptional(request.courseVersionId(), "courseVersionId");
        if (courseVersionId == null) {
            courseVersionId = academicLookup.findClassCourseVersionId(classId);
        }
        if (courseVersionId == null) {
            throw ApiException.badRequest("COURSE_VERSION_REQUIRED", "请指定课程版本");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SessionRecordEntity record = new SessionRecordEntity();
        record.setSessionId(sessionId);
        record.setClassId(classId);
        record.setCourseVersionId(courseVersionId);
        record.setTeacherId(teacherId);
        record.setPlannedStartAt(plannedStart);
        record.setPlannedEndAt(plannedEnd);
        record.setPlannedContent(TeachingIds.blankToNull(request.plannedContent()));
        record.setActualStartAt(actualStart);
        record.setActualEndAt(actualEnd);
        record.setActualContent(request.actualContent().trim());
        record.setProgressNote(TeachingIds.blankToNull(request.progressNote()));
        record.setStatus("RECORDED");
        record.setVersion(0);
        record.setCreatedBy(teacherId);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        try {
            sessionRecordMapper.insert(record);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("SESSION_RECORD_EXISTS", "该场次已有实际授课记录，请使用更正");
        }
        return toView(record);
    }

    @Transactional
    public SessionRecordView correct(
            PlatformUserPrincipal principal, String recordIdText, SessionRecordCorrectionRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long recordId = TeachingIds.parse(recordIdText, "recordId");
        SessionRecordEntity record = requireRecord(recordId);
        if (!record.getTeacherId().equals(teacherId)) {
            throw TeachingAccess.forbidden("NOT_RECORD_OWNER", "只能更正本人的授课记录");
        }
        LocalDateTime actualStart = request.actualStartAt() == null
                ? record.getActualStartAt()
                : TeachingTime.parseToUtc(request.actualStartAt(), "actualStartAt");
        LocalDateTime actualEnd = request.actualEndAt() == null
                ? record.getActualEndAt()
                : TeachingTime.parseToUtc(request.actualEndAt(), "actualEndAt");
        if (actualEnd.isBefore(actualStart)) {
            throw ApiException.badRequest("TIME_RANGE_INVALID", "实际结束时间不能早于开始时间");
        }
        String reason = request.reason().trim();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        var update = Wrappers.lambdaUpdate(SessionRecordEntity.class)
                .eq(SessionRecordEntity::getId, recordId)
                .set(SessionRecordEntity::getStatus, "CORRECTED")
                .set(SessionRecordEntity::getVersion, record.getVersion() + 1)
                .set(SessionRecordEntity::getUpdatedBy, teacherId)
                .set(SessionRecordEntity::getUpdatedAt, now);
        if (request.actualStartAt() != null) {
            update.set(SessionRecordEntity::getActualStartAt, actualStart);
            logChange(recordId, "actual_start_at", record.getActualStartAt(), actualStart, reason, teacherId);
        }
        if (request.actualEndAt() != null) {
            update.set(SessionRecordEntity::getActualEndAt, actualEnd);
            logChange(recordId, "actual_end_at", record.getActualEndAt(), actualEnd, reason, teacherId);
        }
        if (request.actualContent() != null && !request.actualContent().isBlank()
                && !request.actualContent().trim().equals(record.getActualContent())) {
            update.set(SessionRecordEntity::getActualContent, request.actualContent().trim());
            changeLogWriter.write("TEACHING_SESSION", recordId, "actual_content",
                    record.getActualContent(), request.actualContent().trim(), reason, teacherId);
        }
        if (request.progressNote() != null) {
            update.set(SessionRecordEntity::getProgressNote, TeachingIds.blankToNull(request.progressNote()));
            changeLogWriter.write("TEACHING_SESSION", recordId, "progress_note",
                    record.getProgressNote(), request.progressNote().trim(), reason, teacherId);
        }
        sessionRecordMapper.update(null, update);
        return toView(requireRecord(recordId));
    }

    public List<SessionRecordView> listBySession(PlatformUserPrincipal principal, String sessionIdText) {
        Long sessionId = TeachingIds.parse(sessionIdText, "sessionId");
        Long teacherId = access.isAdmin(principal) ? null : access.requireTeacher(principal);
        List<SessionRecordEntity> records = sessionRecordMapper.selectList(
                Wrappers.lambdaQuery(SessionRecordEntity.class)
                        .eq(SessionRecordEntity::getSessionId, sessionId)
                        .orderByAsc(SessionRecordEntity::getCreatedAt));
        if (teacherId != null) {
            for (SessionRecordEntity record : records) {
                access.requireClassTeacher(principal, record.getClassId());
            }
        }
        return records.stream().map(TeachingSessionService::toView).toList();
    }

    public List<SessionStudentView> listStudents(PlatformUserPrincipal principal, String recordIdText) {
        Long recordId = TeachingIds.parse(recordIdText, "recordId");
        SessionRecordEntity record = requireRecord(recordId);
        if (!access.isAdmin(principal)) {
            Long teacherId = access.requireTeacher(principal);
            access.requireClassTeacher(principal, record.getClassId());
        }
        Map<Long, SessionStudentStatusEntity> statusByStudent = new HashMap<>();
        studentStatusMapper.selectList(Wrappers.lambdaQuery(SessionStudentStatusEntity.class)
                        .eq(SessionStudentStatusEntity::getRecordId, recordId))
                .forEach(status -> statusByStudent.put(status.getStudentId(), status));
        List<SessionStudentView> views = new ArrayList<>();
        for (Long studentId : academicLookup.findStudentIdsByClass(record.getClassId())) {
            SessionStudentStatusEntity status = statusByStudent.get(studentId);
            views.add(new SessionStudentView(
                    String.valueOf(studentId), academicLookup.findStudentName(studentId),
                    status != null && Boolean.TRUE.equals(status.getCompletedFlag()),
                    status == null ? null : TeachingTime.toView(status.getCompletedAt())));
        }
        return views;
    }

    @Transactional
    public SessionStudentView confirmSessionStudent(
            PlatformUserPrincipal principal, String recordIdText, String studentIdText) {
        Long teacherId = access.requireTeacher(principal);
        Long recordId = TeachingIds.parse(recordIdText, "recordId");
        Long studentId = TeachingIds.parse(studentIdText, "studentId");
        SessionRecordEntity record = requireRecord(recordId);
        access.requireClassTeacher(principal, record.getClassId());
        Long studentClassId = academicLookup.findStudentClassId(studentId);
        if (studentClassId == null || !studentClassId.equals(record.getClassId())) {
            throw TeachingAccess.forbidden("STUDENT_NOT_IN_CLASS", "该学生不属于本次授课班级");
        }
        SessionStudentStatusEntity status = studentStatusMapper.selectOne(
                Wrappers.lambdaQuery(SessionStudentStatusEntity.class)
                        .eq(SessionStudentStatusEntity::getRecordId, recordId)
                        .eq(SessionStudentStatusEntity::getStudentId, studentId)
                        .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (status == null) {
            status = new SessionStudentStatusEntity();
            status.setRecordId(recordId);
            status.setSessionId(record.getSessionId());
            status.setClassId(record.getClassId());
            status.setStudentId(studentId);
            status.setCompletedFlag(true);
            status.setCompletedBy(teacherId);
            status.setCompletedAt(now);
            status.setUpdatedAt(now);
            try {
                studentStatusMapper.insert(status);
            } catch (DataIntegrityViolationException ex) {
                throw conflict("SESSION_STUDENT_CONFLICT", "本节完成状态已被其他操作更新，请刷新后重试");
            }
        } else if (!Boolean.TRUE.equals(status.getCompletedFlag())) {
            status.setCompletedFlag(true);
            status.setCompletedBy(teacherId);
            status.setCompletedAt(now);
            status.setUpdatedAt(now);
            studentStatusMapper.updateById(status);
        }
        return new SessionStudentView(
                String.valueOf(studentId), academicLookup.findStudentName(studentId), true,
                TeachingTime.toView(status.getCompletedAt()));
    }

    @Transactional
    public StudentProgressView confirmProgress(
            PlatformUserPrincipal principal, String studentIdText, ProgressConfirmRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long studentId = TeachingIds.parse(studentIdText, "studentId");
        Long studentClassId = academicLookup.findStudentClassId(studentId);
        if (studentClassId == null) {
            throw ApiException.notFound("STUDENT_NOT_FOUND", "未找到该学生");
        }
        Long classId = TeachingIds.parseOptional(request.classId(), "classId");
        if (classId != null && !classId.equals(studentClassId)) {
            throw TeachingAccess.forbidden("STUDENT_NOT_IN_CLASS", "该学生不属于所选班级");
        }
        access.requireClassTeacher(principal, studentClassId);
        Long courseVersionId = TeachingIds.parseOptional(request.courseVersionId(), "courseVersionId");
        if (courseVersionId == null) {
            courseVersionId = academicLookup.findClassCourseVersionId(studentClassId);
        }
        if (courseVersionId == null) {
            throw ApiException.badRequest("COURSE_VERSION_REQUIRED", "请指定课程版本");
        }
        Long sourceRecordId = TeachingIds.parseOptional(request.sourceRecordId(), "sourceRecordId");
        if (sourceRecordId != null) {
            SessionRecordEntity record = requireRecord(sourceRecordId);
            if (!record.getClassId().equals(studentClassId)) {
                throw ApiException.badRequest("SOURCE_RECORD_MISMATCH", "依据的授课记录不属于该学生班级");
            }
        }
        boolean learned = Boolean.TRUE.equals(request.learned());
        CourseStudentProgressEntity progress = progressMapper.selectOne(
                Wrappers.lambdaQuery(CourseStudentProgressEntity.class)
                        .eq(CourseStudentProgressEntity::getClassId, studentClassId)
                        .eq(CourseStudentProgressEntity::getCourseVersionId, courseVersionId)
                        .eq(CourseStudentProgressEntity::getStudentId, studentId)
                        .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String reason = TeachingIds.blankToNull(request.reason());
        if (progress == null) {
            if (!learned) {
                return new StudentProgressView(String.valueOf(studentId), String.valueOf(studentClassId),
                        String.valueOf(courseVersionId), false, null, null);
            }
            progress = new CourseStudentProgressEntity();
            progress.setClassId(studentClassId);
            progress.setCourseVersionId(courseVersionId);
            progress.setStudentId(studentId);
            progress.setLearnedFlag(true);
            progress.setLearnedAt(now);
            progress.setConfirmedBy(teacherId);
            progress.setSourceRecordId(sourceRecordId);
            progress.setUpdatedAt(now);
            try {
                progressMapper.insert(progress);
            } catch (DataIntegrityViolationException ex) {
                throw conflict("PROGRESS_CONFLICT", "课程已学状态已被其他操作更新，请刷新后重试");
            }
        } else {
            boolean before = Boolean.TRUE.equals(progress.getLearnedFlag());
            if (before == learned) {
                return toProgressView(progress);
            }
            if (reason == null) {
                throw ApiException.badRequest("REASON_REQUIRED", "更改课程已学结论必须填写原因");
            }
            progress.setLearnedFlag(learned);
            progress.setLearnedAt(learned ? now : null);
            progress.setConfirmedBy(teacherId);
            progress.setSourceRecordId(sourceRecordId);
            progress.setUpdatedAt(now);
            progressMapper.updateById(progress);
            changeLogWriter.write("COURSE_STUDENT_PROGRESS", progress.getId(), "learned_flag",
                    String.valueOf(before), String.valueOf(learned), reason, teacherId);
        }
        return toProgressView(progress);
    }

    public StudentProgressView progressOf(PlatformUserPrincipal principal, String studentIdText) {
        Long studentId = TeachingIds.parse(studentIdText, "studentId");
        Long studentClassId = academicLookup.findStudentClassId(studentId);
        if (studentClassId == null) {
            throw ApiException.notFound("STUDENT_NOT_FOUND", "未找到该学生");
        }
        if (!access.isAdmin(principal)) {
            if (access.isStudent(principal)) {
                TeachingAccess.StudentIdentity me = access.requireStudent(principal);
                if (!me.studentId().equals(studentId)) {
                    throw TeachingAccess.forbidden("NOT_STUDENT_SELF", "只能查看本人的课程进度");
                }
            } else {
                Long teacherId = access.requireTeacher(principal);
                access.requireClassTeacher(principal, studentClassId);
            }
        }
        return progressView(studentId, studentClassId);
    }

    /** 学生查看本人进度，不需要客户端知道自己档案编号。 */
    public StudentProgressView myProgress(PlatformUserPrincipal principal) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        return progressView(me.studentId(), me.classId());
    }

    private StudentProgressView progressView(Long studentId, Long studentClassId) {
        Long courseVersionId = academicLookup.findClassCourseVersionId(studentClassId);
        CourseStudentProgressEntity progress = courseVersionId == null ? null : progressMapper.selectOne(
                Wrappers.lambdaQuery(CourseStudentProgressEntity.class)
                        .eq(CourseStudentProgressEntity::getClassId, studentClassId)
                        .eq(CourseStudentProgressEntity::getCourseVersionId, courseVersionId)
                        .eq(CourseStudentProgressEntity::getStudentId, studentId)
                        .last("LIMIT 1"));
        if (progress == null) {
            return new StudentProgressView(String.valueOf(studentId), String.valueOf(studentClassId),
                    TeachingIds.str(courseVersionId), false, null, null);
        }
        return toProgressView(progress);
    }

    private void logChange(Long recordId, String field, LocalDateTime before, LocalDateTime after,
            String reason, Long teacherId) {
        changeLogWriter.write("TEACHING_SESSION", recordId, field,
                TeachingTime.format(before), TeachingTime.format(after), reason, teacherId);
    }

    private SessionRecordEntity requireRecord(Long recordId) {
        SessionRecordEntity record = sessionRecordMapper.selectById(recordId);
        if (record == null) {
            throw ApiException.notFound("SESSION_RECORD_NOT_FOUND", "未找到该授课记录");
        }
        return record;
    }

    private static SessionRecordView toView(SessionRecordEntity record) {
        return new SessionRecordView(
                String.valueOf(record.getId()), String.valueOf(record.getSessionId()),
                String.valueOf(record.getClassId()), String.valueOf(record.getCourseVersionId()),
                String.valueOf(record.getTeacherId()),
                TeachingTime.toView(record.getPlannedStartAt()), TeachingTime.toView(record.getPlannedEndAt()),
                record.getPlannedContent(),
                TeachingTime.toView(record.getActualStartAt()), TeachingTime.toView(record.getActualEndAt()),
                record.getActualContent(), record.getProgressNote(), record.getStatus(),
                TeachingTime.toView(record.getCreatedAt()));
    }

    private static StudentProgressView toProgressView(CourseStudentProgressEntity progress) {
        return new StudentProgressView(
                String.valueOf(progress.getStudentId()), String.valueOf(progress.getClassId()),
                String.valueOf(progress.getCourseVersionId()), Boolean.TRUE.equals(progress.getLearnedFlag()),
                TeachingTime.toView(progress.getLearnedAt()), TeachingIds.str(progress.getConfirmedBy()));
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
