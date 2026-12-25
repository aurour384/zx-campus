package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.ImprovementCountsView;
import com.zxcampus.insight.dto.ImprovementFilterOptionsView;
import com.zxcampus.insight.dto.ImprovementOptionView;
import com.zxcampus.insight.dto.ImprovementPageView;
import com.zxcampus.insight.dto.ImprovementTaskView;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.OrgDirectory;
import com.zxcampus.insight.port.OrgDirectoryPort;
import com.zxcampus.insight.port.OrgDirectory.ClassInfo;
import com.zxcampus.insight.port.TeachingIssue;
import com.zxcampus.insight.port.TeachingIssueRepository;
import com.zxcampus.insight.port.TeachingIssueStatus;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 丙01 · A16 管理待办「改进」栏。
 *
 * <p>口径（12/25 定稿）：改进 = 丙02 教学监督里「已指派、老师尚未提交落实说明或管理者尚未办结」的改进任务，
 * 即 {@code insight_teaching_issue.status != CLOSED}：
 * <ul>
 *   <li>ASSIGNED（含继续跟进后回到待提交）：待老师提交落实说明 → progress = PENDING_EVIDENCE；</li>
 *   <li>EVIDENCE_SUBMITTED：老师已提交、管理者尚未办结 → progress = PENDING_CLOSE；</li>
 *   <li>CLOSED（改进完成或无需改进直接结束）：不计入；已办结后被重新指派回未办结状态时按「未办结即计入改进」计入。</li>
 * </ul>
 * 补交（乙侧退回后重新提交）仍单列在批次统计里，数据来自作业提交，不进入本名单，两者不重复统计。
 *
 * <p>筛选：班级/课程（课程版本）/批次，按下钻名单中每条改进任务关联范围解析出的班级与课程匹配：
 * 班级入口 → 该班；课程版本入口 → 使用该课程版本的班级；排课场次入口 → 场次所属班级；
 * 学生入口 → 学生所在班级；老师、旧课程入口无法归属到班级/课程的只在「全部」出现。
 * 批次按其所属班级匹配该班的改进任务（批次归属班级通过甲侧班级名称/编号解析）。
 */
@Service
public class ImprovementTodoService {

    private static final String PROGRESS_PENDING_EVIDENCE = "PENDING_EVIDENCE";
    private static final String PROGRESS_PENDING_CLOSE = "PENDING_CLOSE";

    private final TeachingIssueRepository issueRepository;
    private final BatchRecordQueryPort batchQueryPort;
    private final OrgDirectoryPort orgDirectoryPort;

    public ImprovementTodoService(
            TeachingIssueRepository issueRepository,
            BatchRecordQueryPort batchQueryPort,
            OrgDirectoryPort orgDirectoryPort) {
        this.issueRepository = issueRepository;
        this.batchQueryPort = batchQueryPort;
        this.orgDirectoryPort = orgDirectoryPort;
    }

