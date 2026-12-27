package com.zxcampus.teaching.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.service.LearningAssistanceService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.LearningAssistAskRequest;
import com.zxcampus.teaching.dto.LearningAssistRecordView;
import com.zxcampus.teaching.entity.JobMaterialEntity;
import com.zxcampus.teaching.entity.JobPositionEntity;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙07 · 3.16 学习与求职辅助业务入口（A13/S09/I12/I02）。
 * 业务页面归乙；答疑、模拟面试、简历辅助的实际服务结果由丙07 提供，
 * 这里只做本人材料校验、口径提示与结果透出，不改写丙07 返回的依据/缺口与模拟标注。
 */
@Service
public class TeachingLearningAssistService {

    public static final String TYPE_QA = "QA";
    public static final String TYPE_INTERVIEW = "INTERVIEW";
    public static final String TYPE_RESUME = "RESUME";

    private static final Set<String> TYPES = Set.of(TYPE_QA, TYPE_INTERVIEW, TYPE_RESUME);

    private final JobMaterialService jobMaterialService;
    private final JobPositionService jobPositionService;
    private final LearningAssistanceService learningAssistanceService;
    private final TeachingAccess access;

    public TeachingLearningAssistService(
            JobMaterialService jobMaterialService,
            JobPositionService jobPositionService,
            LearningAssistanceService learningAssistanceService,
            TeachingAccess access) {
        this.jobMaterialService = jobMaterialService;
        this.jobPositionService = jobPositionService;
        this.learningAssistanceService = learningAssistanceService;
        this.access = access;
    }

    /** 学习答疑：必须填写问题，仅使用本人已选材料。 */
    @Transactional
    public LearningAssistRecordView qa(PlatformUserPrincipal principal, LearningAssistAskRequest request) {
        return ask(TYPE_QA, principal, request);
    }

    /** 模拟面试：需选择平台岗位或填写岗位要求。 */
    @Transactional
    public LearningAssistRecordView interview(PlatformUserPrincipal principal, LearningAssistAskRequest request) {
        return ask(TYPE_INTERVIEW, principal, request);
    }

    /** 简历辅助：仅使用本人已选材料，不虚构经历。 */
    @Transactional
    public LearningAssistRecordView resume(PlatformUserPrincipal principal, LearningAssistAskRequest request) {
        return ask(TYPE_RESUME, principal, request);
    }

    /** 本人这三类辅助服务的历史结果（只返回本人）。 */
    @Transactional(readOnly = true)
    public List<LearningAssistRecordView> records(PlatformUserPrincipal principal, String serviceTypeText) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        String type = normalizeType(serviceTypeText);
        return learningAssistanceService
                .listRecords(String.valueOf(me.studentId()), String.valueOf(me.studentId())).stream()
                .filter(result -> TYPES.contains(result.serviceType()))
                .filter(result -> type == null || type.equals(result.serviceType()))
                .map(this::toView)
                .toList();
    }

    private LearningAssistRecordView ask(
            String serviceType, PlatformUserPrincipal principal, LearningAssistAskRequest request) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        List<JobMaterialEntity> selected =
                jobMaterialService.requireSelectedMaterials(me.studentId(), request.materialIds());
        String inputText = TeachingIds.blankToNull(request.inputText());
        if (TYPE_QA.equals(serviceType) && inputText == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "答疑问题不能为空");
        }
        Long positionId = TeachingIds.parseOptional(request.positionId(), "positionId");
        String jobRequirement = TeachingIds.blankToNull(request.jobRequirement());
        JobPositionEntity position =
                positionId == null ? null : jobPositionService.requireEnabled(String.valueOf(positionId));
        if (TYPE_INTERVIEW.equals(serviceType) && position == null && jobRequirement == null) {
            throw ApiException.badRequest("JOB_REQUIREMENT_MISSING",
                    "请选择平台岗位或填写岗位要求后再发起模拟面试");
        }
        List<String> labels = selected.stream().map(JobMaterialEntity::getLabel).toList();
        LearningAssistRequest assistRequest = new LearningAssistRequest(
                String.valueOf(me.studentId()), String.valueOf(me.studentId()),
                position == null ? null : String.valueOf(position.getId()),
                jobRequirement, labels, inputText);
        LearningAssistResultView result = switch (serviceType) {
            case TYPE_QA -> learningAssistanceService.qa(assistRequest);
            case TYPE_INTERVIEW -> learningAssistanceService.interview(assistRequest);
            default -> learningAssistanceService.resume(assistRequest);
        };
        return toView(result);
    }

    private LearningAssistRecordView toView(LearningAssistResultView result) {
        JobPositionEntity position = result.positionRef() == null
                ? null
                : jobPositionService.findById(result.positionRef()).orElse(null);
        return new LearningAssistRecordView(
                String.valueOf(result.id()),
                result.serviceType(),
                result.positionRef(),
                position == null ? null : position.getTitle(),
                position == null ? null : position.getSource(),
                result.jobRequirement(),
                result.selectedMaterials(),
                result.resultText(),
                result.evidenceBasis(),
                result.evidenceGaps(),
                result.simulated(),
                TeachingTime.toView(result.createdAt()));
    }

    private static String normalizeType(String serviceTypeText) {
        String type = TeachingIds.blankToNull(serviceTypeText);
        if (type == null) {
            return null;
        }
        String normalized = type.toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "serviceType 必须为 QA / INTERVIEW / RESUME");
        }
        return normalized;
    }
}
