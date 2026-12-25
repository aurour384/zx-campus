package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.ClassQuestionRequest;
import com.zxcampus.teaching.dto.ClassQuestionView;
import com.zxcampus.teaching.dto.QuestionFollowupRequest;
import com.zxcampus.teaching.dto.QuestionFollowupView;
import com.zxcampus.teaching.entity.ClassQuestionEntity;
import com.zxcampus.teaching.entity.QuestionFollowupEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.ClassQuestionMapper;
import com.zxcampus.teaching.mapper.QuestionFollowupMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙06 · S07/T11/A04：课堂疑问与跟进。
 * 疑问只供本人、该班负责老师及授权管理者查阅；与评教开关无关，评教关闭时仍可记录。
 * 课程版本与场次随疑问返回，甲06 备课时可据此返回原课。
 */
@Service
public class ClassQuestionService {

    private static final String STATUS_OPEN = "OPEN";
    private static final String STATUS_FOLLOWED = "FOLLOWED";
    private static final Set<String> STATUSES = Set.of(STATUS_OPEN, STATUS_FOLLOWED);

    private final ClassQuestionMapper questionMapper;
    private final QuestionFollowupMapper followupMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;

    public ClassQuestionService(
            ClassQuestionMapper questionMapper,
            QuestionFollowupMapper followupMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access) {
        this.questionMapper = questionMapper;
        this.followupMapper = followupMapper;
        this.academicLookup = academicLookup;
        this.access = access;
    }

    /** 学生本人记录疑问：班级取当前档案，场次须属于本班；不依赖评教是否开启。 */
    @Transactional
    public ClassQuestionView ask(PlatformUserPrincipal principal, ClassQuestionRequest request) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        Long sessionId = TeachingIds.parseOptional(request.sessionId(), "sessionId");
        Long courseVersionId = TeachingIds.parseOptional(request.courseVersionId(), "courseVersionId");
        if (courseVersionId != null && academicLookup.findCourseVersionName(courseVersionId) == null) {
            throw ApiException.badRequest("COURSE_VERSION_NOT_FOUND", "课程版本不存在，请核对课程版本编号");
        }
        if (sessionId != null) {
            Long sessionClassId = academicLookup.findSessionClassId(sessionId);
            if (sessionClassId == null) {
                throw ApiException.notFound("SESSION_NOT_FOUND", "未找到该场次");
            }
            if (!sessionClassId.equals(me.classId())) {
                throw TeachingAccess.forbidden("SESSION_NOT_IN_CLASS", "只能对本班场次记录疑问");
            }
            if (courseVersionId == null) {
                courseVersionId = academicLookup.findSessionCourseVersionId(sessionId);
            }
        }
        if (courseVersionId == null) {
            courseVersionId = academicLookup.findClassCourseVersionId(me.classId());
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ClassQuestionEntity entity = new ClassQuestionEntity();
        entity.setClassId(me.classId());
        entity.setCourseVersionId(courseVersionId);
        entity.setSessionId(sessionId);
        entity.setKnowledgePoint(TeachingIds.blankToNull(request.knowledgePoint()));
        entity.setStudentId(me.studentId());
        entity.setContent(request.content().trim());
        entity.setStatus(STATUS_OPEN);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        questionMapper.insert(entity);
        return toView(entity, List.of(), new HashMap<>(), new HashMap<>());
    }

