package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.VideoView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformVideoService;
import com.zxcampus.platform.support.BoundedInputStream;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "platform-录屏", description = "丁06 · T10/S04 录屏上传、场次绑定与授权回看")
public class PlatformVideoController {

    private final PlatformVideoService service;

    public PlatformVideoController(PlatformVideoService service) {
        this.service = service;
    }

    @PostMapping(value = "/videos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "教师上传课堂录屏并绑定场次与班级")
    public ResponseEntity<VideoView> upload(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestPart("file") MultipartFile file,
            @RequestParam("sessionId") String sessionId,
            @RequestParam("classId") String classId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.upload(principal, file, sessionId, classId));
    }

    @GetMapping("/videos")
    @Operation(summary = "当前身份可回看的录屏列表")
    public List<VideoView> list(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listAccessible(principal);
    }

    @GetMapping("/videos/{videoId}")
    @Operation(summary = "录屏元信息与转写/评价状态")
    public VideoView metadata(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String videoId) {
        return service.metadata(principal, videoId);
    }

    @GetMapping("/videos/{videoId}/content")
    @Operation(summary = "授权播放录屏，支持 HTTP Range；转写失败不影响播放")
    public ResponseEntity<?> content(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String videoId,
            @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader) throws IOException {
        PlatformVideoService.VideoPlayback playback = service.playback(principal, videoId);
        Path path = playback.path();
        long size = Files.size(path);
        MediaType mediaType = mediaType(playback.file().getContentType());
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(playback.file().getFileName(), StandardCharsets.UTF_8)
                .build();
        long start = 0;
        long end = size - 1;
        boolean partial = false;
        if (rangeHeader != null && !rangeHeader.isBlank()) {
            try {
                List<HttpRange> ranges = HttpRange.parseRanges(rangeHeader);
                if (ranges.size() != 1) {
                    throw new IllegalArgumentException("multiple ranges are not supported");
                }
                HttpRange range = ranges.get(0);
                start = range.getRangeStart(size);
                end = Math.min(range.getRangeEnd(size), size - 1);
                if (start < 0 || start >= size || end < start) {
                    throw new IllegalArgumentException("range out of bounds");
                }
                partial = true;
            } catch (IllegalArgumentException ex) {
                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */" + size)
                        .build();
            }
        }
        long length = end - start + 1;
        InputStream input = Files.newInputStream(path);
        input.skipNBytes(start);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(partial ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK)
                .contentType(mediaType)
                .contentLength(length)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString());
        if (partial) {
            builder.header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + size);
        }
        return builder.body(new InputStreamResource(new BoundedInputStream(input, length)));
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
