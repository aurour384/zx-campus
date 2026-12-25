package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.JobPositionRequest;
import com.zxcampus.teaching.dto.JobPositionView;
import com.zxcampus.teaching.entity.JobPositionEntity;
import com.zxcampus.teaching.mapper.JobPositionMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙07 · A13：平台招聘岗位维护。岗位由管理者维护，不依赖企业入驻；
 * 学生只能看到 ENABLED 岗位，撤下（DISABLED）后不再供新匹配。
 */
@Service
public class JobPositionService {

    private static final String STATUS_ENABLED = "ENABLED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final Set<String> STATUSES = Set.of(STATUS_ENABLED, STATUS_DISABLED);

    private final JobPositionMapper positionMapper;
    private final TeachingAccess access;

    public JobPositionService(JobPositionMapper positionMapper, TeachingAccess access) {
        this.positionMapper = positionMapper;
        this.access = access;
    }

    /** 管理员看到全部岗位（含已撤下），其他身份只看到可匹配岗位。 */
    public List<JobPositionView> list(PlatformUserPrincipal principal) {
        var query = Wrappers.lambdaQuery(JobPositionEntity.class)
                .orderByDesc(JobPositionEntity::getUpdatedAt);
        if (!access.isAdmin(principal)) {
            query.eq(JobPositionEntity::getStatus, STATUS_ENABLED);
        }
        return positionMapper.selectList(query).stream().map(JobPositionService::toView).toList();
    }

    @Transactional
    public JobPositionView create(PlatformUserPrincipal principal, JobPositionRequest request) {
        requireAdmin(principal);
        String status = normalizeStatus(request.status(), STATUS_ENABLED);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        JobPositionEntity entity = new JobPositionEntity();
        entity.setTitle(request.title().trim());
        entity.setSource(request.source().trim());
        entity.setDuties(request.duties().trim());
        entity.setSkillRequirements(request.skillRequirements().trim());
        entity.setStatus(status);
        entity.setCreatedBy(principal.getAccountId());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        positionMapper.insert(entity);
        return toView(entity);
    }

    @Transactional
    public JobPositionView update(
            PlatformUserPrincipal principal, String positionIdText, JobPositionRequest request) {
        requireAdmin(principal);
        JobPositionEntity entity = requirePosition(TeachingIds.parse(positionIdText, "positionId"));
        String status = normalizeStatus(request.status(), entity.getStatus());
        entity.setTitle(request.title().trim());
        entity.setSource(request.source().trim());
        entity.setDuties(request.duties().trim());
        entity.setSkillRequirements(request.skillRequirements().trim());
        entity.setStatus(status);
        entity.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        positionMapper.updateById(entity);
        return toView(entity);
    }

    /** 匹配只接受可匹配岗位；已撤下按冲突处理，提示重新选择。 */
    public JobPositionEntity requireEnabled(String positionIdText) {
        JobPositionEntity entity = requirePosition(TeachingIds.parse(positionIdText, "positionId"));
        if (!STATUS_ENABLED.equals(entity.getStatus())) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT,
                    "JOB_POSITION_UNAVAILABLE", "该岗位已撤下或不可匹配，请重新选择");
        }
        return entity;
    }

    /** 供历史结果展示使用：已撤下岗位仍可显示名称与来源。 */
    public Optional<JobPositionEntity> findById(String positionIdText) {
        if (positionIdText == null || positionIdText.isBlank()) {
            return Optional.empty();
        }
        Long positionId;
        try {
            positionId = Long.parseLong(positionIdText.trim());
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
        return Optional.ofNullable(positionMapper.selectById(positionId));
    }

    private void requireAdmin(PlatformUserPrincipal principal) {
        if (!access.isAdmin(principal)) {
            throw TeachingAccess.forbidden("ROLE_NOT_ALLOWED", "仅系统管理员可维护平台招聘岗位");
        }
    }

    private JobPositionEntity requirePosition(Long positionId) {
        JobPositionEntity entity = positionMapper.selectById(positionId);
        if (entity == null) {
            throw ApiException.notFound("JOB_POSITION_NOT_FOUND", "未找到该招聘岗位");
        }
        return entity;
    }

    private static String normalizeStatus(String value, String fallback) {
        String status = value == null || value.isBlank()
                ? fallback
                : value.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(status)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "status 只能为 ENABLED 或 DISABLED");
        }
        return status;
    }

    private static JobPositionView toView(JobPositionEntity entity) {
        return new JobPositionView(
                String.valueOf(entity.getId()), entity.getTitle(), entity.getSource(),
                entity.getDuties(), entity.getSkillRequirements(), entity.getStatus(),
                TeachingTime.toView(entity.getUpdatedAt()));
    }
}
