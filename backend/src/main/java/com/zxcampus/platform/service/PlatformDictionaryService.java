package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.DictionaryItemRequest;
import com.zxcampus.platform.dto.DictionaryItemUpdateRequest;
import com.zxcampus.platform.dto.DictionaryItemView;
import com.zxcampus.platform.dto.DictionaryTypeRequest;
import com.zxcampus.platform.dto.DictionaryTypeUpdateRequest;
import com.zxcampus.platform.dto.DictionaryTypeView;
import com.zxcampus.platform.entity.PlatformDictionaryItemEntity;
import com.zxcampus.platform.entity.PlatformDictionaryTypeEntity;
import com.zxcampus.platform.mapper.PlatformDictionaryItemMapper;
import com.zxcampus.platform.mapper.PlatformDictionaryTypeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformIds;
import com.zxcampus.platform.support.PlatformTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 丁03（D3）：字典类型与选项；类型编码、选项编码和存储值创建后不可改写。 */
@Service
public class PlatformDictionaryService {

    private static final Logger log = LoggerFactory.getLogger(PlatformDictionaryService.class);
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");

    private final PlatformDictionaryTypeMapper typeMapper;
    private final PlatformDictionaryItemMapper itemMapper;
    private final PlatformAccessService accessService;
    private final PlatformAuditLogService auditLogService;

    public PlatformDictionaryService(
            PlatformDictionaryTypeMapper typeMapper,
            PlatformDictionaryItemMapper itemMapper,
            PlatformAccessService accessService,
            PlatformAuditLogService auditLogService) {
        this.typeMapper = typeMapper;
        this.itemMapper = itemMapper;
        this.accessService = accessService;
        this.auditLogService = auditLogService;
    }

    public List<DictionaryTypeView> listTypes(PlatformUserPrincipal principal) {
        accessService.requireAdmin(principal);
        return typeMapper.selectList(Wrappers.lambdaQuery(PlatformDictionaryTypeEntity.class)
                        .orderByAsc(PlatformDictionaryTypeEntity::getSortOrder)
                        .orderByAsc(PlatformDictionaryTypeEntity::getId))
                .stream().map(PlatformDictionaryService::toView).toList();
    }

    public DictionaryTypeView createType(PlatformUserPrincipal principal, DictionaryTypeRequest request) {
        accessService.requireAdmin(principal);
        String code = normalize(request.code());
        requireUniqueTypeCode(code, null);
        PlatformDictionaryTypeEntity entity = new PlatformDictionaryTypeEntity();
        entity.setCode(code);
        entity.setName(requireText(request.name(), "类型名称不能为空"));
        entity.setStatus(normalizeStatus(request.status(), "ACTIVE"));
        entity.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        entity.setCreatedAt(PlatformTime.nowUtc());
        entity.setUpdatedAt(PlatformTime.nowUtc());
        typeMapper.insert(entity);
        audit(principal, "DICTIONARY_TYPE_CREATE", "DICTIONARY_TYPE", entity.getId(), "code=" + code);
        return toView(entity);
    }

    public DictionaryTypeView updateType(
            PlatformUserPrincipal principal, String typeIdText, DictionaryTypeUpdateRequest request) {
        accessService.requireAdmin(principal);
        PlatformDictionaryTypeEntity entity = requireType(typeIdText);
        entity.setName(requireText(request.name(), "类型名称不能为空"));
        entity.setStatus(normalizeStatus(request.status(), entity.getStatus()));
        if (request.sortOrder() != null) {
            entity.setSortOrder(request.sortOrder());
        }
        entity.setUpdatedAt(PlatformTime.nowUtc());
        typeMapper.updateById(entity);
        audit(principal, "DICTIONARY_TYPE_UPDATE", "DICTIONARY_TYPE", entity.getId(),
                "status=" + entity.getStatus() + ",sortOrder=" + entity.getSortOrder());
        return toView(entity);
    }

    public List<DictionaryItemView> listItems(PlatformUserPrincipal principal, String typeIdText, boolean activeOnly) {
        accessService.requireAdmin(principal);
        PlatformDictionaryTypeEntity type = requireType(typeIdText);
        var query = Wrappers.lambdaQuery(PlatformDictionaryItemEntity.class)
                .eq(PlatformDictionaryItemEntity::getTypeId, type.getId())
                .orderByAsc(PlatformDictionaryItemEntity::getSortOrder)
                .orderByAsc(PlatformDictionaryItemEntity::getId);
        if (activeOnly) {
            query.eq(PlatformDictionaryItemEntity::getStatus, "ACTIVE");
        }
        return itemMapper.selectList(query).stream().map(PlatformDictionaryService::toView).toList();
    }

