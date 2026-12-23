package com.zxcampus.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
class PlatformUserDetailsServiceTest {

    @Mock
    private PlatformAccountMapper accountMapper;

    @InjectMocks
    private PlatformUserDetailsService userDetailsService;

    @Test
    void loadsActiveAccountWithRoleAuthorities() {
        PlatformAccount account = account(1L, "admin", "平台管理员", "ACTIVE");
        when(accountMapper.findByUsername("admin")).thenReturn(account);
        when(accountMapper.findRoleCodes(1L)).thenReturn(List.of("ADMIN"));

        UserDetails details = userDetailsService.loadUserByUsername("admin");

        assertThat(details).isInstanceOf(PlatformUserPrincipal.class);
        PlatformUserPrincipal principal = (PlatformUserPrincipal) details;
        assertThat(principal.getAccountId()).isEqualTo(1L);
        assertThat(principal.getDisplayName()).isEqualTo("平台管理员");
        assertThat(principal.getRoleCodes()).containsExactly("ADMIN");
        assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
        assertThat(principal.isEnabled()).isTrue();
    }

    @Test
    void disabledAccountStaysDisabledForAuthenticationLayer() {
        PlatformAccount account = account(2L, "teacher", "示例教师", "DISABLED");
        when(accountMapper.findByUsername("teacher")).thenReturn(account);
        when(accountMapper.findRoleCodes(2L)).thenReturn(List.of("TEACHER"));

        UserDetails details = userDetailsService.loadUserByUsername("teacher");

        assertThat(details.isEnabled()).isFalse();
    }

    @Test
    void unknownAccountIsRejected() {
        when(accountMapper.findByUsername("missing")).thenReturn(null);

        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    private static PlatformAccount account(Long id, String username, String displayName, String status) {
        PlatformAccount account = new PlatformAccount();
        account.setId(id);
        account.setUsername(username);
        account.setPasswordHash("$2a$10$hash");
        account.setDisplayName(displayName);
        account.setStatus(status);
        return account;
    }
}
