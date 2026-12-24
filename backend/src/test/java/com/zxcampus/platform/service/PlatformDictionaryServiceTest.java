package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.DictionaryItemRequest;
import com.zxcampus.platform.dto.DictionaryTypeRequest;
import com.zxcampus.platform.entity.PlatformDictionaryItemEntity;
import com.zxcampus.platform.entity.PlatformDictionaryTypeEntity;
import com.zxcampus.platform.mapper.PlatformDictionaryItemMapper;
import com.zxcampus.platform.mapper.PlatformDictionaryTypeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformDictionaryServiceTest {

    @Mock
    private PlatformDictionaryTypeMapper typeMapper;

    @Mock
    private PlatformDictionaryItemMapper itemMapper;

    @Mock
    private PlatformAccessService accessService;

    @Mock
    private PlatformAuditLogService auditLogService;

    @InjectMocks
    private PlatformDictionaryService service;

    @Test
    void duplicateTypeCodeRejected() {
        when(typeMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.createType(
                admin(), new DictionaryTypeRequest("MATERIAL_TYPE", "资料类型", null, null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("DICTIONARY_TYPE_CODE_EXISTS");
                });
        verify(typeMapper, never()).insert(any(PlatformDictionaryTypeEntity.class));
    }

    @Test
    void disabledTypeCannotAddItem() {
        PlatformDictionaryTypeEntity type = new PlatformDictionaryTypeEntity();
        type.setId(1L);
        type.setCode("MATERIAL_TYPE");
        type.setStatus("DISABLED");
        when(typeMapper.selectById(1L)).thenReturn(type);

        assertThatThrownBy(() -> service.createItem(
                admin(), "1", new DictionaryItemRequest("PAPER", "纸质讲义", "PAPER", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("DICTIONARY_TYPE_DISABLED");
                });
        verify(itemMapper, never()).insert(any(PlatformDictionaryItemEntity.class));
    }

    private static PlatformUserPrincipal admin() {
        return new PlatformUserPrincipal(1L, "admin", "hash", "管理员", "ACTIVE", List.of("ADMIN"));
    }
}
