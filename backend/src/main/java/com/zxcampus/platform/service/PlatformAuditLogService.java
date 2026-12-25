package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.TraceIdFilter;
import com.zxcampus.platform.dto.AuditLogView;
import com.zxcampus.platform.entity.PlatformAuditLogEntity;
import com.zxcampus.platform.mapper.PlatformAuditLogMapper;
import com.zxcampus.platform.support.PlatformTime;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 登录/操作审计：只记录行为摘要，不记录密码、会话令牌或文件内容。 */
@Service
public class PlatformAuditLogService {

    private final PlatformAuditLogMapper auditLogMapper;

    public PlatformAuditLogService(PlatformAuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    /** 独立事务提交审计：业务事务随后抛异常回滚时，DENIED 等拒绝类审计行仍保留。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            Long actorAccountId,
            String actorUsername,
            String action,
            String targetType,
            String targetId,
            String result,
            String detail) {
        PlatformAuditLogEntity entity = new PlatformAuditLogEntity();
        entity.setActorAccountId(actorAccountId);
        entity.setActorUsername(trimTo(actorUsername, 64));
        entity.setAction(trimTo(action, 64));
        entity.setTargetType(trimTo(targetType, 32));
        entity.setTargetId(trimTo(targetId, 64));
        entity.setResult(trimTo(result, 16));
        entity.setDetail(trimTo(detail, 512));
        entity.setTraceId(trimTo(MDC.get(TraceIdFilter.MDC_KEY), 64));
        entity.setCreatedAt(PlatformTime.nowUtc());
        auditLogMapper.insert(entity);
    }

    /** 仅管理员可调用的审计查询；默认最近 100 条，最多 200 条。 */
    public List<AuditLogView> list(
            String action,
            String result,
            String targetType,
            String targetId,
            String actorUsername,
            Integer limit) {
        int size = limit == null ? 100 : Math.max(1, Math.min(limit, 200));
        LambdaQueryWrapper<PlatformAuditLogEntity> query = Wrappers.lambdaQuery();
        if (hasText(action)) {
            query.eq(PlatformAuditLogEntity::getAction, action.trim());
        }
        if (hasText(result)) {
            query.eq(PlatformAuditLogEntity::getResult, result.trim());
        }
        if (hasText(targetType)) {
            query.eq(PlatformAuditLogEntity::getTargetType, targetType.trim());
        }
        if (hasText(targetId)) {
            query.eq(PlatformAuditLogEntity::getTargetId, targetId.trim());
        }
        if (hasText(actorUsername)) {
            query.eq(PlatformAuditLogEntity::getActorUsername, actorUsername.trim());
        }
        query.orderByDesc(PlatformAuditLogEntity::getCreatedAt)
                .orderByDesc(PlatformAuditLogEntity::getId)
                .last("LIMIT " + size);
        return auditLogMapper.selectList(query).stream().map(PlatformAuditLogService::toView).toList();
    }

    public static AuditLogView toView(PlatformAuditLogEntity entity) {
        return new AuditLogView(
                String.valueOf(entity.getId()),
                entity.getActorAccountId() == null ? null : String.valueOf(entity.getActorAccountId()),
                entity.getActorUsername(),
                entity.getAction(),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getResult(),
                entity.getDetail(),
                entity.getTraceId(),
                offset(entity.getCreatedAt()));
    }

    private static java.time.OffsetDateTime offset(LocalDateTime value) {
        return value == null ? null : PlatformTime.toView(value);
    }

    private static String trimTo(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
