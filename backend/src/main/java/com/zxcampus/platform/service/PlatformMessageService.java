package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.MessageCreateRequest;
import com.zxcampus.platform.dto.MessageView;
import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.entity.PlatformMessageEntity;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.mapper.PlatformMessageMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformIds;
import com.zxcampus.platform.support.PlatformTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 丁04（D3）：消息/待办；eventKey 去重，已读不等于办结，actionPath 为深链。 */
@Service
public class PlatformMessageService {

    private final PlatformMessageMapper messageMapper;
    private final PlatformAccountMapper accountMapper;
    private final PlatformAccessService accessService;

    public PlatformMessageService(
            PlatformMessageMapper messageMapper,
            PlatformAccountMapper accountMapper,
            PlatformAccessService accessService) {
        this.messageMapper = messageMapper;
        this.accountMapper = accountMapper;
        this.accessService = accessService;
    }

    @Transactional
    public MessageView create(PlatformUserPrincipal principal, MessageCreateRequest request) {
        accessService.requireAdmin(principal);
        Long recipientId = PlatformIds.parse(request.recipientAccountId(), "recipientAccountId");
        PlatformAccount account = accountMapper.findById(recipientId);
        if (account == null || !"ACTIVE".equals(account.getStatus())) {
            throw ApiException.notFound("ACCOUNT_NOT_FOUND", "未找到有效接收账号");
        }
        String eventKey = trimTo(request.eventKey(), 128, "eventKey 不能为空");
        PlatformMessageEntity existing = messageMapper.selectOne(Wrappers.lambdaQuery(PlatformMessageEntity.class)
                .eq(PlatformMessageEntity::getRecipientAccountId, recipientId)
                .eq(PlatformMessageEntity::getEventKey, eventKey));
        if (existing != null) {
            return toView(existing);
        }
        PlatformMessageEntity entity = new PlatformMessageEntity();
        entity.setRecipientAccountId(recipientId);
        entity.setEventKey(eventKey);
        entity.setTitle(trimTo(request.title(), 255, "标题不能为空"));
        entity.setContent(trimTo(request.content(), 1024, null));
        entity.setSourceType(trimTo(request.sourceType(), 32, null));
        entity.setSourceId(trimTo(request.sourceId(), 64, null));
        entity.setActionPath(trimTo(request.actionPath(), 255, null));
        entity.setCreatedAt(PlatformTime.nowUtc());
        messageMapper.insert(entity);
        return toView(entity);
    }

    public List<MessageView> list(PlatformUserPrincipal principal, String filter, Integer limit) {
        int size = limit == null ? 100 : Math.max(1, Math.min(limit, 200));
        var query = Wrappers.lambdaQuery(PlatformMessageEntity.class)
                .eq(PlatformMessageEntity::getRecipientAccountId, principal.getAccountId());
        if ("unread".equalsIgnoreCase(filter)) {
            query.isNull(PlatformMessageEntity::getReadAt);
        } else if ("todo".equalsIgnoreCase(filter)) {
            query.isNull(PlatformMessageEntity::getCompletedAt);
        }
        query.orderByDesc(PlatformMessageEntity::getCreatedAt)
                .orderByDesc(PlatformMessageEntity::getId)
                .last("LIMIT " + size);
        return messageMapper.selectList(query).stream().map(PlatformMessageService::toView).toList();
    }

    @Transactional
    public MessageView markRead(PlatformUserPrincipal principal, String messageIdText) {
        PlatformMessageEntity entity = requireOwnMessage(principal, messageIdText);
        if (entity.getReadAt() == null) {
            entity.setReadAt(PlatformTime.nowUtc());
            messageMapper.updateById(entity);
        }
        return toView(entity);
    }

    @Transactional
    public MessageView complete(PlatformUserPrincipal principal, String messageIdText) {
        PlatformMessageEntity entity = requireOwnMessage(principal, messageIdText);
        if (entity.getCompletedAt() == null) {
            entity.setCompletedAt(PlatformTime.nowUtc());
            if (entity.getReadAt() == null) {
                entity.setReadAt(PlatformTime.nowUtc());
            }
            messageMapper.updateById(entity);
        }
        return toView(entity);
    }

    private PlatformMessageEntity requireOwnMessage(PlatformUserPrincipal principal, String messageIdText) {
        Long id = PlatformIds.parse(messageIdText, "messageId");
        PlatformMessageEntity entity = messageMapper.selectById(id);
        if (entity == null || !principal.getAccountId().equals(entity.getRecipientAccountId())) {
            throw ApiException.notFound("MESSAGE_NOT_FOUND", "未找到该消息或无权访问");
        }
        return entity;
    }

    private static String trimTo(String value, int max, String requiredMessage) {
        if (value == null || value.isBlank()) {
            if (requiredMessage != null) {
                throw ApiException.badRequest("VALIDATION_ERROR", requiredMessage);
            }
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    public static MessageView toView(PlatformMessageEntity entity) {
        return new MessageView(
                String.valueOf(entity.getId()),
                String.valueOf(entity.getRecipientAccountId()),
                entity.getEventKey(),
                entity.getTitle(),
                entity.getContent(),
                entity.getSourceType(),
                entity.getSourceId(),
                entity.getActionPath(),
                entity.getReadAt() == null ? null : PlatformTime.toView(entity.getReadAt()),
                entity.getCompletedAt() == null ? null : PlatformTime.toView(entity.getCompletedAt()),
                entity.getCreatedAt() == null ? null : PlatformTime.toView(entity.getCreatedAt()));
    }
}
