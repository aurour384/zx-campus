package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiSkillVersionView;
import com.zxcampus.insight.dto.AiSkillView;
import com.zxcampus.insight.dto.CreateAiSkillRequest;
import com.zxcampus.insight.dto.CreateAiSkillVersionRequest;
import com.zxcampus.insight.dto.TestAiSkillVersionRequest;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.AiSkill;
import com.zxcampus.insight.port.AiSkillRepository;
import com.zxcampus.insight.port.AiSkillStatus;
import com.zxcampus.insight.port.AiSkillVersion;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiSkillService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");

    private final AiSkillRepository repository;
    private final AiCapabilityPort capabilityPort;
    private final Clock clock;

    @Autowired
    public AiSkillService(AiSkillRepository repository, AiCapabilityPort capabilityPort) {
        this(repository, capabilityPort, Clock.system(CST));
    }

    AiSkillService(AiSkillRepository repository, AiCapabilityPort capabilityPort, Clock clock) {
        this.repository = repository;
        this.capabilityPort = capabilityPort;
        this.clock = clock;
    }

    @Transactional
    public AiSkillView createSkill(CreateAiSkillRequest request) {
        String agentCode = requireText(request.agentCode(), "agentCode");
        String agentName = requireText(request.agentName(), "agentName");
        String skillCode = requireText(request.skillCode(), "skillCode");
        String name = requireText(request.name(), "name");
        String purpose = requireText(request.purpose(), "purpose");
        if (repository.findSkillByCode(skillCode).isPresent()) {
            throw ApiException.badRequest("AI_SKILL_DUPLICATE", "技能编码已存在：" + skillCode);
        }
        LocalDateTime now = now();
        AiSkill saved = repository.saveSkill(new AiSkill(
                null, agentCode, agentName, skillCode, name, purpose,
                trimToNull(request.allowedMaterials()), trimToNull(request.returnTarget()), now, now));
        return summary(saved, List.of());
    }

    @Transactional(readOnly = true)
    public List<AiSkillView> listSkills() {
        return repository.findAllSkills().stream()
                .map(skill -> summary(skill, repository.findVersions(skill.id())))
                .toList();
    }

    @Transactional(readOnly = true)
    public AiSkillView detail(long skillId) {
        AiSkill skill = requireSkill(skillId);
        List<AiSkillVersionView> versions = repository.findVersions(skillId).stream()
                .map(AiSkillVersionView::from)
                .toList();
        return AiSkillView.detail(skill, versions);
    }

    @Transactional
    public AiSkillView createVersion(long skillId, CreateAiSkillVersionRequest request) {
        requireSkill(skillId);
        String version = requireText(request.version(), "version");
        if (repository.findVersion(skillId, version).isPresent()) {
            throw ApiException.badRequest("AI_SKILL_VERSION_DUPLICATE", "该技能已存在版本：" + version);
        }
        repository.saveVersion(AiSkillVersion.draft(skillId, version, trimToNull(request.configText()), now()));
        return detail(skillId);
    }

    @Transactional
    public AiSkillVersionView testVersion(long skillId, String version, TestAiSkillVersionRequest request) {
        AiSkill skill = requireSkill(skillId);
        String operator = requireText(request.operator(), "operator");
        String targetVersion = requireText(version, "version");
        AiSkillVersion target = repository.findVersion(skillId, targetVersion)
                .orElseThrow(() -> ApiException.notFound("AI_SKILL_VERSION_NOT_FOUND", "技能版本不存在"));
        if (target.status() == AiSkillStatus.PUBLISHED || target.status() == AiSkillStatus.DISABLED) {
            throw ApiException.badRequest("AI_SKILL_VERSION_FROZEN", "已发布或已停用的版本不能重新测试");
        }
        AiCapabilityResult result = invokeCapability(skill, target);
        LocalDateTime now = now();
        AiSkillVersion updated = result.success()
                ? target.withTestResult(AiSkillStatus.TEST_PASSED, result.output(), null, operator, result.simulated(), now)
                : target.withTestResult(AiSkillStatus.TEST_FAILED, null, failureReason(result), operator, result.simulated(), now);
        repository.updateVersion(updated);
        return AiSkillVersionView.from(updated);
    }

    private AiCapabilityResult invokeCapability(AiSkill skill, AiSkillVersion target) {
        try {
            AiCapabilityResult result = capabilityPort.invoke(new AiCapabilityRequest(
                    "SKILL_TEST", skill.skillCode() + "@" + target.version(),
                    skill.skillCode(), target.version(), "test-config", target.configText()));
            if (result == null) {
                return AiCapabilityResult.failed(capabilityPort.simulated(), "EMPTY_RESULT", "能力服务未返回结果");
            }
            return result;
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return AiCapabilityResult.failed(capabilityPort.simulated(), "CAPABILITY_ERROR", "调用能力服务异常：" + detail);
        }
    }

    private static String failureReason(AiCapabilityResult result) {
        String code = result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode();
        String message = result.errorMessage() == null ? "能力调用失败" : result.errorMessage();
        String reason = code + "：" + message;
        return reason.length() > 512 ? reason.substring(0, 512) : reason;
    }

    private AiSkill requireSkill(long skillId) {
        return repository.findSkillById(skillId)
                .orElseThrow(() -> ApiException.notFound("AI_SKILL_NOT_FOUND", "技能不存在"));
    }

    private AiSkillView summary(AiSkill skill, List<AiSkillVersion> versions) {
        String published = versions.stream()
                .filter(item -> item.status() == AiSkillStatus.PUBLISHED)
                .map(AiSkillVersion::version)
                .findFirst().orElse(null);
        AiSkillVersion latest = versions.isEmpty() ? null : versions.get(versions.size() - 1);
        return AiSkillView.summary(skill, published,
                latest == null ? null : latest.version(), latest == null ? null : latest.status().name());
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
