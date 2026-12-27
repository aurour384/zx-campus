package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.adapter.SampleBatchRecordAdapter;
import com.zxcampus.insight.dto.ImprovementPageView;
import com.zxcampus.insight.dto.ImprovementTaskView;
import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.OrgDirectory;
import com.zxcampus.insight.port.OrgDirectoryPort;
import com.zxcampus.insight.port.TeachingEvidence;
import com.zxcampus.insight.port.TeachingIssue;
import com.zxcampus.insight.port.TeachingIssueRepository;
import com.zxcampus.insight.port.TeachingIssueStatus;
import com.zxcampus.platform.mapper.PlatformScopeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ImprovementTodoServiceTest {

    private static final PlatformUserPrincipal VIEWER =
            new PlatformUserPrincipal(1L, "admin", "", "管理员", "ACTIVE", List.of("ADMIN"));
    private static final PlatformUserPrincipal TEACHER =
            new PlatformUserPrincipal(2001L, "teacher", "", "张豪", "ACTIVE", List.of("TEACHER"));
    private static final PlatformUserPrincipal STUDENT =
            new PlatformUserPrincipal(3001L, "student", "", "陈思宁", "ACTIVE", List.of("STUDENT"));
    private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 25, 9, 0);

    private final FakeIssueRepository issues = new FakeIssueRepository();
    private final FakeBatchPort batches = new FakeBatchPort(List.of(
            new BatchSummary("9001", "第一次作业", null, "软件1班", "Web 全栈 A",
                    LocalDateTime.of(2026, 12, 28, 23, 59).atOffset(java.time.ZoneOffset.ofHours(8)), 10, false),
            new BatchSummary("9002", "第一次作业", null, "软件2班", "Web 全栈 B",
                    LocalDateTime.of(2026, 12, 28, 23, 59).atOffset(java.time.ZoneOffset.ofHours(8)), 10, false)));
    private final OrgDirectory directory = new OrgDirectory(
            Map.of(
                    "1001", new OrgDirectory.ClassInfo("1001", "软件1班", "4001"),
                    "1002", new OrgDirectory.ClassInfo("1002", "软件2班", "4002")),
            Map.of(
                    "4001", new OrgDirectory.CourseInfo("4001", "Web 全栈 A"),
                    "4002", new OrgDirectory.CourseInfo("4002", "Web 全栈 B")),
            Map.of(
                    "2001", new OrgDirectory.TeacherInfo("2001", "张老师"),
                    "2002", new OrgDirectory.TeacherInfo("2002", "李老师")),
            Map.of("7001", new OrgDirectory.SessionInfo("7001", "1001", LocalDate.of(2026, 12, 24))),
            Map.of("5003", new OrgDirectory.StudentInfo("5003", "王同学", "1001")));

    private ImprovementTodoService service() {
        return service(batches);
    }

    private ImprovementTodoService service(BatchRecordQueryPort port) {
        return service(port, accessService(accountId -> List.of(1001L, 1002L)));
    }

    private ImprovementTodoService service(BatchRecordQueryPort port, PlatformAccessService accessService) {
        OrgDirectoryPort directoryPort = () -> directory;
        return new ImprovementTodoService(issues, port, directoryPort, accessService);
    }

    private static PlatformAccessService accessService(java.util.function.Function<String, List<Long>> teacherScopes) {
        PlatformScopeMapper mapper = new PlatformScopeMapper() {
            @Override
            public List<Long> findAllActiveClassIds() {
                return List.of(1001L, 1002L);
            }

            @Override
            public int countActiveClass(Long classId) {
                return 1;
            }

            @Override
            public List<Long> findTeacherClassIds(String accountId) {
                return teacherScopes.apply(accountId);
            }

            @Override
            public Long findStudentClassId(String accountId) {
                return 1001L;
            }

            @Override
            public int countSessionForClass(Long sessionId, Long classId) {
                return 0;
            }
        };
        return new PlatformAccessService(mapper);
    }

    @Test
    void countsOnlyUnclosedIssuesAndSplitsByProgress() {
        long assigned = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long evidence = issue("COURSE_VERSION", "4001", "2002", TeachingIssueStatus.EVIDENCE_SUBMITTED, null);
        issue("CLASS", "1001", "2001", TeachingIssueStatus.CLOSED, "IMPROVED");
        issue("CLASS", "1001", "2001", TeachingIssueStatus.CLOSED, "NO_IMPROVEMENT");

        ImprovementPageView page = service().page(VIEWER, null, null, null, 1, 10);

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.counts().open()).isEqualTo(2);
        assertThat(page.counts().pendingEvidence()).isEqualTo(1);
        assertThat(page.counts().pendingClose()).isEqualTo(1);
        ImprovementTaskView first = page.items().stream().filter(item -> item.id() == assigned).findFirst().orElseThrow();
        assertThat(first.progress()).isEqualTo("PENDING_EVIDENCE");
        assertThat(first.teacherName()).isEqualTo("张老师");
        ImprovementTaskView second = page.items().stream().filter(item -> item.id() == evidence).findFirst().orElseThrow();
        assertThat(second.progress()).isEqualTo("PENDING_CLOSE");
        assertThat(second.teacherName()).isEqualTo("李老师");
    }

    @Test
    void closedIssueReassignedToOpenCountsAsImprovementAgain() {
        // 已办结又被重新指派：状态回到 ASSIGNED，仍保留旧办结人与办结时间 → 按「未办结即计入改进」计入
        issues.add(TeachingIssue.assigned(
                "CLASS", "1001", "重新指派的问题", null, "LESSON_PREP", "BP-1", "2001",
                "补充说明", "1", BASE.minusDays(3))
                .withClosed("IMPROVED", "原办结说明", "1", BASE.minusDays(2))
                .withFollowUp("重新打开继续跟进", BASE.minusDays(1)));

        ImprovementPageView page = service().page(VIEWER, null, null, null, 1, 10);

        assertThat(page.counts().open()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().get(0).status()).isEqualTo("ASSIGNED");
        assertThat(page.items().get(0).followUpReason()).isEqualTo("重新打开继续跟进");
    }

    @Test
    void resubmissionsFromReturnedAssignmentsAreNotCountedAsImprovements() {
        // 样例批次 6500 含 2 次补交；补交单列在批次统计，不进入改进待办
        ImprovementTodoService sampleService =
                new ImprovementTodoService(issues, new SampleBatchRecordAdapter(), () -> directory,
                        accessService(accountId -> List.of(1001L, 1002L)));
        ImprovementPageView empty = sampleService.page(VIEWER, null, null, null, 1, 10);
        assertThat(empty.counts().open()).isZero();
        assertThat(empty.items()).isEmpty();

        issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        ImprovementPageView withIssue = sampleService.page(VIEWER, null, null, null, 1, 10);
        assertThat(withIssue.counts().open()).isEqualTo(1);
        assertThat(withIssue.items()).extracting(ImprovementTaskView::title).containsExactly("问题标题");
    }

    @Test
    void filtersByClassCourseAndBatchThroughResolvedScope() {
        long classIssue = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long courseIssue = issue("COURSE_VERSION", "4001", "2002", TeachingIssueStatus.EVIDENCE_SUBMITTED, null);
        long sessionIssue = issue("TEACHING_SESSION", "7001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long studentIssue = issue("STUDENT", "5003", "2001", TeachingIssueStatus.ASSIGNED, null);
        long otherClass = issue("CLASS", "1002", "2002", TeachingIssueStatus.ASSIGNED, null);
        long teacherIssue = issue("TEACHER", "2001", "2001", TeachingIssueStatus.ASSIGNED, null);

        ImprovementPageView all = service().page(VIEWER, null, null, null, 1, 10);
        assertThat(all.total()).isEqualTo(6);

        ImprovementPageView byClass = service().page(VIEWER, "1001", null, null, 1, 10);
        assertThat(byClass.counts().open()).isEqualTo(4);
        assertThat(byClass.counts().pendingEvidence()).isEqualTo(3);
        assertThat(byClass.counts().pendingClose()).isEqualTo(1);
        assertThat(byClass.items()).extracting(ImprovementTaskView::id)
                .containsExactlyInAnyOrder(classIssue, courseIssue, sessionIssue, studentIssue);
        assertThat(byClass.items()).extracting(ImprovementTaskView::id).doesNotContain(teacherIssue);

        ImprovementPageView byCourse = service().page(VIEWER, null, "4002", null, 1, 10);
        assertThat(byCourse.items()).extracting(ImprovementTaskView::id).containsExactly(otherClass);

        ImprovementPageView byBatch = service().page(VIEWER, null, null, "9001", 1, 10);
        assertThat(byBatch.items()).extracting(ImprovementTaskView::id)
                .containsExactlyInAnyOrder(classIssue, courseIssue, sessionIssue, studentIssue);

        ImprovementPageView otherBatch = service().page(VIEWER, null, null, "9002", 1, 10);
        assertThat(otherBatch.items()).extracting(ImprovementTaskView::id).containsExactly(otherClass);

        ImprovementPageView unknownBatch = service().page(VIEWER, null, null, "no-such-batch", 1, 10);
        assertThat(unknownBatch.total()).isZero();
        assertThat(unknownBatch.counts().open()).isZero();
        assertThat(unknownBatch.options().batches()).hasSize(2);
    }

    @Test
    void resolvesScopeLabelsAndFilterOptions() {
        issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        issue("TEACHING_SESSION", "7001", "2001", TeachingIssueStatus.ASSIGNED, null);
        issue("STUDENT", "5003", "2001", TeachingIssueStatus.ASSIGNED, null);
        issue("COURSE_VERSION", "4999", "2001", TeachingIssueStatus.ASSIGNED, null);

        ImprovementPageView page = service().page(VIEWER, null, null, null, 1, 10);

        Map<String, ImprovementTaskView> byTitle = new LinkedHashMap<>();
        page.items().forEach(item -> byTitle.put(item.scopeType() + ":" + item.scopeRef(), item));
        assertThat(byTitle.get("CLASS:1001").scopeLabel()).isEqualTo("班级 · 软件1班");
        assertThat(byTitle.get("CLASS:1001").classNames()).containsExactly("软件1班");
        assertThat(byTitle.get("CLASS:1001").courseNames()).containsExactly("Web 全栈 A");
        assertThat(byTitle.get("TEACHING_SESSION:7001").scopeLabel()).isEqualTo("排课场次 · 软件1班 2026-12-24");
        assertThat(byTitle.get("STUDENT:5003").scopeLabel()).isEqualTo("学生 · 王同学");
        assertThat(byTitle.get("STUDENT:5003").classIds()).containsExactly("1001");
        assertThat(byTitle.get("COURSE_VERSION:4999").scopeLabel()).isEqualTo("课程版本 · 4999");

        assertThat(page.options().classes()).extracting(option -> option.id()).contains("1001", "1002");
        assertThat(page.options().courses()).extracting(option -> option.id()).contains("4001", "4002", "4999");
        assertThat(page.options().batches()).extracting(option -> option.id()).containsExactly("9001", "9002");
    }

    @Test
    void sortsByLatestUpdateAndPaginates() {
        long older = issueAt("CLASS", "1001", TeachingIssueStatus.ASSIGNED, BASE.minusHours(2));
        long newer = issueAt("CLASS", "1001", TeachingIssueStatus.ASSIGNED, BASE);
        long middle = issueAt("CLASS", "1001", TeachingIssueStatus.EVIDENCE_SUBMITTED, BASE.minusHours(1));

        ImprovementPageView page1 = service().page(VIEWER, null, null, null, 1, 2);
        assertThat(page1.total()).isEqualTo(3);
        assertThat(page1.items()).extracting(ImprovementTaskView::id).containsExactly(newer, middle);

        ImprovementPageView page2 = service().page(VIEWER, null, null, null, 2, 2);
        assertThat(page2.items()).extracting(ImprovementTaskView::id).containsExactly(older);

        assertThatThrownBy(() -> service().page(VIEWER, null, null, null, 0, 10))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
        assertThatThrownBy(() -> service().page(VIEWER, null, null, null, 1, 101))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("pageSize");
    }

    @Test
    void batchFilterWorksWhenBatchClassNameFallsBackToClassId() {
        batches.summaries = List.of(new BatchSummary("9101", "兜底批次", null, "1001", "Web 全栈 A",
                LocalDateTime.of(2026, 12, 28, 23, 59).atOffset(java.time.ZoneOffset.ofHours(8)), 1, false));
        long classIssue = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);

        ImprovementPageView page = service().page(VIEWER, null, null, "9101", 1, 10);

        assertThat(page.items()).extracting(ImprovementTaskView::id).containsExactly(classIssue);
    }

    @Test
    void studentCannotReadImprovementTodos() {
        issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);

        assertThatThrownBy(() -> service().page(STUDENT, null, null, null, 1, 10))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(api.getCode()).isEqualTo("ROLE_NOT_ALLOWED");
                });
    }

    @Test
    void teacherOnlySeesIssuesOptionsAndBatchesWithinClassScope() {
        long mine = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long otherClass = issue("CLASS", "1002", "2002", TeachingIssueStatus.ASSIGNED, null);
        long otherCourse = issue("COURSE_VERSION", "4002", "2002", TeachingIssueStatus.ASSIGNED, null);
        ImprovementTodoService teacherService =
                service(batches, accessService(accountId -> List.of(1001L)));

        ImprovementPageView page = teacherService.page(TEACHER, null, null, null, 1, 10);

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).extracting(ImprovementTaskView::id).containsExactly(mine);
        assertThat(page.items()).extracting(ImprovementTaskView::id).doesNotContain(otherClass, otherCourse);
        assertThat(page.options().classes()).extracting(option -> option.id()).containsExactly("1001");
        assertThat(page.options().courses()).extracting(option -> option.id()).containsExactly("4001");
        assertThat(page.options().batches()).extracting(option -> option.id()).containsExactly("9001");

        ImprovementPageView outOfScope = teacherService.page(TEACHER, "1002", null, null, 1, 10);
        assertThat(outOfScope.total()).isZero();
        ImprovementPageView outOfScopeBatch = teacherService.page(TEACHER, null, null, "9002", 1, 10);
        assertThat(outOfScopeBatch.total()).isZero();
        ImprovementPageView outOfScopeCourse = teacherService.page(TEACHER, null, "4002", null, 1, 10);
        assertThat(outOfScopeCourse.total()).isZero();
    }

    @Test
    void adminSeesAllClassesAndBatches() {
        long classIssue = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long otherClass = issue("CLASS", "1002", "2002", TeachingIssueStatus.ASSIGNED, null);

        ImprovementPageView page = service().page(VIEWER, null, null, null, 1, 10);

        assertThat(page.items()).extracting(ImprovementTaskView::id)
                .containsExactlyInAnyOrder(classIssue, otherClass);
        assertThat(page.options().classes()).extracting(option -> option.id()).contains("1001", "1002");
        assertThat(page.options().batches()).extracting(option -> option.id()).contains("9001", "9002");
    }

    @Test
    void adminDegradesToClassAndCourseFiltersWhenBatchPortOnlyAllowsTeacher() {
        // 真实批次适配器（乙侧仅教师）对 ADMIN 返回 403 ROLE_NOT_ALLOWED：不阻断 A16，降级为班级/课程筛选
        batches.adminFailure = new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "仅教师可执行该操作");
        long classIssue = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long courseIssue = issue("COURSE_VERSION", "4002", "2002", TeachingIssueStatus.ASSIGNED, null);

        ImprovementPageView page = service().page(VIEWER, null, null, null, 1, 10);

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).extracting(ImprovementTaskView::id)
                .containsExactlyInAnyOrder(classIssue, courseIssue);
        assertThat(page.options().batches()).isEmpty();
        assertThat(page.options().classes()).extracting(option -> option.id()).contains("1001", "1002");
        assertThat(page.options().courses()).extracting(option -> option.id()).contains("4001", "4002");

        ImprovementPageView byClass = service().page(VIEWER, "1001", null, null, 1, 10);
        assertThat(byClass.items()).extracting(ImprovementTaskView::id).containsExactly(classIssue);
        ImprovementPageView byBatch = service().page(VIEWER, null, null, "9001", 1, 10);
        assertThat(byBatch.total()).isZero();
    }

    @Test
    void batchClassIdIsPreferredOverClassNameWhenBothPresent() {
        // 两个班同名「软件1班」时，真实批次 classId=1002 应归属 1002 而非按名称取第一个 1001
        batches.summaries = List.of(new BatchSummary("9201", "同名班批次", "1002", "软件1班", "Web 全栈 B",
                LocalDateTime.of(2026, 12, 28, 23, 59).atOffset(java.time.ZoneOffset.ofHours(8)), 1, false));
        long firstClass = issue("CLASS", "1001", "2001", TeachingIssueStatus.ASSIGNED, null);
        long secondClass = issue("CLASS", "1002", "2002", TeachingIssueStatus.ASSIGNED, null);

        ImprovementPageView page = service().page(VIEWER, null, null, "9201", 1, 10);

        assertThat(page.items()).extracting(ImprovementTaskView::id).containsExactly(secondClass);
        assertThat(page.items()).extracting(ImprovementTaskView::id).doesNotContain(firstClass);
    }

    private long issue(String scopeType, String scopeRef, String teacherId,
                       TeachingIssueStatus status, String closeType) {
        return issueAt(scopeType, scopeRef, status, BASE, teacherId, closeType);
    }

    private long issueAt(String scopeType, String scopeRef, TeachingIssueStatus status, LocalDateTime updatedAt) {
        return issueAt(scopeType, scopeRef, status, updatedAt, "2001", null);
    }

    private long issueAt(String scopeType, String scopeRef, TeachingIssueStatus status, LocalDateTime updatedAt,
                         String teacherId, String closeType) {
        TeachingIssue base = TeachingIssue.assigned(
                scopeType, scopeRef, "问题标题", "问题说明", "LESSON_PREP", "BP-20261225-001",
                teacherId, "补充确认版教案", "1", updatedAt.minusDays(1));
        TeachingIssue saved = switch (status) {
            case ASSIGNED -> base;
            case EVIDENCE_SUBMITTED -> base.withEvidenceSubmitted(updatedAt);
            case CLOSED -> base.withClosed(closeType == null ? "IMPROVED" : closeType, "办结说明", "1", updatedAt);
        };
        TeachingIssue withUpdatedAt = new TeachingIssue(
                null, saved.scopeType(), saved.scopeRef(), saved.title(), saved.description(), saved.recordType(),
                saved.recordRef(), saved.teacherId(), saved.requirement(), saved.status(), saved.createdBy(),
                saved.followUpReason(), saved.closedBy(), saved.closedAt(), saved.closeType(), saved.closeNote(),
                saved.createdAt(), updatedAt);
        return issues.add(withUpdatedAt);
    }

    private static final class FakeIssueRepository implements TeachingIssueRepository {

        private final Map<Long, TeachingIssue> store = new LinkedHashMap<>();
        private long seq = 0;

        long add(TeachingIssue issue) {
            long id = ++seq;
            store.put(id, new TeachingIssue(id, issue.scopeType(), issue.scopeRef(), issue.title(),
                    issue.description(), issue.recordType(), issue.recordRef(), issue.teacherId(),
                    issue.requirement(), issue.status(), issue.createdBy(), issue.followUpReason(),
                    issue.closedBy(), issue.closedAt(), issue.closeType(), issue.closeNote(),
                    issue.createdAt(), issue.updatedAt()));
            return id;
        }

        @Override
        public TeachingIssue saveIssue(TeachingIssue issue) {
            long id = add(issue);
            return store.get(id);
        }

        @Override
        public TeachingIssue updateIssue(TeachingIssue issue) {
            store.put(issue.id(), issue);
            return issue;
        }

        @Override
        public Optional<TeachingIssue> findIssueById(long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<TeachingIssue> findAllIssues() {
            return new ArrayList<>(store.values()).stream()
                    .sorted(Comparator.comparing(TeachingIssue::id).reversed())
                    .toList();
        }

        @Override
        public TeachingEvidence saveEvidence(TeachingEvidence evidence) {
            throw new UnsupportedOperationException();
        }

        @Override
        public TeachingEvidence updateEvidence(TeachingEvidence evidence) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<TeachingEvidence> findEvidenceList(long issueId) {
            return List.of();
        }
    }

    private static final class FakeBatchPort implements BatchRecordQueryPort {

        private List<BatchSummary> summaries;

        FakeBatchPort(List<BatchSummary> summaries) {
            this.summaries = summaries;
        }

        private ApiException adminFailure;

        @Override
        public List<BatchSummary> listBatches() {
            return summaries;
        }

        @Override
        public List<BatchSummary> listBatches(PlatformUserPrincipal principal) {
            if (adminFailure != null && principal != null && principal.getRoleCodes().contains("ADMIN")) {
                throw adminFailure;
            }
            return summaries;
        }

        @Override
        public Optional<BatchRecord> findBatch(String batchId) {
            return Optional.empty();
        }
    }
}
