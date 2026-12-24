package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.ParameterRestoreRequest;
import com.zxcampus.platform.dto.ParameterUpdateRequest;
import com.zxcampus.platform.entity.PlatformParameterEntity;
import com.zxcampus.platform.entity.PlatformParameterHistoryEntity;
import com.zxcampus.platform.mapper.PlatformParameterHistoryMapper;
import com.zxcampus.platform.mapper.PlatformParameterMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformParameterServiceTest {

    @Mock
    private PlatformParameterMapper parameterMapper;

    @Mock
    private PlatformParameterHistoryMapper historyMapper;

    @Mock
    private PlatformAccessService accessService;

    @Mock
    private PlatformAuditLogService auditLogService;

    @InjectMocks
    private PlatformParameterService service;

    @Test
    void staleVersionCannotOverwrite() {
        when(parameterMapper.selectOne(any())).thenReturn(parameter(2, "300"));

        assertThatThrownBy(() -> service.update(
                admin(), "file_upload_limit_mb", new ParameterUpdateRequest("250", 1, null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("PARAMETER_VERSION_STALE");
                });
        verify(parameterMapper, never()).updateById(any(PlatformParameterEntity.class));
    }

    @Test
    void invalidValueRejected() {
        when(parameterMapper.selectOne(any())).thenReturn(parameter(1, "300"));

        assertThatThrownBy(() -> service.update(
                admin(), "file_upload_limit_mb", new ParameterUpdateRequest("abc", 1, null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(400);
                    assertThat(ex.getCode()).isEqualTo("INVALID_PARAMETER_VALUE");
                });
    }

    @Test
    void restoreHistoryCreatesNewVersion() {
        PlatformParameterEntity current = parameter(2, "200");
        PlatformParameterHistoryEntity old = new PlatformParameterHistoryEntity();
        old.setParameterId(1L);
        old.setVersion(1);
        old.setValue("300");
        when(parameterMapper.selectOne(any())).thenReturn(current);
        when(historyMapper.selectOne(any())).thenReturn(old);
        when(historyMapper.insert(any(PlatformParameterHistoryEntity.class))).thenReturn(1);

        service.restore(admin(), "file_upload_limit_mb", new ParameterRestoreRequest(1, 2, null));

        assertThat(current.getVersion()).isEqualTo(3);
        assertThat(current.getValue()).isEqualTo("300");
        verify(parameterMapper).updateById(current);
        verify(historyMapper).insert(any(PlatformParameterHistoryEntity.class));
    }

    private static PlatformParameterEntity parameter(int version, String value) {
        PlatformParameterEntity entity = new PlatformParameterEntity();
        entity.setId(1L);
        entity.setParamKey("file_upload_limit_mb");
        entity.setValue(value);
        entity.setValueType("INT");
        entity.setStatus("ACTIVE");
        entity.setVersion(version);
        return entity;
    }

    private static PlatformUserPrincipal admin() {
        return new PlatformUserPrincipal(1L, "admin", "hash", "管理员", "ACTIVE", List.of("ADMIN"));
    }
}
