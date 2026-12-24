package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.VideoView;
import com.zxcampus.platform.entity.PlatformFileEntity;
import com.zxcampus.platform.entity.PlatformVideoEntity;
import com.zxcampus.platform.mapper.PlatformVideoMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformFileStorage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.file.Path;

@ExtendWith(MockitoExtension.class)
class PlatformVideoServiceTest {

    @Mock
    private PlatformFileService fileService;

    @Mock
    private PlatformVideoMapper videoMapper;

    @Mock
    private PlatformAccessService accessService;

    @TempDir
    private Path tempDir;

    @Test
    void teacherUploadsVideoBoundToSessionAndClass() {
        PlatformUserPrincipal teacher = principal(2001L, "TEACHER");
        when(accessService.isAdmin(teacher)).thenReturn(false);
        PlatformFileEntity stored = new PlatformFileEntity();
        stored.setId(7L);
        stored.setStorageKey("00000000-0000-0000-0000-000000000000");
        when(fileService.storeMedia(eq(teacher), any(), eq("VIDEO"), eq("1001"), eq(1), eq("video/mp4")))
                .thenReturn(stored);
        when(videoMapper.insert(any(PlatformVideoEntity.class))).thenAnswer(invocation -> {
            PlatformVideoEntity video = invocation.getArgument(0);
            video.setId(9L);
            return 1;
        });
        PlatformVideoService service = new PlatformVideoService(
                fileService, videoMapper, accessService, new PlatformFileStorage(tempDir.toString()));
        MockMultipartFile file = new MockMultipartFile(
                "file", "lesson.mp4", "video/mp4", "fake-video".getBytes(StandardCharsets.UTF_8));

        VideoView view = service.upload(teacher, file, "5001", "1001");

        assertThat(view.videoId()).isEqualTo("9");
        assertThat(view.fileId()).isEqualTo("7");
        assertThat(view.sessionId()).isEqualTo("5001");
        assertThat(view.classId()).isEqualTo("1001");
        assertThat(view.status()).isEqualTo("UPLOADED");
        assertThat(view.transcriptStatus()).isEqualTo("PENDING");
        assertThat(view.evaluationStatus()).isEqualTo("NONE");
        verify(accessService).requireClassExists(1001L);
        verify(accessService).requireClassAccess(teacher, 1001L);
        verify(accessService).requireSessionForClass(5001L, 1001L);
    }

    @Test
    void studentCannotUploadVideo() {
        PlatformUserPrincipal student = principal(3001L, "STUDENT");
        doThrow(new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "仅管理员或教师"))
                .when(accessService).requireAdminOrTeacher(student);
        PlatformVideoService service = new PlatformVideoService(
                fileService, videoMapper, accessService, new PlatformFileStorage(tempDir.toString()));
        MockMultipartFile file = new MockMultipartFile(
                "file", "lesson.mp4", "video/mp4", "fake-video".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.upload(student, file, "5001", "1001"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("ROLE_NOT_ALLOWED"));
    }

    @Test
    void studentCanViewOwnClassVideoOnly() {
        PlatformUserPrincipal student = principal(3001L, "STUDENT");
        PlatformVideoEntity video = new PlatformVideoEntity();
        video.setId(9L);
        video.setFileId(7L);
        video.setSessionId(5001L);
        video.setClassId(1001L);
        video.setUploadedBy(2001L);
        video.setStatus("UPLOADED");
        video.setTranscriptStatus("FAILED");
        video.setEvaluationStatus("NONE");
        when(accessService.isAdmin(student)).thenReturn(false);
        when(accessService.classScope(student)).thenReturn(new PlatformClassScope(false, List.of(1001L)));
        when(videoMapper.selectById(9L)).thenReturn(video);

        PlatformVideoService service = new PlatformVideoService(
                fileService, videoMapper, accessService, new PlatformFileStorage(tempDir.toString()));

        assertThat(service.canView(student, video)).isTrue();
        assertThat(service.metadata(student, "9").transcriptStatus()).isEqualTo("FAILED");
    }

    private static PlatformUserPrincipal principal(Long accountId, String role) {
        return new PlatformUserPrincipal(accountId, "user", "hash", "测试账号", "ACTIVE", List.of(role), role);
    }
}
