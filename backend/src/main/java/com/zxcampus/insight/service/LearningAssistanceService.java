package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.JobPosition;
import com.zxcampus.insight.port.JobPositionQueryPort;
import com.zxcampus.insight.port.LearningAssistRecord;
import com.zxcampus.insight.port.LearningAssistRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习与求职辅助服务（丙07 · 3.16 · I12、I02）。
 * 业务页面由乙模块负责；这里只返回服务结果，仅使用学生本次选定的材料，
 * 列明依据与欠缺的证据，未提供的经历不写成事实；结果只返回本人。
 */
@Service
public class LearningAssistanceService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");
    private static final String DEFAULT_VERSION = "v1.0";

    private final LearningAssistRepository repository;
    private final JobPositionQueryPort jobPositionQueryPort;
    private final AiCapabilityPort capabilityPort;
    private final Clock clock;

    @Autowired
    public LearningAssistanceService(LearningAssistRepository repository, JobPositionQueryPort jobPositionQueryPort,
                                     AiCapabilityPort capabilityPort) {
        this(repository, jobPositionQueryPort, capabilityPort, Clock.system(CST));
    }

    LearningAssistanceService(LearningAssistRepository repository, JobPositionQueryPort jobPositionQueryPort,
                              AiCapabilityPort capabilityPort, Clock clock) {
        this.repository = repository;
        this.jobPositionQueryPort = jobPositionQueryPort;
        this.capabilityPort = capabilityPort;
        this.clock = clock;
    }

    @Transactional
    public LearningAssistResultView qa(LearningAssistRequest request) {
        return assist("QA", "LEARNING_QA", request);
    }

    @Transactional
    public LearningAssistResultView interview(LearningAssistRequest request) {
        return assist("INTERVIEW", "MOCK_INTERVIEW", request);
    }

    @Transactional
    public LearningAssistResultView resume(LearningAssistRequest request) {
        return assist("RESUME", "RESUME_ASSIST", request);
    }

    @Transactional
    public LearningAssistResultView jobMatch(LearningAssistRequest request) {
        return assist("JOB_MATCH", "JOB_MATCH", request);
    }

    @Transactional(readOnly = true)
    public List<LearningAssistResultView> listRecords(String studentId, String viewerId) {
        String owner = requireOwner(studentId, viewerId);
        return repository.findByStudent(owner).stream().map(LearningAssistResultView::from).toList();
    }

    @Transactional(readOnly = true)
    public LearningAssistResultView detailRecord(long id, String viewerId) {
        LearningAssistRecord record = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("LEARNING_ASSIST_NOT_FOUND", "辅助服务记录不存在"));
        String viewer = requireText(viewerId, "viewerId");
        if (!record.studentId().equals(viewer)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "LEARNING_ASSIST_NOT_OWNER", "结果只返回本人");
        }
        return LearningAssistResultView.from(record);
    }

    private LearningAssistResultView assist(String serviceType, String capabilityCode, LearningAssistRequest request) {
        String studentId = requireOwner(request.studentId(), request.viewerId());
        String viewerId = request.viewerId().trim();
        List<String> materials = normalizeMaterials(request.selectedMaterials());
        if (materials.isEmpty()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "至少选择一项材料（仅使用选定材料）");
        }
        String inputText = trimToNull(request.inputText());
        String positionRef = trimToNull(request.positionRef());
        String jobRequirement = trimToNull(request.jobRequirement());
        if ("QA".equals(serviceType) && inputText == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "答疑问题不能为空");
        }
        String positionTitle = null;
        String positionSource = null;
        if (positionRef != null) {
            JobPosition position = jobPositionQueryPort.findById(positionRef)
                    .orElseThrow(() -> ApiException.badRequest("JOB_POSITION_NOT_FOUND", "平台岗位不存在：" + positionRef));
            positionTitle = position.title();
            positionSource = position.source();
            if (jobRequirement == null) {
                jobRequirement = position.skillRequirements();
            }
        }
        boolean needsRequirement = "INTERVIEW".equals(serviceType) || "JOB_MATCH".equals(serviceType);
        if (needsRequirement && jobRequirement == null) {
            throw ApiException.badRequest("JOB_REQUIREMENT_MISSING", "缺少岗位要求，请选择平台岗位或填写岗位要求");
        }
        String materialText = String.join(",", materials);
        StringBuilder payload = new StringBuilder()
                .append("服务：").append(serviceType)
                .append("；仅使用选定材料：").append(materialText);
        if (positionTitle != null) {
            payload.append("；岗位：").append(positionTitle).append("（来源：").append(positionSource).append("）");
        }
        if (jobRequirement != null) {
            payload.append("；岗位要求：").append(jobRequirement);
        }
        if (inputText != null) {
            payload.append("；输入：").append(inputText);
        }
        AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                "LEARNING_ASSIST", studentId + ":" + serviceType, capabilityCode, DEFAULT_VERSION,
                "materials:" + materialText, payload.toString()));
        if (!result.success()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "LEARNING_ASSIST_FAILED",
                    "辅助服务暂时不可用：" + failureText(result));
        }
        String basis = "仅使用本次选定材料：" + String.join("、", materials)
                + (positionTitle != null ? "；岗位：" + positionTitle + "（来源：" + positionSource + "）" : "");
        String gapsPrefix = result.simulated() ? "（模拟）" : "";
        String gaps = needsRequirement
                ? gapsPrefix + "与岗位要求相关但未在所选材料中找到佐证的经历不会写成事实；不引用同学作品或整班录屏。"
                : gapsPrefix + "未在所选材料中找到佐证的经历不会写成事实；不引用同学作品或整班录屏。";
        LearningAssistRecord saved = repository.save(new LearningAssistRecord(
                null, studentId, viewerId, serviceType, positionRef, jobRequirement, materialText,
                inputText, result.output(), basis, gaps, result.simulated(), now()));
        return LearningAssistResultView.from(saved);
    }

    private AiCapabilityResult invokeCapability(AiCapabilityRequest request) {
        try {
            AiCapabilityResult result = capabilityPort.invoke(request);
            if (result == null) {
                return AiCapabilityResult.failed(capabilityPort.simulated(), "EMPTY_RESULT", "能力服务未返回结果");
            }
            return result;
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return AiCapabilityResult.failed(capabilityPort.simulated(), "CAPABILITY_ERROR", "调用能力服务异常：" + detail);
        }
    }

    private static String requireOwner(String studentId, String viewerId) {
        String student = requireText(studentId, "studentId");
        String viewer = requireText(viewerId, "viewerId");
        if (!student.equals(viewer)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "LEARNING_ASSIST_NOT_OWNER", "结果只返回本人");
        }
        return student;
    }

    private static List<String> normalizeMaterials(List<String> selectedMaterials) {
        if (selectedMaterials == null) {
            return List.of();
        }
        Set<String> distinct = new LinkedHashSet<>();
        for (String material : selectedMaterials) {
            String trimmed = trimToNull(material);
            if (trimmed != null) {
                distinct.add(trimmed);
            }
        }
        return new ArrayList<>(distinct);
    }

    private static String failureText(AiCapabilityResult result) {
        String code = result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode();
        String message = result.errorMessage() == null ? "能力调用失败" : result.errorMessage();
        return code + "：" + message;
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

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