    @Transactional(readOnly = true)
    public ImprovementPageView page(PlatformUserPrincipal principal, String classId, String courseVersionId,
                                    String batchId, int page, int pageSize) {
        if (page < 1) {
            throw ApiException.badRequest("VALIDATION_ERROR", "page 必须大于等于 1");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw ApiException.badRequest("VALIDATION_ERROR", "pageSize 必须在 1 到 100 之间");
        }
        String classFilter = trimToNull(classId);
        String courseFilter = trimToNull(courseVersionId);
        String batchFilter = trimToNull(batchId);

        OrgDirectory directory = orgDirectoryPort.load();
        List<BatchSummary> batches = batchQueryPort.listBatches(principal);
        String batchClassId = batchFilter == null ? null : resolveBatchClassId(batchFilter, batches, directory);
        boolean batchUnresolved = batchFilter != null && batchClassId == null;

        List<Resolved> open = issueRepository.findAllIssues().stream()
                .filter(ImprovementTodoService::isOpenImprovement)
                .map(issue -> resolve(issue, directory))
                .toList();

        List<Resolved> filtered = open.stream()
                .filter(item -> classFilter == null || item.classIds().contains(classFilter))
                .filter(item -> courseFilter == null || item.courseVersionIds().contains(courseFilter))
                .filter(item -> batchFilter == null
                        || (!batchUnresolved && item.classIds().contains(batchClassId)))
                .sorted(Comparator
                        .comparing((Resolved item) -> item.view().updatedAt(),
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(item -> item.view().id(), Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        int total = filtered.size();
        int pendingEvidence = (int) filtered.stream()
                .filter(item -> item.view().status().equals(TeachingIssueStatus.ASSIGNED.name()))
                .count();
        int pendingClose = total - pendingEvidence;

        int fromIndex = Math.min((page - 1) * pageSize, total);
        int toIndex = Math.min(fromIndex + pageSize, total);
        List<ImprovementTaskView> items = filtered.subList(fromIndex, toIndex).stream()
                .map(Resolved::view)
                .toList();

        return new ImprovementPageView(
                total,
                page,
                pageSize,
                new ImprovementCountsView(total, pendingEvidence, pendingClose),
                options(open, batches, directory),
                items);
    }

    /** 未办结即计入改进：CLOSED（含 IMPROVED / NO_IMPROVEMENT）不计，其余状态计入。 */
    static boolean isOpenImprovement(TeachingIssue issue) {
        return issue.status() != null && issue.status() != TeachingIssueStatus.CLOSED;
    }

    private Resolved resolve(TeachingIssue issue, OrgDirectory directory) {
        Set<String> classIds = new LinkedHashSet<>();
        Set<String> courseVersionIds = new LinkedHashSet<>();
        String type = issue.scopeType() == null ? "" : issue.scopeType().toUpperCase(Locale.ROOT);
        String ref = issue.scopeRef() == null ? "" : issue.scopeRef();
        String scopeLabel;
        switch (type) {
            case "CLASS" -> {
                addIfText(classIds, ref);
                ClassInfo classInfo = directory.classes().get(ref);
                if (classInfo != null) {
                    addIfText(courseVersionIds, classInfo.courseVersionId());
                }
                scopeLabel = "班级 · " + (classInfo == null ? ref : classInfo.name());
            }
            case "COURSE_VERSION" -> {
                addIfText(courseVersionIds, ref);
                directory.classes().values().stream()
                        .filter(classInfo -> Objects.equals(classInfo.courseVersionId(), ref))
                        .sorted(Comparator.comparing(ClassInfo::classId))
                        .forEach(classInfo -> classIds.add(classInfo.classId()));
                OrgDirectory.CourseInfo course = directory.courses().get(ref);
                scopeLabel = "课程版本 · " + (course == null ? ref : course.name());
            }
            case "TEACHING_SESSION" -> {
                OrgDirectory.SessionInfo session = directory.sessions().get(ref);
                if (session != null) {
                    addIfText(classIds, session.classId());
                    ClassInfo classInfo = directory.classes().get(session.classId());
                    if (classInfo != null) {
                        addIfText(courseVersionIds, classInfo.courseVersionId());
                    }
                    String className = classInfo == null ? session.classId() : classInfo.name();
                    scopeLabel = "排课场次 · " + className
                            + (session.sessionDate() == null ? "" : " " + session.sessionDate());
                } else {
                    scopeLabel = "排课场次 · " + ref;
                }
            }
            case "COURSE" -> scopeLabel = "课程 · " + ref;
            case "TEACHER" -> {
                OrgDirectory.TeacherInfo teacher = directory.teachers().get(ref);
                scopeLabel = "老师 · " + (teacher == null ? ref : teacher.name());
            }
            case "STUDENT" -> {
                OrgDirectory.StudentInfo student = directory.students().get(ref);
                if (student != null) {
                    addIfText(classIds, student.classId());
                    ClassInfo classInfo = directory.classes().get(student.classId());
                    if (classInfo != null) {
                        addIfText(courseVersionIds, classInfo.courseVersionId());
                    }
                }
                scopeLabel = "学生 · " + (student == null ? ref : student.name());
            }
            default -> scopeLabel = (type.isEmpty() ? "范围" : type) + " · " + ref;
        }

        List<String> classNames = classIds.stream()
                .map(id -> {
                    ClassInfo info = directory.classes().get(id);
                    return info == null ? id : info.name();
                })
                .toList();
        List<String> courseNames = courseVersionIds.stream()
                .map(id -> {
                    OrgDirectory.CourseInfo info = directory.courses().get(id);
                    return info == null ? id : info.name();
                })
                .toList();
        OrgDirectory.TeacherInfo teacher = directory.teachers().get(issue.teacherId());
        String teacherName = teacher == null ? issue.teacherId() : teacher.name();
        String progress = issue.status() == TeachingIssueStatus.EVIDENCE_SUBMITTED
                ? PROGRESS_PENDING_CLOSE
                : PROGRESS_PENDING_EVIDENCE;

        ImprovementTaskView view = new ImprovementTaskView(
                issue.id(),
                issue.title(),
                issue.description(),
                issue.teacherId(),
                teacherName,
                issue.scopeType(),
                issue.scopeRef(),
                scopeLabel,
                issue.recordType(),
                issue.recordRef(),
                issue.requirement(),
                issue.status().name(),
                progress,
                issue.followUpReason(),
                List.copyOf(classIds),
                classNames,
                List.copyOf(courseVersionIds),
                courseNames,
                issue.createdAt(),
                issue.updatedAt());
        return new Resolved(view, classIds, courseVersionIds);
    }

    private ImprovementFilterOptionsView options(
            List<Resolved> open, List<BatchSummary> batches, OrgDirectory directory) {
        Map<String, String> classOptions = new LinkedHashMap<>();
        directory.classes().values().stream()
                .sorted(Comparator.comparing(info -> nullToEmpty(info.name())))
                .forEach(info -> classOptions.put(info.classId(), info.name()));
        Map<String, String> courseOptions = new LinkedHashMap<>();
        directory.courses().values().stream()
                .sorted(Comparator.comparing(info -> nullToEmpty(info.name())))
                .forEach(info -> courseOptions.put(info.courseVersionId(), info.name()));
        for (Resolved item : open) {
            for (String classId : item.classIds()) {
                classOptions.putIfAbsent(classId, classId);
            }
            for (String courseVersionId : item.courseVersionIds()) {
                courseOptions.putIfAbsent(courseVersionId, courseVersionId);
            }
        }
        List<ImprovementOptionView> classes = classOptions.entrySet().stream()
                .map(entry -> new ImprovementOptionView(entry.getKey(), entry.getValue()))
                .toList();
        List<ImprovementOptionView> courses = courseOptions.entrySet().stream()
                .map(entry -> new ImprovementOptionView(entry.getKey(), entry.getValue()))
                .toList();
        List<ImprovementOptionView> batchOptions = batches.stream()
                .map(batch -> new ImprovementOptionView(
                        batch.batchId(), batch.className() + " · " + batch.batchName()))
                .toList();
        return new ImprovementFilterOptionsView(classes, courses, batchOptions);
    }

    /**
     * 批次归属班级：批次摘要里的班级名为甲侧班级名称（真实适配器）或班级编号（兜底），按名称或编号解析为 classId。
     * 找不到该批次或无法归属班级时返回 null，按无匹配处理。
     */
    private static String resolveBatchClassId(String batchId, List<BatchSummary> batches, OrgDirectory directory) {
        BatchSummary batch = batches.stream()
                .filter(item -> batchId.equals(item.batchId()))
                .findFirst()
                .orElse(null);
        if (batch == null) {
            return null;
        }
        String classNameOrId = batch.className();
        if (classNameOrId == null || classNameOrId.isBlank()) {
            return null;
        }
        if (directory.classes().containsKey(classNameOrId)) {
            return classNameOrId;
        }
        return directory.classes().values().stream()
                .filter(info -> classNameOrId.equals(info.name()))
                .map(ClassInfo::classId)
                .findFirst()
                .orElse(null);
    }

    private static void addIfText(Set<String> target, String value) {
        if (value != null && !value.isBlank()) {
            target.add(value);
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record Resolved(ImprovementTaskView view, Set<String> classIds, Set<String> courseVersionIds) {
    }
}
