package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.FileObjectView;
import com.zxcampus.platform.dto.FileReferenceRequest;
import com.zxcampus.platform.dto.FileReferenceView;
import com.zxcampus.platform.entity.PlatformFileEntity;
import com.zxcampus.platform.entity.PlatformFileReferenceEntity;
import com.zxcampus.platform.entity.PlatformVideoEntity;
import com.zxcampus.platform.mapper.PlatformFileMapper;
import com.zxcampus.platform.mapper.PlatformFileReferenceMapper;
import com.zxcampus.platform.mapper.PlatformVideoMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformFileStorage;
import com.zxcampus.platform.support.PlatformIds;
import com.zxcampus.platform.support.PlatformTime;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 丁05（D2/D3）：上传、私有存储、授权下载、业务引用保护、受控清理与审计。 */
@Service
public class PlatformFileService {

    private static final Pattern PURPOSE = Pattern.compile("[A-Z][A-Z0-9_]{0,31}");
    private static final Set<String> STUDENT_CLASS_PURPOSES = Set.of("LESSON_MATERIAL", "COURSE_MATERIAL");
    private static final Set<String> STUDENT_UPLOAD_PURPOSES = Set.of("SUBMISSION");
    private static final Logger log = LoggerFactory.getLogger(PlatformFileService.class);

    private final PlatformFileMapper fileMapper;
    private final PlatformFileReferenceMapper referenceMapper;
    private final PlatformVideoMapper videoMapper;
    private final PlatformFileStorage storage;
    private final PlatformAccessService accessService;
    private final PlatformAuditLogService auditLogService;

