package com.zxcampus.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
    void createsDevAccountsAlignedWithAcademicSampleIds() {
        for (String username : new String[] {"admin", "teacher", "teacher2", "student", "student2"}) {
            when(accountMapper.findByUsername(username)).thenReturn(null);
        }
        when(passwordEncoder.encode(PlatformSampleDataInitializer.SAMPLE_PASSWORD)).thenReturn("bcrypt-hash");

        new PlatformSampleDataInitializer(accountMapper, passwordEncoder).run(null);

        ArgumentCaptor<PlatformAccount> captor = ArgumentCaptor.forClass(PlatformAccount.class);
        verify(accountMapper, times(5)).insertAccount(captor.capture());
        assertThat(captor.getAllValues()).extracting(PlatformAccount::getId)
                .containsExactly(1L, 2001L, 2002L, 3001L, 3002L);
        assertThat(captor.getAllValues()).extracting(PlatformAccount::getUsername)
                .containsExactly("admin", "teacher", "teacher2", "student", "student2");
        assertThat(captor.getAllValues()).allSatisfy(account -> {
            assertThat(account.getPasswordHash()).isEqualTo("bcrypt-hash");
            assertThat(account.getStatus()).isEqualTo("ACTIVE");
        });
        verify(accountMapper).insertAccountRole(1L, "ADMIN");
        verify(accountMapper).insertAccountRole(2001L, "TEACHER");
        verify(accountMapper).insertAccountRole(2002L, "TEACHER");
        verify(accountMapper).insertAccountRole(3001L, "STUDENT");
        verify(accountMapper).insertAccountRole(3002L, "STUDENT");
    }

    @Test
    void leavesExistingAccountsUntouched() {
        for (String username : new String[] {"admin", "teacher", "teacher2", "student", "student2"}) {
            when(accountMapper.findByUsername(username)).thenReturn(new PlatformAccount());
        }

        new PlatformSampleDataInitializer(accountMapper, passwordEncoder).run(null);

        verify(accountMapper, never()).insertAccount(any(PlatformAccount.class));
        verify(accountMapper, never()).insertAccountRole(any(), any());
    }
}
