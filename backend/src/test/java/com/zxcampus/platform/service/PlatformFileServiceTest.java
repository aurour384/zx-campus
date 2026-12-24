package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.FileObjectView;
import com.zxcampus.platform.entity.PlatformFileEntity;
import com.zxcampus.platform.mapper.PlatformFileMapper;
import com.zxcampus.platform.mapper.PlatformFileReferenceMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformFileStorage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class PlatformFileServiceTest {

    @Mock
    private PlatformFileMapper fileMapper;

    @Mock
    private PlatformFileReferenceMapper referenceMapper;

    @Mock
    private PlatformAccessService accessService;

    @TempDir
    private Path tempDir;

    @Test
    void uploadsToPrivateDirectoryAndChecksClassScope() {
        PlatformUserPrincipal teacher = principal(2001L, List.of("TEACHER"), "TEACHER");
        when(accessService.isAdmin(teacher)).thenReturn(false);
        when(fileMapper.insert(any(PlatformFileEntity.class))).thenAnswer(invocation -> {
            PlatformFileEntity entity = invocation.getArgument(0);
            entity.setId(55L);
            return 1;
        });
        PlatformFileStorage storage = new PlatformFileStorage(tempDir.toString());
        PlatformFileService service = new PlatformFileService(fileMapper, referenceMapper, storage, accessService);
        MockMultipartFile file = new MockMultipartFile(
                "file", "lesson.txt", "text/plain", "lesson-content".getBytes(StandardCharsets.UTF_8));

        FileObjectView view = service.upload(teacher, file, "LESSON_MATERIAL", "1001", null);

        assertThat(view.fileId()).isEqualTo("55");
        assertThat(view.fileName()).isEqualTo("lesson.txt");
        assertThat(view.purpose()).isEqualTo("LESSON_MATERIAL");
        assertThat(view.classId()).isEqualTo("1001");
        assertThat(view.uploadedBy()).isEqualTo("2001");
        assertThat(view.versionNo()).isEqualTo(1);
        verify(accessService).requireClassExists(1001L);
        verify(accessService).requireClassAccess(teacher, 1001L);
        ArgumentCaptor<PlatformFileEntity> captor = ArgumentCaptor.forClass(PlatformFileEntity.class);
        verify(fileMapper).insert(captor.capture());
        assertThat(Files.exists(storage.resolve(captor.getValue().getStorageKey()))).isTrue();
        assertThat(captor.getValue().getFileName()).isEqualTo("lesson.txt");
    }

    @Test
    void studentCanOnlyUploadSubmissionPurpose() {
        PlatformUserPrincipal student = principal(3001L, List.of("STUDENT"), "STUDENT");
        when(accessService.isStudent(student)).thenReturn(true);
        PlatformFileService service = new PlatformFileService(
                fileMapper, referenceMapper, new PlatformFileStorage(tempDir.toString()), accessService);
        MockMultipartFile file = new MockMultipartFile(
                "file", "lesson.txt", "text/plain", "lesson-content".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.upload(student, file, "LESSON_MATERIAL", "1001", null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("PURPOSE_NOT_ALLOWED_FOR_STUDENT");
                });
    }

    @Test
    void deniedClassScopeCannotReadFile() {
        PlatformUserPrincipal otherTeacher = principal(2002L, List.of("TEACHER"), "TEACHER");
        PlatformFileEntity file = fileEntity(55L, 2001L, 1001L, "LESSON_MATERIAL");
        when(accessService.isAdmin(otherTeacher)).thenReturn(false);
        when(accessService.classScope(otherTeacher)).thenReturn(new PlatformClassScope(false, List.of(1002L)));
        PlatformFileService service = new PlatformFileService(
                fileMapper, referenceMapper, new PlatformFileStorage(tempDir.toString()), accessService);

        assertThat(service.canRead(otherTeacher, file)).isFalse();
    }

    @Test
    void studentCanReadClassMaterialButNotOtherStudentsSubmission() {
        PlatformUserPrincipal student = principal(3001L, List.of("STUDENT"), "STUDENT");
        when(accessService.isAdmin(student)).thenReturn(false);
        when(accessService.classScope(student)).thenReturn(new PlatformClassScope(false, List.of(1001L)));
        when(accessService.isTeacher(student)).thenReturn(false);
        when(accessService.isStudent(student)).thenReturn(true);
        PlatformFileService service = new PlatformFileService(
                fileMapper, referenceMapper, new PlatformFileStorage(tempDir.toString()), accessService);

        assertThat(service.canRead(student, fileEntity(56L, 2001L, 1001L, "LESSON_MATERIAL"))).isTrue();
        assertThat(service.canRead(student, fileEntity(57L, 2001L, 1001L, "SUBMISSION"))).isFalse();
    }

    private static PlatformFileEntity fileEntity(Long id, Long uploadedBy, Long classId, String purpose) {
        PlatformFileEntity entity = new PlatformFileEntity();
        entity.setId(id);
        entity.setFileName("file.txt");
        entity.setContentType("text/plain");
        entity.setSizeBytes(10L);
        entity.setPurpose(purpose);
        entity.setVersionNo(1);
        entity.setStorageKey("00000000-0000-0000-0000-000000000000");
        entity.setClassId(classId);
        entity.setUploadedBy(uploadedBy);
        entity.setStatus("AVAILABLE");
        return entity;
    }

    private static PlatformUserPrincipal principal(Long accountId, List<String> roles, String activeRole) {
        return new PlatformUserPrincipal(accountId, "user", "hash", "测试账号", "ACTIVE", roles, activeRole);
    }
}
