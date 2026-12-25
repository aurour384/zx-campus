package com.zxcampus.teaching.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** D3：任课范围改由丁02 平台班级范围（班主任 ∪ 甲04 已生效分工）判定，不再只认班主任。 */
@ExtendWith(MockitoExtension.class)
class TeachingAccessTest {

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private PlatformAccessService platformAccess;

    private TeachingAccess access;

    private static final PlatformUserPrincipal TEACHER =
            new PlatformUserPrincipal(2001L, "teacher", "hash", "张豪", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        access = new TeachingAccess(academicLookup, platformAccess);
    }

    @Test
    void teacherWithActiveAssignmentCanOperateClass() {
        when(platformAccess.canAccessClass(TEACHER, 1001L)).thenReturn(true);

        access.requireClassTeacher(TEACHER, 1001L);

        verify(platformAccess).canAccessClass(TEACHER, 1001L);
    }

    @Test
    void crossClassTeacherIsDenied() {
        when(platformAccess.canAccessClass(TEACHER, 1002L)).thenReturn(false);

        assertThatThrownBy(() -> access.requireClassTeacher(TEACHER, 1002L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_CLASS_TEACHER");
                });
    }

    @Test
    void nullClassIsDenied() {
        assertThatThrownBy(() -> access.requireClassTeacher(TEACHER, null))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("NOT_CLASS_TEACHER"));
    }

    @Test
    void accessibleClassIdsComeFromPlatformScope() {
        when(platformAccess.accessibleClassIds(TEACHER)).thenReturn(List.of(1001L));

        assertThat(access.accessibleClassIds(TEACHER)).containsExactly(1001L);
    }
}