    public DictionaryItemView createItem(
            PlatformUserPrincipal principal, String typeIdText, DictionaryItemRequest request) {
        accessService.requireAdmin(principal);
        PlatformDictionaryTypeEntity type = requireType(typeIdText);
        if (!"ACTIVE".equals(type.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "DICTIONARY_TYPE_DISABLED", "字典类型已停用，不能新增选项");
        }
        String code = normalize(request.code());
        String storageValue = requireText(request.storageValue(), "存储值不能为空");
        if (itemMapper.selectCount(Wrappers.lambdaQuery(PlatformDictionaryItemEntity.class)
                .eq(PlatformDictionaryItemEntity::getTypeId, type.getId())
                .eq(PlatformDictionaryItemEntity::getCode, code)) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "DICTIONARY_ITEM_CODE_EXISTS", "同类型选项编码已存在");
        }
        if (itemMapper.selectCount(Wrappers.lambdaQuery(PlatformDictionaryItemEntity.class)
                .eq(PlatformDictionaryItemEntity::getTypeId, type.getId())
                .eq(PlatformDictionaryItemEntity::getStorageValue, storageValue)) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "DICTIONARY_ITEM_VALUE_EXISTS", "同类型存储值已存在");
        }
        PlatformDictionaryItemEntity item = new PlatformDictionaryItemEntity();
        item.setTypeId(type.getId());
        item.setCode(code);
        item.setLabel(requireText(request.label(), "选项名称不能为空"));
        item.setStorageValue(storageValue);
        item.setStatus("ACTIVE");
        item.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        item.setCreatedAt(PlatformTime.nowUtc());
        item.setUpdatedAt(PlatformTime.nowUtc());
        itemMapper.insert(item);
        audit(principal, "DICTIONARY_ITEM_CREATE", "DICTIONARY_ITEM", item.getId(), "type=" + type.getCode());
        return toView(item);
    }

    public DictionaryItemView updateItem(
            PlatformUserPrincipal principal, String itemIdText, DictionaryItemUpdateRequest request) {
        accessService.requireAdmin(principal);
        Long itemId = PlatformIds.parse(itemIdText, "itemId");
        PlatformDictionaryItemEntity item = itemMapper.selectById(itemId);
        if (item == null) {
            throw ApiException.notFound("DICTIONARY_ITEM_NOT_FOUND", "未找到字典选项");
        }
        item.setLabel(requireText(request.label(), "选项名称不能为空"));
        item.setStatus(normalizeStatus(request.status(), item.getStatus()));
        if (request.sortOrder() != null) {
            item.setSortOrder(request.sortOrder());
        }
        item.setUpdatedAt(PlatformTime.nowUtc());
        itemMapper.updateById(item);
        audit(principal, "DICTIONARY_ITEM_UPDATE", "DICTIONARY_ITEM", item.getId(),
                "status=" + item.getStatus() + ",sortOrder=" + item.getSortOrder());
        return toView(item);
    }

    private PlatformDictionaryTypeEntity requireType(String typeIdText) {
        Long typeId = PlatformIds.parse(typeIdText, "typeId");
        PlatformDictionaryTypeEntity type = typeMapper.selectById(typeId);
        if (type == null) {
            throw ApiException.notFound("DICTIONARY_TYPE_NOT_FOUND", "未找到字典类型");
        }
        return type;
    }

    private void requireUniqueTypeCode(String code, Long excludeId) {
        var query = Wrappers.lambdaQuery(PlatformDictionaryTypeEntity.class)
                .eq(PlatformDictionaryTypeEntity::getCode, code);
        if (excludeId != null) {
            query.ne(PlatformDictionaryTypeEntity::getId, excludeId);
        }
        if (typeMapper.selectCount(query) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "DICTIONARY_TYPE_CODE_EXISTS", "字典类型编码已存在");
        }
    }

    private static String normalize(String value) {
        return requireText(value, "编码不能为空").toUpperCase(Locale.ROOT);
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", message);
        }
        return value.trim();
    }

    private static String normalizeStatus(String value, String fallback) {
        String status = value == null || value.isBlank() ? fallback : value.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(status)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "status 必须为 ACTIVE 或 DISABLED");
        }
        return status;
    }

    private void audit(
            PlatformUserPrincipal principal, String action, String targetType, Long targetId, String detail) {
        try {
            auditLogService.record(
                    principal == null ? null : principal.getAccountId(),
                    principal == null ? null : principal.getUsername(),
                    action,
                    targetType,
                    targetId == null ? null : String.valueOf(targetId),
                    "SUCCESS",
                    detail);
        } catch (RuntimeException ex) {
            log.warn("audit log write failed: action={}, targetId={}", action, targetId, ex);
        }
    }

    public static DictionaryTypeView toView(PlatformDictionaryTypeEntity entity) {
        return new DictionaryTypeView(
                String.valueOf(entity.getId()),
                entity.getCode(),
                entity.getName(),
                entity.getStatus(),
                entity.getSortOrder() == null ? 0 : entity.getSortOrder());
    }

    public static DictionaryItemView toView(PlatformDictionaryItemEntity entity) {
        return new DictionaryItemView(
                String.valueOf(entity.getId()),
                String.valueOf(entity.getTypeId()),
                entity.getCode(),
                entity.getLabel(),
                entity.getStorageValue(),
                entity.getStatus(),
                entity.getSortOrder() == null ? 0 : entity.getSortOrder());
    }
}
