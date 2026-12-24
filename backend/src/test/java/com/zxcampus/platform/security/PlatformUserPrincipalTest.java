package com.zxcampus.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlatformUserPrincipalTest {

    @Test
    void onlyActiveRoleIsUsedForAuthorization() {
        PlatformUserPrincipal principal = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN", "TEACHER"), "TEACHER");

        assertThat(principal.getRoleCodes()).containsExactly("TEACHER");
        assertThat(principal.getAllRoleCodes()).containsExactly("ADMIN", "TEACHER");
        assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_TEACHER");
        assertThat(principal.withActiveRole("ADMIN").getRoleCodes()).containsExactly("ADMIN");
    }

    @Test
    void defaultsToFirstAssignedRoleWhenActiveRoleIsNotProvided() {
        PlatformUserPrincipal principal = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN", "TEACHER"));

        assertThat(principal.getActiveRoleCode()).isEqualTo("ADMIN");
        assertThat(principal.getRoleCodes()).containsExactly("ADMIN");
    }
}