    /** 学生查看本人疑问与老师跟进，不返回同班同学的内容。 */
    public List<ClassQuestionView> myQuestions(PlatformUserPrincipal principal) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        List<ClassQuestionEntity> questions = questionMapper.selectList(
                Wrappers.lambdaQuery(ClassQuestionEntity.class)
                        .eq(ClassQuestionEntity::getStudentId, me.studentId())
                        .orderByDesc(ClassQuestionEntity::getCreatedAt));
        return toViews(questions);
    }

    /**
     * 负责老师按班级查询；管理员按授权查询全部。
     * 可按课程版本或场次过滤，供备课入口回看上次课堂疑问。
     */
    public List<ClassQuestionView> list(
            PlatformUserPrincipal principal,
            String classIdText,
            String courseVersionIdText,
            String sessionIdText,
            String status) {
        Long classId = TeachingIds.parseOptional(classIdText, "classId");
        if (!access.isAdmin(principal)) {
            access.requireTeacher(principal);
            if (classId == null) {
                throw ApiException.badRequest("CLASS_REQUIRED", "教师查询课堂疑问必须指定班级");
            }
            access.requireClassTeacher(principal, classId);
        }
        Long courseVersionId = TeachingIds.parseOptional(courseVersionIdText, "courseVersionId");
        Long sessionId = TeachingIds.parseOptional(sessionIdText, "sessionId");
        String normalizedStatus = TeachingIds.blankToNull(status);
        if (normalizedStatus != null) {
            normalizedStatus = normalizedStatus.toUpperCase();
            if (!STATUSES.contains(normalizedStatus)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "status 只能为 OPEN 或 FOLLOWED");
            }
        }
        var query = Wrappers.lambdaQuery(ClassQuestionEntity.class)
                .eq(classId != null, ClassQuestionEntity::getClassId, classId)
                .eq(courseVersionId != null, ClassQuestionEntity::getCourseVersionId, courseVersionId)
                .eq(sessionId != null, ClassQuestionEntity::getSessionId, sessionId)
                .eq(normalizedStatus != null, ClassQuestionEntity::getStatus, normalizedStatus)
                .orderByDesc(ClassQuestionEntity::getCreatedAt);
        return toViews(questionMapper.selectList(query));
    }

    /** 单条详情：本人、该班负责老师、授权管理者可查，其他人 403。 */
    public ClassQuestionView detail(PlatformUserPrincipal principal, String questionIdText) {
        ClassQuestionEntity question = requireQuestion(TeachingIds.parse(questionIdText, "questionId"));
        requireVisible(principal, question);
        return toViews(List.of(question)).get(0);
    }

    /** 负责老师记录跟进意见，状态转为已跟进；管理员没有跟进权，只能按授权查询。 */
    @Transactional
    public ClassQuestionView followUp(
            PlatformUserPrincipal principal, String questionIdText, QuestionFollowupRequest request) {
        Long teacherId = access.requireTeacher(principal);
        ClassQuestionEntity question = requireQuestion(TeachingIds.parse(questionIdText, "questionId"));
        access.requireClassTeacher(principal, question.getClassId());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        QuestionFollowupEntity followup = new QuestionFollowupEntity();
        followup.setQuestionId(question.getId());
        followup.setTeacherId(teacherId);
        followup.setContent(request.content().trim());
        followup.setCreatedAt(now);
        followupMapper.insert(followup);
        if (!STATUS_FOLLOWED.equals(question.getStatus())) {
            questionMapper.update(null, Wrappers.lambdaUpdate(ClassQuestionEntity.class)
                    .eq(ClassQuestionEntity::getId, question.getId())
                    .set(ClassQuestionEntity::getStatus, STATUS_FOLLOWED)
                    .set(ClassQuestionEntity::getUpdatedAt, now));
        }
        return toViews(List.of(requireQuestion(question.getId()))).get(0);
    }

    private void requireVisible(PlatformUserPrincipal principal, ClassQuestionEntity question) {
        if (access.isAdmin(principal)) {
            return;
        }
        if (access.isStudent(principal)) {
            TeachingAccess.StudentIdentity me = access.requireStudent(principal);
            if (!me.studentId().equals(question.getStudentId())) {
                throw TeachingAccess.forbidden("NOT_QUESTION_OWNER", "只能查看本人的课堂疑问");
            }
            return;
        }
        access.requireTeacher(principal);
        access.requireClassTeacher(principal, question.getClassId());
    }

    private ClassQuestionEntity requireQuestion(Long questionId) {
        ClassQuestionEntity question = questionMapper.selectById(questionId);
        if (question == null) {
            throw ApiException.notFound("QUESTION_NOT_FOUND", "未找到该课堂疑问");
        }
        return question;
    }

    private List<ClassQuestionView> toViews(List<ClassQuestionEntity> questions) {
        if (questions.isEmpty()) {
            return List.of();
        }
        List<Long> questionIds = questions.stream().map(ClassQuestionEntity::getId).toList();
        Map<Long, List<QuestionFollowupEntity>> followupsByQuestion = new HashMap<>();
        followupMapper.selectList(Wrappers.lambdaQuery(QuestionFollowupEntity.class)
                        .in(QuestionFollowupEntity::getQuestionId, questionIds)
                        .orderByAsc(QuestionFollowupEntity::getCreatedAt))
                .forEach(followup -> followupsByQuestion
                        .computeIfAbsent(followup.getQuestionId(), key -> new ArrayList<>())
                        .add(followup));
        Set<Long> teacherIds = new LinkedHashSet<>();
        followupsByQuestion.values().forEach(list -> list.forEach(item -> teacherIds.add(item.getTeacherId())));
        Map<Long, String> teacherNames = new HashMap<>();
        teacherIds.forEach(id -> teacherNames.put(id, academicLookup.findTeacherName(id)));
        Map<Long, String> classNames = new HashMap<>();
        Map<Long, String> studentNames = new HashMap<>();
        List<ClassQuestionView> views = new ArrayList<>();
        for (ClassQuestionEntity question : questions) {
            List<QuestionFollowupView> followupViews = followupsByQuestion
                    .getOrDefault(question.getId(), List.of()).stream()
                    .map(item -> new QuestionFollowupView(
                            String.valueOf(item.getId()), String.valueOf(item.getTeacherId()),
                            teacherNames.get(item.getTeacherId()), item.getContent(),
                            TeachingTime.toView(item.getCreatedAt())))
                    .toList();
            views.add(toView(question, followupViews, classNames, studentNames));
        }
        return views;
    }

    /** 同一列表内按班级/学生去重，避免每条疑问重复查姓名与班级。 */
    private ClassQuestionView toView(
            ClassQuestionEntity question,
            List<QuestionFollowupView> followups,
            Map<Long, String> classNames,
            Map<Long, String> studentNames) {
        String className = classNames.containsKey(question.getClassId())
                ? classNames.get(question.getClassId())
                : academicLookup.findClassName(question.getClassId());
        classNames.put(question.getClassId(), className);
        String studentName = studentNames.containsKey(question.getStudentId())
                ? studentNames.get(question.getStudentId())
                : academicLookup.findStudentName(question.getStudentId());
        studentNames.put(question.getStudentId(), studentName);
        return new ClassQuestionView(
                String.valueOf(question.getId()),
                String.valueOf(question.getClassId()),
                className,
                TeachingIds.str(question.getCourseVersionId()),
                TeachingIds.str(question.getSessionId()),
                question.getKnowledgePoint(),
                String.valueOf(question.getStudentId()),
                studentName,
                question.getContent(),
                question.getStatus(),
                TeachingTime.toView(question.getCreatedAt()),
                followups);
    }
}
