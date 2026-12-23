package com.zxcampus.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PlatformSampleDataInitializerTest {

    @Mock
    private PlatformAccountMapper accountMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void createsMissingDevAccountsWithBcryptHashAndRole() {
        when(accountMapper.findByUsername("admin")).thenReturn(null);
        when(accountMapper.findByUsername("teacher")).thenReturn(null);
        when(accountMapper.findByUsername("student")).thenReturn(null);
        when(passwordEncoder.encode(PlatformSampleDataInitializer.SAMPLE_PASSWORD)).thenReturn("bcrypt-hash");
        doAnswer(invocation -> {
            PlatformAccount account = invocation.getArgument(0);
            account.setId(100L);
            return 1;
        }).when(accountMapper).insertAccount(any(PlatformAccount.class));

        new PlatformSampleDataInitializer(accountMapper, passwordEncoder).run(null);

        ArgumentCaptor<PlatformAccount> captor = ArgumentCaptor.forClass(PlatformAccount.class);
        verify(accountMapper, org.mockito.Mockito.times(3)).insertAccount(captor.capture());
        assertThat(captor.getAllValues()).extracting(PlatformAccount::getUsername)
                .containsExactly("admin", "teacher", "student");
        assertThat(captor.getAllValues()).allSatisfy(account -> {
            assertThat(account.getPasswordHash()).isEqualTo("bcrypt-hash");
            assertThat(account.getStatus()).isEqualTo("ACTIVE");
        });
        verify(accountMapper).insertAccountRole(100L, "ADMIN");
        verify(accountMapper).insertAccountRole(100L, "TEACHER");
        verify(accountMapper).insertAccountRole(100L, "STUDENT");
    }

    @Test
    void leavesExistingAccountsUntouched() {
        when(accountMapper.findByUsername("admin")).thenReturn(new PlatformAccount());
        when(accountMapper.findByUsername("teacher")).thenReturn(new PlatformAccount());
        when(accountMapper.findByUsername("student")).thenReturn(new PlatformAccount());

        new PlatformSampleDataInitializer(accountMapper, passwordEncoder).run(null);

        verify(accountMapper, never()).insertAccount(any(PlatformAccount.class));
        verify(accountMapper, never()).insertAccountRole(any(), any());
    }
}
