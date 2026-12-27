package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.FileObjectView;
import com.zxcampus.platform.entity.PlatformFileEntity;
import com.zxcampus.platform.entity.PlatformFileReferenceEntity;
import com.zxcampus.platform.mapper.PlatformFileMapper;
import com.zxcampus.platform.mapper.PlatformFileReferenceMapper;
import com.zxcampus.platform.mapper.PlatformVideoMapper;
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
    private PlatformVideoMapper videoMapper;

    @Mock
    private PlatformAccessService accessService;

    @Mock
    private PlatformAuditLogService auditLogService;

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
        PlatformFileService service = newService(storage);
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
        verify(auditLogService).record(eq(2001L), eq("user"), eq("FILE_UPLOAD"), eq("FILE"),
                eq("55"), eq("SUCCESS"), anyString());
        ArgumentCaptor<PlatformFileEntity> captor = ArgumentCaptor.forClass(PlatformFileEntity.class);
        verify(fileMapper).insert(captor.capture());
        assertThat(Files.exists(storage.resolve(captor.getValue().getStorageKey()))).isTrue();
        assertThat(captor.getValue().getFileName()).isEqualTo("lesson.txt");
    }

    @Test
    void studentCanOnlyUploadSubmissionPurpose() {
        PlatformUserPrincipal student = principal(3001L, List.of("STUDENT"), "STUDENT");
        when(accessService.isStudent(student)).thenReturn(true);
        PlatformFileService service = newService(new PlatformFileStorage(tempDir.toString()));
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
        PlatformFileService service = newService(new PlatformFileStorage(tempDir.toString()));

        assertThat(service.canRead(otherTeacher, file)).isFalse();
    }

    @Test
    void studentCanReadClassMaterialButNotOtherStudentsSubmission() {
        PlatformUserPrincipal student = principal(3001L, List.of("STUDENT"), "STUDENT");
        when(accessService.isAdmin(student)).thenReturn(false);
        when(accessService.classScope(student)).thenReturn(new PlatformClassScope(false, List.of(1001L)));
        when(accessService.isTeacher(student)).thenReturn(false);
        when(accessService.isStudent(student)).thenReturn(true);
        PlatformFileService service = newService(new PlatformFileStorage(tempDir.toString()));

        assertThat(service.canRead(student, fileEntity(56L, 2001L, 1001L, "LESSON_MATERIAL"))).isTrue();
        assertThat(service.canRead(student, fileEntity(57L, 2001L, 1001L, "SUBMISSION"))).isFalse();
    }

    @Test
    void submissionFileMustBeOwnedByUploaderAndBoundToBatchClass() {
        PlatformUserPrincipal student = principal(3001L, List.of("STUDENT"), "STUDENT");
        PlatformFileService service = newService(new PlatformFileStorage(tempDir.toString()));

        when(fileMapper.selectById(60L)).thenReturn(fileEntity(60L, 3001L, 1001L, "SUBMISSION"));
        assertThat(service.requireOwnedSubmissionFile(student, "60", 1001L).getId()).isEqualTo(60L);

        when(fileMapper.selectById(61L)).thenReturn(fileEntity(61L, 3002L, 1001L, "SUBMISSION"));
        assertThatThrownBy(() -> service.requireOwnedSubmissionFile(student, "61", 1001L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("FILE_NOT_OWNED");
                });

        when(fileMapper.selectById(62L)).thenReturn(fileEntity(62L, 3001L, 1001L, "LESSON_MATERIAL"));
        assertThatThrownBy(() -> service.requireOwnedSubmissionFile(student, "62", 1001L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(400);
                    assertThat(ex.getCode()).isEqualTo("FILE_PURPOSE_INVALID");
                });

        when(fileMapper.selectById(63L)).thenReturn(fileEntity(63L, 3001L, 1002L, "SUBMISSION"));
        assertThatThrownBy(() -> service.requireOwnedSubmissionFile(student, "63", 1001L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("FILE_CLASS_MISMATCH");
                });
    }

    @Test
    void cleanupBlockedByActiveReference() {
        PlatformUserPrincipal admin = principal(1L, List.of("ADMIN"), "ADMIN");
        PlatformFileEntity file = fileEntity(55L, 2001L, 1001L, "LESSON_MATERIAL");
        when(fileMapper.selectById(55L)).thenReturn(file);
        when(referenceMapper.selectCount(any())).thenReturn(1L);
        PlatformFileService service = newService(new PlatformFileStorage(tempDir.toString()));

        assertThatThrownBy(() -> service.cleanup(admin, "55"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("FILE_REFERENCED");
                });
        verify(fileMapper, never()).updateById(any(PlatformFileEntity.class));
        verify(auditLogService).record(eq(1L), eq("user"), eq("FILE_CLEANUP"), eq("FILE"),
                eq("55"), eq("DENIED"), anyString());
    }

    @Test
    void cleanupMarksFileCleanedAndRemovesBinary() throws Exception {
        PlatformUserPrincipal admin = principal(1L, List.of("ADMIN"), "ADMIN");
        PlatformFileEntity file = fileEntity(55L, 2001L, 1001L, "LESSON_MATERIAL");
        PlatformFileStorage storage = new PlatformFileStorage(tempDir.toString());
        Files.writeString(tempDir.resolve(file.getStorageKey()), "old");
        when(fileMapper.selectById(55L)).thenReturn(file);
        when(fileMapper.updateById(any(PlatformFileEntity.class))).thenReturn(1);
        PlatformFileService service = newService(storage);

        FileObjectView view = service.cleanup(admin, "55");

        assertThat(view.status()).isEqualTo("CLEANED");
        assertThat(Files.exists(tempDir.resolve(file.getStorageKey()))).isFalse();
        verify(auditLogService).record(eq(1L), eq("user"), eq("FILE_CLEANUP"), eq("FILE"),
                eq("55"), eq("SUCCESS"), anyString());
    }

    @Test
    void revokeReferenceMarksRevokedAndAudits() {
        PlatformUserPrincipal admin = principal(1L, List.of("ADMIN"), "ADMIN");
        PlatformFileReferenceEntity reference = new PlatformFileReferenceEntity();
        reference.setId(77L);
        reference.setFileId(55L);
        reference.setBoundBy(2001L);
        reference.setModule("teaching");
        reference.setBusinessType("LESSON_MATERIAL");
        reference.setBusinessId("5001");
        when(referenceMapper.selectById(77L)).thenReturn(reference);
        when(accessService.isAdmin(admin)).thenReturn(true);
        PlatformFileService service = newService(new PlatformFileStorage(tempDir.toString()));

        service.revokeReference(admin, "77");

        assertThat(reference.getRevokedAt()).isNotNull();
        verify(referenceMapper).updateById(reference);
        verify(auditLogService).record(eq(1L), eq("user"), eq("FILE_REFERENCE_REVOKED"), eq("FILE"),
                eq("55"), eq("SUCCESS"), anyString());
    }

    private PlatformFileService newService(PlatformFileStorage storage) {
        return new PlatformFileService(
                fileMapper, referenceMapper, videoMapper, storage, accessService, auditLogService);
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
