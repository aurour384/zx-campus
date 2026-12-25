package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.ParameterHistoryView;
import com.zxcampus.platform.dto.ParameterRestoreRequest;
import com.zxcampus.platform.dto.ParameterUpdateRequest;
import com.zxcampus.platform.dto.ParameterView;
import com.zxcampus.platform.entity.PlatformParameterEntity;
import com.zxcampus.platform.entity.PlatformParameterHistoryEntity;
import com.zxcampus.platform.mapper.PlatformParameterHistoryMapper;
import com.zxcampus.platform.mapper.PlatformParameterMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 丁03（D3）：带版本的参数管理；过期 expectedVersion 拒绝，恢复历史值也产生新版本。 */
@Service
public class PlatformParameterService {

    private static final Logger log = LoggerFactory.getLogger(PlatformParameterService.class);

    private final PlatformParameterMapper parameterMapper;
    private final PlatformParameterHistoryMapper historyMapper;
    private final PlatformAccessService accessService;
    private final PlatformAuditLogService auditLogService;

    public PlatformParameterService(
            PlatformParameterMapper parameterMapper,
            PlatformParameterHistoryMapper historyMapper,
            PlatformAccessService accessService,
            PlatformAuditLogService auditLogService) {
        this.parameterMapper = parameterMapper;
        this.historyMapper = historyMapper;
        this.accessService = accessService;
        this.auditLogService = auditLogService;
    }

    public List<ParameterView> list(PlatformUserPrincipal principal) {
        accessService.requireAdmin(principal);
        return parameterMapper.selectList(Wrappers.lambdaQuery(PlatformParameterEntity.class)
                        .orderByAsc(PlatformParameterEntity::getParamKey))
                .stream().map(PlatformParameterService::toView).toList();
    }

    public List<ParameterHistoryView> history(PlatformUserPrincipal principal, String key) {
        accessService.requireAdmin(principal);
        PlatformParameterEntity parameter = requireParameter(key);
        return historyMapper.selectList(Wrappers.lambdaQuery(PlatformParameterHistoryEntity.class)
                        .eq(PlatformParameterHistoryEntity::getParameterId, parameter.getId())
                        .orderByDesc(PlatformParameterHistoryEntity::getVersion))
                .stream().map(history -> toHistoryView(parameter, history)).toList();
    }

    @Transactional
    public ParameterView update(PlatformUserPrincipal principal, String key, ParameterUpdateRequest request) {
        accessService.requireAdmin(principal);
        PlatformParameterEntity parameter = requireParameter(key);
        requireExpectedVersion(parameter, request.expectedVersion());
        String value = validateValue(parameter, request.value());
        applyVersion(principal, parameter, value, request.note(), "PARAMETER_UPDATE");
        return toView(parameter);
    }

    @Transactional
    public ParameterView restore(PlatformUserPrincipal principal, String key, ParameterRestoreRequest request) {
        accessService.requireAdmin(principal);
        PlatformParameterEntity parameter = requireParameter(key);
        requireExpectedVersion(parameter, request.expectedVersion());
        PlatformParameterHistoryEntity history = historyMapper.selectOne(
                Wrappers.lambdaQuery(PlatformParameterHistoryEntity.class)
                        .eq(PlatformParameterHistoryEntity::getParameterId, parameter.getId())
                        .eq(PlatformParameterHistoryEntity::getVersion, request.historyVersion()));
        if (history == null) {
            throw ApiException.notFound("PARAMETER_HISTORY_NOT_FOUND", "未找到该历史版本");
        }
        String value = validateValue(parameter, history.getValue());
        String note = request.note() == null || request.note().isBlank()
                ? "恢复历史版本 v" + history.getVersion()
                : request.note().trim();
        applyVersion(principal, parameter, value, note, "PARAMETER_RESTORE");
        return toView(parameter);
    }

