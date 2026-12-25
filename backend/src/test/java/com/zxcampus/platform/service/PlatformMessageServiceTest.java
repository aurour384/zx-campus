package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.platform.dto.MessageCreateRequest;
import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.entity.PlatformMessageEntity;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.mapper.PlatformMessageMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformMessageServiceTest {

    @Mock
    private PlatformMessageMapper messageMapper;

    @Mock
    private PlatformAccountMapper accountMapper;

    @Mock
    private PlatformAccessService accessService;

    @InjectMocks
    private PlatformMessageService service;

    @Test
    void duplicateEventReturnsExistingMessage() {
        PlatformAccount account = new PlatformAccount();
        account.setId(2001L);
        account.setStatus("ACTIVE");
        PlatformMessageEntity existing = message(7L, null, null);
        when(accountMapper.findById(2001L)).thenReturn(account);
        when(messageMapper.selectOne(any())).thenReturn(existing);

        var view = service.create(admin(), new MessageCreateRequest(
                "2001", "DUP-EVENT", "待审", "content", "assignment", "6500", "/teaching/teacher"));

        assertThat(view.messageId()).isEqualTo("7");
        verify(messageMapper, never()).insert(any(PlatformMessageEntity.class));
    }

    @Test
    void readDoesNotCompleteTodo() {
        PlatformUserPrincipal teacher = new PlatformUserPrincipal(
                2001L, "teacher", "hash", "教师", "ACTIVE", List.of("TEACHER"));
        PlatformMessageEntity entity = message(7L, null, null);
        when(messageMapper.selectById(7L)).thenReturn(entity);

        var view = service.markRead(teacher, "7");

        assertThat(view.readAt()).isNotNull();
        assertThat(view.completedAt()).isNull();
        verify(messageMapper).updateById(entity);
    }

    @Test
    void completeSetsCompletedAtAndReadAt() {
        PlatformUserPrincipal teacher = new PlatformUserPrincipal(
                2001L, "teacher", "hash", "教师", "ACTIVE", List.of("TEACHER"));
        PlatformMessageEntity entity = message(7L, null, null);
        when(messageMapper.selectById(7L)).thenReturn(entity);

        var view = service.complete(teacher, "7");

        assertThat(view.readAt()).isNotNull();
        assertThat(view.completedAt()).isNotNull();
    }

    private static PlatformMessageEntity message(Long id, java.time.LocalDateTime readAt, java.time.LocalDateTime completedAt) {
        PlatformMessageEntity entity = new PlatformMessageEntity();
        entity.setId(id);
        entity.setRecipientAccountId(2001L);
        entity.setEventKey("DUP-EVENT");
        entity.setTitle("待审");
        entity.setReadAt(readAt);
        entity.setCompletedAt(completedAt);
        return entity;
    }

    private static PlatformUserPrincipal admin() {
        return new PlatformUserPrincipal(1L, "admin", "hash", "管理员", "ACTIVE", List.of("ADMIN"));
    }
}
