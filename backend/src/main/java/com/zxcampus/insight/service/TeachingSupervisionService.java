package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.CreateTeachingIssueRequest;
import com.zxcampus.insight.dto.ReviewTeachingIssueRequest;
import com.zxcampus.insight.dto.SubmitTeachingEvidenceRequest;
import com.zxcampus.insight.dto.TeachingIssueView;
import com.zxcampus.insight.port.EvidenceOutcome;
import com.zxcampus.insight.port.TeachingEvidence;
import com.zxcampus.insight.port.TeachingIssue;
import com.zxcampus.insight.port.TeachingIssueRepository;
import com.zxcampus.insight.port.TeachingIssueStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TeachingSupervisionService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");

    /** 甲侧主数据引用口径（甲 12/25 对接说明）：scopeType 推荐 COURSE_VERSION/CLASS/TEACHING_SESSION/TEACHER。 */
    private static final Set<String> SCOPE_TYPES = Set.of(
            "COURSE_VERSION", "CLASS", "TEACHING_SESSION", "TEACHER", "COURSE", "STUDENT");

    /** recordType：甲侧主数据 8 类 + 兼容历史取值（LESSON_PLAN 等旧页面/样例数据）。 */
    private static final Set<String> RECORD_TYPES = Set.of(
            "COURSE_VERSION", "OUTLINE_ITEM", "TRAINING_PLAN", "LESSON_PREP", "LESSON_MATERIAL",
            "RESOURCE", "CLASS", "TEACHING_SESSION",
            "LESSON_PLAN", "TEACHING_RECORD", "SUBMISSION_VERSION", "FEEDBACK", "SESSION_RECORD");

    private final TeachingIssueRepository repository;
    private final Clock clock;

    @Autowired
    public TeachingSupervisionService(TeachingIssueRepository repository) {
        this(repository, Clock.system(CST));
    }

    TeachingSupervisionService(TeachingIssueRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public TeachingIssueView create(CreateTeachingIssueRequest request) {
        TeachingIssue saved = repository.saveIssue(TeachingIssue.assigned(
                requireChoice(request.scopeType(), "scopeType", SCOPE_TYPES),
                requireText(request.scopeRef(), "scopeRef"),
                requireText(request.title(), "title"),
                trimToNull(request.description()),
                requireChoice(request.recordType(), "recordType", RECORD_TYPES),
                requireText(request.recordRef(), "recordRef"),
                requireText(request.teacherId(), "teacherId"),
                requireText(request.requirement(), "requirement"),
                requireText(request.operator(), "operator"),
                now()));
        return view(saved);
    }

    @Transactional(readOnly = true)
    public List<TeachingIssueView> list(String scopeType, String scopeRef, String teacherId, TeachingIssueStatus status) {
        String scopeTypeFilter = trimToNull(scopeType);
        String scopeRefFilter = trimToNull(scopeRef);
        String teacherFilter = trimToNull(teacherId);
        return repository.findAllIssues().stream()
                // 与 create 的大写归一化对齐，并按忽略大小写兼容历史小写存量数据
                .filter(issue -> scopeTypeFilter == null || scopeTypeFilter.equalsIgnoreCase(issue.scopeType()))
                .filter(issue -> scopeRefFilter == null || scopeRefFilter.equals(issue.scopeRef()))
                .filter(issue -> teacherFilter == null || teacherFilter.equals(issue.teacherId()))
                .filter(issue -> status == null || status == issue.status())
                .map(this::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public TeachingIssueView detail(long id) {
        return view(requireIssue(id));
    }

    @Transactional
    public TeachingIssueView submitEvidence(long id, SubmitTeachingEvidenceRequest request) {
        TeachingIssue issue = requireIssue(id);
        if (issue.status() == TeachingIssueStatus.CLOSED) {
            throw ApiException.badRequest("TEACHING_ISSUE_CLOSED", "问题已办结，不能再提交改进证据");
        }
        LocalDateTime now = now();
        repository.saveEvidence(new TeachingEvidence(
                null, id,
                requireText(request.evidenceType(), "evidenceType"),
                requireText(request.evidenceRef(), "evidenceRef"),
                trimToNull(request.description()),
                requireText(request.operator(), "operator"),
                EvidenceOutcome.PENDING, now, null));
        // 提交说明只进入待核对，不自动办结
        repository.updateIssue(issue.withEvidenceSubmitted(now));
        return detail(id);
    }

    @Transactional
    public TeachingIssueView review(long id, ReviewTeachingIssueRequest request) {
        TeachingIssue issue = requireIssue(id);
        String operator = requireText(request.operator(), "operator");
        String decision = requireText(request.decision(), "decision").toUpperCase(Locale.ROOT);
        if (issue.status() == TeachingIssueStatus.CLOSED) {
            throw ApiException.badRequest("TEACHING_ISSUE_CLOSED", "问题已办结，不能重复复核");
        }
        LocalDateTime now = now();
        switch (decision) {
            case "CLOSE" -> {
                if (issue.status() != TeachingIssueStatus.EVIDENCE_SUBMITTED) {
                    throw ApiException.badRequest("TEACHING_ISSUE_NO_EVIDENCE", "需先由老师提交改进证据后再办结");
                }
                List<TeachingEvidence> pending = pendingEvidence(id);
                if (pending.isEmpty()) {
                    throw ApiException.badRequest("TEACHING_ISSUE_NO_EVIDENCE", "没有待核对的改进证据，无法办结");
                }
                pending.forEach(evidence -> repository.updateEvidence(evidence.withOutcome(EvidenceOutcome.ACCEPTED, now)));
                repository.updateIssue(issue.withClosed("IMPROVED", trimToNull(request.note()), operator, now));
            }
            case "CONTINUE_FOLLOW_UP" -> {
                if (issue.status() != TeachingIssueStatus.EVIDENCE_SUBMITTED) {
                    throw ApiException.badRequest("TEACHING_ISSUE_NO_EVIDENCE", "需先提交改进证据后再决定继续跟进");
                }
                String reason = requireText(request.note(), "note");
                pendingEvidence(id).forEach(evidence ->
                        repository.updateEvidence(evidence.withOutcome(EvidenceOutcome.NOT_ACCEPTED, now)));
                repository.updateIssue(issue.withFollowUp(reason, now));
            }
            case "CLOSE_NO_IMPROVEMENT" -> {
                if (issue.status() != TeachingIssueStatus.ASSIGNED) {
                    throw ApiException.badRequest("TEACHING_ISSUE_HAS_EVIDENCE", "已提交改进证据，请核对证据后办结或继续跟进");
                }
                repository.updateIssue(issue.withClosed(
                        "NO_IMPROVEMENT", trimToNull(request.note()), operator, now));
            }
            default -> throw ApiException.badRequest("VALIDATION_ERROR", "不支持的复核决定：" + decision);
        }
        return detail(id);
    }

    private List<TeachingEvidence> pendingEvidence(long issueId) {
        return repository.findEvidenceList(issueId).stream()
                .filter(evidence -> evidence.outcome() == EvidenceOutcome.PENDING)
                .toList();
    }

    private TeachingIssueView view(TeachingIssue issue) {
        return TeachingIssueView.from(issue, repository.findEvidenceList(issue.id()));
    }

    private TeachingIssue requireIssue(long id) {
        return repository.findIssueById(id)
                .orElseThrow(() -> ApiException.notFound("TEACHING_ISSUE_NOT_FOUND", "教学监督问题不存在"));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", field + " 不能为空");
        }
        return value.trim();
    }

    /** 字典取值校验：统一大写后必须在允许集合内（甲侧主数据引用口径，甲 12/25 对接说明：scopeType 4 类 + 兼容历史取值）。 */
    private static String requireChoice(String value, String field, Set<String> allowed) {
        String normalized = requireText(value, field).toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw ApiException.badRequest("VALIDATION_ERROR", field + " 取值不支持：" + value);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
