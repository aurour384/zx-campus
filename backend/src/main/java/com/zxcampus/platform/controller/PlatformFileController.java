package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.FileObjectView;
import com.zxcampus.platform.dto.FileReferenceRequest;
import com.zxcampus.platform.dto.FileReferenceView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformFileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "platform-文件", description = "丁05 · SYS06/SYS07/SYS08 上传、引用与授权下载")
public class PlatformFileController {

    private final PlatformFileService service;

    public PlatformFileController(PlatformFileService service) {
        this.service = service;
    }

    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传文件；用途枚举、可选班级范围与版本号由服务端校验")
    public ResponseEntity<FileObjectView> upload(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam("purpose") String purpose,
            @RequestParam(value = "classId", required = false) String classId,
            @RequestParam(value = "versionNo", required = false) Integer versionNo) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.upload(principal, file, purpose, classId, versionNo));
    }

    @GetMapping("/files")
    @Operation(summary = "当前身份可访问的文件列表")
    public List<FileObjectView> list(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listAccessible(principal);
    }

    @GetMapping("/files/{fileId}")
    @Operation(summary = "文件元信息")
    public FileObjectView metadata(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String fileId) {
        return service.metadata(principal, fileId);
    }

    @GetMapping("/files/{fileId}/content")
    @Operation(summary = "授权下载文件；每次下载重新校验当前会话的班级与归属")
    public ResponseEntity<FileSystemResource> download(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String fileId) {
        PlatformFileService.FileDownload download = service.download(principal, fileId);
        FileObjectView metadata = download.metadata();
        return ResponseEntity.ok()
                .contentType(mediaType(metadata.contentType()))
                .contentLength(metadata.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(metadata.fileName(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(new FileSystemResource(download.path()));
    }

    @PostMapping("/file-references")
    @Operation(summary = "登记业务对象对文件的引用；引用存在时文件不可清理")
    public ResponseEntity<FileReferenceView> registerReference(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody FileReferenceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.registerReference(principal, request));
    }

    @DeleteMapping("/file-references/{referenceId}")
    @Operation(summary = "移除业务对文件的引用（管理员或登记人）")
    public ResponseEntity<Void> revokeReference(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String referenceId) {
        service.revokeReference(principal, referenceId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/files/{fileId}")
    @Operation(summary = "受控清理文件：仍被业务引用或录屏使用时拒绝；仅管理员")
    public FileObjectView cleanup(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String fileId) {
        return service.cleanup(principal, fileId);
    }

    private static MediaType mediaType(String contentType) {
        try {
            return contentType == null || contentType.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
