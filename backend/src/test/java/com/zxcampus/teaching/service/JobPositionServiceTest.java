package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.JobPositionRequest;
import com.zxcampus.teaching.entity.JobPositionEntity;
import com.zxcampus.teaching.mapper.JobPositionMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingEntityMetadata;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobPositionServiceTest {

    @Mock
    private JobPositionMapper positionMapper;

    @Mock
    private TeachingAccess access;

    private JobPositionService service;

    private final PlatformUserPrincipal admin = new PlatformUserPrincipal(
            1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
    private final PlatformUserPrincipal teacher = new PlatformUserPrincipal(
            2001L, "teacher", "hash", "张豪", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(JobPositionEntity.class);
        service = new JobPositionService(positionMapper, access);
        when(access.isAdmin(admin)).thenReturn(true);
        when(access.isAdmin(teacher)).thenReturn(false);
        when(positionMapper.insert(any(JobPositionEntity.class))).thenAnswer(invocation -> {
            JobPositionEntity entity = invocation.getArgument(0);
            entity.setId(5L);
            return 1;
        });
    }

    @Test
    void onlyAdminCanMaintainPositions() {
        assertThatThrownBy(() -> service.create(teacher, request(null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("ROLE_NOT_ALLOWED");
                });
        verify(positionMapper, never()).insert(any(JobPositionEntity.class));
    }

    @Test
    void createdPositionIsEnabledByDefaultAndKeepsMaintainer() {
        var view = service.create(admin, request(null));

        assertThat(view.positionId()).isEqualTo("5");
        assertThat(view.status()).isEqualTo("ENABLED");
        assertThat(view.title()).isEqualTo("Java 后端开发实习生");
        verify(positionMapper).insert(any(JobPositionEntity.class));
    }

    @Test
    void disabledPositionCannotBeUsedForNewMatchAndCanBeReEnabled() {
        JobPositionEntity entity = position("DISABLED");
        when(positionMapper.selectById(5L)).thenReturn(entity);

        assertThatThrownBy(() -> service.requireEnabled("5"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("JOB_POSITION_UNAVAILABLE");
                });

        when(positionMapper.updateById(any(JobPositionEntity.class))).thenReturn(1);
        var view = service.update(admin, "5", request("ENABLED"));
        assertThat(view.status()).isEqualTo("ENABLED");
        assertThat(service.requireEnabled("5").getStatus()).isEqualTo("ENABLED");
    }

    private JobPositionRequest request(String status) {
        return new JobPositionRequest("Java 后端开发实习生", "校园招聘平台",
                "参与教学平台后端接口开发与测试", "Java、Spring Boot、MySQL、接口测试", status);
    }

    private JobPositionEntity position(String status) {
        JobPositionEntity entity = new JobPositionEntity();
        entity.setId(5L);
        entity.setTitle("Java 后端开发实习生");
        entity.setSource("校园招聘平台");
        entity.setDuties("参与教学平台后端接口开发与测试");
        entity.setSkillRequirements("Java、Spring Boot、MySQL、接口测试");
        entity.setStatus(status);
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());
        return entity;
    }
}