    private void applyVersion(
            PlatformUserPrincipal principal,
            PlatformParameterEntity parameter,
            String value,
            String note,
            String action) {
        String oldValue = parameter.getValue();
        int nextVersion = (parameter.getVersion() == null ? 0 : parameter.getVersion()) + 1;
        parameter.setValue(value);
        parameter.setVersion(nextVersion);
        parameter.setUpdatedBy(principal.getAccountId());
        parameter.setUpdatedAt(PlatformTime.nowUtc());
        parameterMapper.updateById(parameter);
        PlatformParameterHistoryEntity history = new PlatformParameterHistoryEntity();
        history.setParameterId(parameter.getId());
        history.setVersion(nextVersion);
        history.setValue(value);
        history.setUpdatedBy(principal.getAccountId());
        history.setChangedAt(PlatformTime.nowUtc());
        history.setChangeNote(note);
        historyMapper.insert(history);
        audit(principal, action, parameter.getParamKey(),
                "v" + (nextVersion - 1) + "=" + oldValue + " -> v" + nextVersion + "=" + value);
    }

    private PlatformParameterEntity requireParameter(String key) {
        String normalized = key == null ? "" : key.trim();
        PlatformParameterEntity parameter = parameterMapper.selectOne(Wrappers.lambdaQuery(PlatformParameterEntity.class)
                .eq(PlatformParameterEntity::getParamKey, normalized));
        if (parameter == null) {
            throw ApiException.notFound("PARAMETER_NOT_FOUND", "未找到系统参数");
        }
        return parameter;
    }

    private static void requireExpectedVersion(PlatformParameterEntity parameter, Integer expectedVersion) {
        if (expectedVersion == null || !expectedVersion.equals(parameter.getVersion())) {
            throw new ApiException(HttpStatus.CONFLICT, "PARAMETER_VERSION_STALE", "参数版本已变化，请刷新后再保存");
        }
    }

    private static String validateValue(PlatformParameterEntity parameter, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw ApiException.badRequest("INVALID_PARAMETER_VALUE", "参数值不能为空");
        }
        String value = rawValue.trim();
        String valueType = parameter.getValueType() == null ? "STRING" : parameter.getValueType().toUpperCase(Locale.ROOT);
        if ("INT".equals(valueType)) {
            final int parsed;
            try {
                parsed = Integer.parseInt(value);
            } catch (NumberFormatException ex) {
                throw ApiException.badRequest("INVALID_PARAMETER_VALUE", "参数必须为整数");
            }
            if (parameter.getParamKey().endsWith("_mb") && (parsed < 1 || parsed > 10240)) {
                throw ApiException.badRequest("INVALID_PARAMETER_VALUE", "文件上限必须在 1..10240 MB 之间");
            }
            if (parsed < 0) {
                throw ApiException.badRequest("INVALID_PARAMETER_VALUE", "参数不能为负数");
            }
        } else if ("BOOLEAN".equals(valueType) && !Set.of("true", "false").contains(value.toLowerCase(Locale.ROOT))) {
            throw ApiException.badRequest("INVALID_PARAMETER_VALUE", "参数必须为 true 或 false");
        }
        return value;
    }

    private void audit(PlatformUserPrincipal principal, String action, String key, String detail) {
        try {
            auditLogService.record(
                    principal == null ? null : principal.getAccountId(),
                    principal == null ? null : principal.getUsername(),
                    action,
                    "PARAMETER",
                    key,
                    "SUCCESS",
                    detail);
        } catch (RuntimeException ex) {
            log.warn("audit log write failed: action={}, key={}", action, key, ex);
        }
    }

    public static ParameterView toView(PlatformParameterEntity entity) {
        return new ParameterView(
                String.valueOf(entity.getId()),
                entity.getParamKey(),
                entity.getValue(),
                entity.getValueType(),
                entity.getDescription(),
                entity.getStatus(),
                entity.getVersion() == null ? 1 : entity.getVersion(),
                entity.getUpdatedBy() == null ? null : String.valueOf(entity.getUpdatedBy()),
                entity.getUpdatedAt() == null ? null : PlatformTime.toView(entity.getUpdatedAt()));
    }

    private static ParameterHistoryView toHistoryView(
            PlatformParameterEntity parameter, PlatformParameterHistoryEntity history) {
        return new ParameterHistoryView(
                String.valueOf(history.getId()),
                String.valueOf(parameter.getId()),
                parameter.getParamKey(),
                history.getVersion(),
                history.getValue(),
                history.getUpdatedBy() == null ? null : String.valueOf(history.getUpdatedBy()),
                history.getChangedAt() == null ? null : PlatformTime.toView(history.getChangedAt()),
                history.getChangeNote());
    }
}