    public PlatformFileService(
            PlatformFileMapper fileMapper,
            PlatformFileReferenceMapper referenceMapper,
            PlatformVideoMapper videoMapper,
            PlatformFileStorage storage,
            PlatformAccessService accessService,
            PlatformAuditLogService auditLogService) {
        this.fileMapper = fileMapper;
        this.referenceMapper = referenceMapper;
        this.videoMapper = videoMapper;
        this.storage = storage;
        this.accessService = accessService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public FileObjectView upload(
            PlatformUserPrincipal principal,
            MultipartFile file,
            String purpose,
            String classIdText,
            Integer versionNo) {
        if ("VIDEO".equalsIgnoreCase(purpose)) {
            throw ApiException.badRequest("VIDEO_REQUIRES_VIDEO_ENDPOINT", "课堂录屏请使用视频上传接口");
        }
        return toView(storeMedia(principal, file, purpose, classIdText, versionNo, null));
    }

    /** 通用存储入口；视频服务在完成教师/管理员校验后以 purpose=VIDEO 调用。 */
    public PlatformFileEntity storeMedia(
            PlatformUserPrincipal principal,
            MultipartFile file,
            String purpose,
            String classIdText,
            Integer versionNo,
            String forcedContentType) {
        String normalizedPurpose = purpose == null ? "" : purpose.trim().toUpperCase();
        if (!PURPOSE.matcher(normalizedPurpose).matches()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "purpose 必须为大写下划线枚举");
        }
        if (accessService.isStudent(principal) && !STUDENT_UPLOAD_PURPOSES.contains(normalizedPurpose)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "PURPOSE_NOT_ALLOWED_FOR_STUDENT",
                    "学生仅可上传交付/提交类文件");
        }
        int normalizedVersion = versionNo == null ? 1 : versionNo;
        if (normalizedVersion < 1) {
            throw ApiException.badRequest("VALIDATION_ERROR", "versionNo 必须为正整数");
        }
        Long classId = null;
        if (classIdText != null && !classIdText.isBlank()) {
            classId = PlatformIds.parse(classIdText, "classId");
            accessService.requireClassExists(classId);
            if (!accessService.isAdmin(principal)) {
                accessService.requireClassAccess(principal, classId);
            }
        }
        String contentType = forcedContentType != null && !forcedContentType.isBlank()
                ? forcedContentType
                : (file.getContentType() == null || file.getContentType().isBlank()
                        ? "application/octet-stream"
                        : file.getContentType());
        PlatformFileStorage.StoredFile stored = storage.store(file);
        PlatformFileEntity entity = new PlatformFileEntity();
        entity.setFileName(normalizeFileName(file.getOriginalFilename()));
        entity.setContentType(contentType);
        entity.setSizeBytes(stored.sizeBytes());
        entity.setPurpose(normalizedPurpose);
        entity.setVersionNo(normalizedVersion);
        entity.setStorageKey(stored.storageKey());
        entity.setClassId(classId);
        entity.setUploadedBy(principal.getAccountId());
        entity.setUploadedAt(PlatformTime.nowUtc());
        entity.setStatus("AVAILABLE");
        try {
            fileMapper.insert(entity);
        } catch (RuntimeException ex) {
            storage.deleteQuietly(stored.storageKey());
            throw ex;
        }
        auditQuietly(principal, "FILE_UPLOAD", String.valueOf(entity.getId()), "SUCCESS",
                "purpose=" + normalizedPurpose + ",classId=" + classId + ",size=" + entity.getSizeBytes());
        return entity;
    }

    public FileObjectView metadata(PlatformUserPrincipal principal, String fileIdText) {
        PlatformFileEntity entity = requireFile(fileIdText);
        requireReadable(principal, entity);
        return toView(entity);
    }

    public List<FileObjectView> listAccessible(PlatformUserPrincipal principal) {
        return accessibleFiles(principal).stream().map(PlatformFileService::toView).toList();
    }

    public FileDownload download(PlatformUserPrincipal principal, String fileIdText) {
        PlatformFileEntity entity = requireFile(fileIdText);
        requireReadable(principal, entity);
        return new FileDownload(toView(entity), storage.resolve(entity.getStorageKey()));
    }

    @Transactional
    public FileReferenceView registerReference(PlatformUserPrincipal principal, FileReferenceRequest request) {
        PlatformFileEntity file = requireFile(request.fileId());
        if (!request.versionNo().equals(file.getVersionNo())) {
            throw ApiException.badRequest("FILE_VERSION_MISMATCH", "引用版本与文件版本不一致");
        }
        requireReadable(principal, file);
        String module = request.module().trim().toLowerCase();
        if (!Set.of("academic", "teaching", "insight", "platform").contains(module)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "module 必须为 academic/teaching/insight/platform");
        }
        PlatformFileReferenceEntity reference = new PlatformFileReferenceEntity();
        reference.setFileId(file.getId());
        reference.setVersionNo(request.versionNo());
        reference.setModule(module);
        reference.setBusinessType(request.businessType().trim());
        reference.setBusinessId(request.businessId().trim());
        reference.setBoundBy(principal.getAccountId());
        reference.setBoundAt(PlatformTime.nowUtc());
        referenceMapper.insert(reference);
        auditQuietly(principal, "FILE_REFERENCE_BOUND", String.valueOf(file.getId()), "SUCCESS",
                "referenceId=" + reference.getId() + ",module=" + module
                        + ",businessType=" + reference.getBusinessType()
                        + ",businessId=" + reference.getBusinessId());
        return new FileReferenceView(
                String.valueOf(reference.getId()),
                String.valueOf(file.getId()),
                reference.getVersionNo(),
                reference.getModule(),
                reference.getBusinessType(),
                reference.getBusinessId(),
                String.valueOf(reference.getBoundBy()),
                PlatformTime.toView(reference.getBoundAt()));
    }

    @Transactional
    public void revokeReference(PlatformUserPrincipal principal, String referenceIdText) {
        Long referenceId = PlatformIds.parse(referenceIdText, "referenceId");
        PlatformFileReferenceEntity reference = referenceMapper.selectById(referenceId);
        if (reference == null) {
            throw ApiException.notFound("FILE_REFERENCE_NOT_FOUND", "未找到该文件引用");
        }
        if (!accessService.isAdmin(principal)
                && !principal.getAccountId().equals(reference.getBoundBy())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FILE_REFERENCE_ACCESS_DENIED", "无权移除该文件引用");
        }
        if (reference.getRevokedAt() == null) {
            reference.setRevokedAt(PlatformTime.nowUtc());
            referenceMapper.updateById(reference);
            auditQuietly(principal, "FILE_REFERENCE_REVOKED", String.valueOf(reference.getFileId()), "SUCCESS",
                    "referenceId=" + reference.getId() + ",module=" + reference.getModule()
                            + ",businessId=" + reference.getBusinessId());
        }
    }

    /** 引用保护下的受控清理：任一生效引用（业务引用或录屏）存在时拒绝清理。 */
    @Transactional
    public FileObjectView cleanup(PlatformUserPrincipal principal, String fileIdText) {
        accessService.requireAdmin(principal);
        Long fileId = PlatformIds.parse(fileIdText, "fileId");
        PlatformFileEntity entity = fileMapper.selectById(fileId);
        if (entity == null || "CLEANED".equals(entity.getStatus())) {
            throw ApiException.notFound("FILE_NOT_FOUND", "未找到该文件");
        }
        Long activeReferences = referenceMapper.selectCount(Wrappers.lambdaQuery(PlatformFileReferenceEntity.class)
                .eq(PlatformFileReferenceEntity::getFileId, fileId)
                .isNull(PlatformFileReferenceEntity::getRevokedAt));
        if (activeReferences != null && activeReferences > 0) {
            auditQuietly(principal, "FILE_CLEANUP", String.valueOf(fileId), "DENIED",
                    "activeReferences=" + activeReferences);
            throw new ApiException(HttpStatus.CONFLICT, "FILE_REFERENCED", "文件仍被业务引用，不能清理");
        }
        Long videoReferences = videoMapper.selectCount(Wrappers.lambdaQuery(PlatformVideoEntity.class)
                .eq(PlatformVideoEntity::getFileId, fileId));
        if (videoReferences != null && videoReferences > 0) {
            auditQuietly(principal, "FILE_CLEANUP", String.valueOf(fileId), "DENIED",
                    "videoReferences=" + videoReferences);
            throw new ApiException(HttpStatus.CONFLICT, "FILE_REFERENCED", "文件仍被录屏使用，不能清理");
        }
        entity.setStatus("CLEANED");
        fileMapper.updateById(entity);
        storage.deleteQuietly(entity.getStorageKey());
        auditQuietly(principal, "FILE_CLEANUP", String.valueOf(fileId), "SUCCESS",
                "fileName=" + entity.getFileName() + ",purpose=" + entity.getPurpose());
        return toView(entity);
    }

    public PlatformFileEntity requireFile(String fileIdText) {
        Long fileId = PlatformIds.parse(fileIdText, "fileId");
        PlatformFileEntity entity = fileMapper.selectById(fileId);
        if (entity == null || "CLEANED".equals(entity.getStatus())) {
            throw ApiException.notFound("FILE_NOT_FOUND", "未找到该文件");
        }
        return entity;
    }

    /**
     * 乙03：作业 FILE 交付项只接受本人上传、用途为 SUBMISSION 且绑定本批班级的文件。
     * 绑定班级是教师按班级范围下载审核的前提；仅记录他人或外班文件编号会被拒绝。
     */
    public PlatformFileEntity requireOwnedSubmissionFile(
            PlatformUserPrincipal principal, String fileIdText, Long classId) {
        PlatformFileEntity entity = requireFile(fileIdText);
        if (!principal.getAccountId().equals(entity.getUploadedBy())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FILE_NOT_OWNED", "只能提交本人上传的文件");
        }
        if (!"SUBMISSION".equals(entity.getPurpose())) {
            throw ApiException.badRequest("FILE_PURPOSE_INVALID", "交付项只接受学习提交类文件");
        }
        if (entity.getClassId() == null || !entity.getClassId().equals(classId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FILE_CLASS_MISMATCH", "文件归属班级与提交批次不一致");
        }
        return entity;
    }

    public boolean canRead(PlatformUserPrincipal principal, PlatformFileEntity entity) {
        if (principal == null) {
            return false;
        }
        if (accessService.isAdmin(principal)) {
            return true;
        }
        if (principal.getAccountId().equals(entity.getUploadedBy())) {
            return true;
        }
        if (entity.getClassId() == null) {
            return false;
        }
        PlatformClassScope scope = accessService.classScope(principal);
        if (!scope.covers(entity.getClassId())) {
            return false;
        }
        if (accessService.isTeacher(principal)) {
            return true;
        }
        return accessService.isStudent(principal) && STUDENT_CLASS_PURPOSES.contains(entity.getPurpose());
    }

    private void requireReadable(PlatformUserPrincipal principal, PlatformFileEntity entity) {
        if (!canRead(principal, entity)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FILE_ACCESS_DENIED", "无权访问该文件");
        }
    }

    /** 返回当前身份可访问的文件：自己的上传，以及教师/学生班级范围内的文件。 */
    public List<PlatformFileEntity> accessibleFiles(PlatformUserPrincipal principal) {
        if (accessService.isAdmin(principal)) {
            return fileMapper.selectList(Wrappers.lambdaQuery(PlatformFileEntity.class)
                    .ne(PlatformFileEntity::getStatus, "CLEANED")
                    .orderByDesc(PlatformFileEntity::getUploadedAt)
                    .orderByDesc(PlatformFileEntity::getId));
        }
        Long accountId = principal.getAccountId();
        PlatformClassScope scope = accessService.classScope(principal);
        LambdaQueryWrapper<PlatformFileEntity> query = Wrappers.lambdaQuery();
        query.ne(PlatformFileEntity::getStatus, "CLEANED");
        if (accessService.isTeacher(principal)) {
            query.and(wrapper -> {
                wrapper.eq(PlatformFileEntity::getUploadedBy, accountId);
                if (!scope.classIds().isEmpty()) {
                    wrapper.or(inner -> inner.in(PlatformFileEntity::getClassId, scope.classIds()));
                }
            });
        } else if (accessService.isStudent(principal) && !scope.classIds().isEmpty()) {
            query.and(wrapper -> {
                wrapper.eq(PlatformFileEntity::getUploadedBy, accountId);
                wrapper.or(inner -> inner
                        .in(PlatformFileEntity::getClassId, scope.classIds())
                        .in(PlatformFileEntity::getPurpose, STUDENT_CLASS_PURPOSES));
            });
        } else {
            query.eq(PlatformFileEntity::getUploadedBy, accountId);
        }
        query.orderByDesc(PlatformFileEntity::getUploadedAt).orderByDesc(PlatformFileEntity::getId);
        return fileMapper.selectList(query);
    }

    private void auditQuietly(
            PlatformUserPrincipal principal, String action, String targetId, String result, String detail) {
        try {
            auditLogService.record(
                    principal == null ? null : principal.getAccountId(),
                    principal == null ? null : principal.getUsername(),
                    action,
                    "FILE",
                    targetId,
                    result,
                    detail);
        } catch (RuntimeException ex) {
            log.warn("audit log write failed: action={}, targetId={}", action, targetId, ex);
        }
    }

    private static String normalizeFileName(String rawName) {
        String name = rawName == null ? "" : rawName.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        if (name.isEmpty()) {
            name = "file";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    public static FileObjectView toView(PlatformFileEntity entity) {
        return new FileObjectView(
                String.valueOf(entity.getId()),
                entity.getFileName(),
                entity.getContentType(),
                entity.getSizeBytes() == null ? 0 : entity.getSizeBytes(),
                entity.getPurpose(),
                entity.getVersionNo() == null ? 1 : entity.getVersionNo(),
                entity.getClassId() == null ? null : String.valueOf(entity.getClassId()),
                String.valueOf(entity.getUploadedBy()),
                PlatformTime.toView(entity.getUploadedAt()),
                entity.getStatus());
    }

    public record FileDownload(FileObjectView metadata, Path path) {
    }
}
