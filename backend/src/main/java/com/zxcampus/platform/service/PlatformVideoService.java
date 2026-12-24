package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.VideoView;
import com.zxcampus.platform.entity.PlatformFileEntity;
import com.zxcampus.platform.entity.PlatformVideoEntity;
import com.zxcampus.platform.mapper.PlatformVideoMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformFileStorage;
import com.zxcampus.platform.support.PlatformIds;
import com.zxcampus.platform.support.PlatformTime;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 丁06（D2）：录屏上传、绑定场次与班级、授权回看。转写失败不阻断已有视频播放。 */
@Service
public class PlatformVideoService {

    private final PlatformFileService fileService;
    private final PlatformVideoMapper videoMapper;
    private final PlatformAccessService accessService;
    private final PlatformFileStorage storage;

    public PlatformVideoService(
            PlatformFileService fileService,
            PlatformVideoMapper videoMapper,
            PlatformAccessService accessService,
            PlatformFileStorage storage) {
        this.fileService = fileService;
        this.videoMapper = videoMapper;
        this.accessService = accessService;
        this.storage = storage;
    }

    @Transactional
    public VideoView upload(
            PlatformUserPrincipal principal,
            MultipartFile file,
            String sessionIdText,
            String classIdText) {
        accessService.requireAdminOrTeacher(principal);
        Long sessionId = PlatformIds.parse(sessionIdText, "sessionId");
        Long classId = PlatformIds.parse(classIdText, "classId");
        accessService.requireClassExists(classId);
        if (!accessService.isAdmin(principal)) {
            accessService.requireClassAccess(principal, classId);
        }
        accessService.requireSessionForClass(sessionId, classId);
        String contentType = videoContentType(file);
        PlatformFileEntity stored = fileService.storeMedia(
                principal, file, "VIDEO", String.valueOf(classId), 1, contentType);
        PlatformVideoEntity video = new PlatformVideoEntity();
        video.setFileId(stored.getId());
        video.setSessionId(sessionId);
        video.setClassId(classId);
        video.setUploadedBy(principal.getAccountId());
        video.setStatus("UPLOADED");
        video.setTranscriptStatus("PENDING");
        video.setEvaluationStatus("NONE");
        LocalDateTime now = PlatformTime.nowUtc();
        video.setCreatedAt(now);
        video.setUpdatedAt(now);
        try {
            videoMapper.insert(video);
        } catch (RuntimeException ex) {
            storage.deleteQuietly(stored.getStorageKey());
            throw ex;
        }
        return toView(video);
    }

    public List<VideoView> listAccessible(PlatformUserPrincipal principal) {
        PlatformClassScope scope = accessService.classScope(principal);
        if (accessService.isAdmin(principal)) {
            return videoMapper.selectList(Wrappers.lambdaQuery(PlatformVideoEntity.class)
                    .orderByDesc(PlatformVideoEntity::getCreatedAt)
                    .orderByDesc(PlatformVideoEntity::getId))
                    .stream().map(PlatformVideoService::toView).toList();
        }
        Long accountId = principal.getAccountId();
        var query = Wrappers.lambdaQuery(PlatformVideoEntity.class);
        if (scope.classIds().isEmpty()) {
            query.eq(PlatformVideoEntity::getUploadedBy, accountId);
        } else {
            query.and(wrapper -> wrapper
                    .in(PlatformVideoEntity::getClassId, scope.classIds())
                    .or()
                    .eq(PlatformVideoEntity::getUploadedBy, accountId));
        }
        query.orderByDesc(PlatformVideoEntity::getCreatedAt).orderByDesc(PlatformVideoEntity::getId);
        return videoMapper.selectList(query).stream().map(PlatformVideoService::toView).toList();
    }

    public VideoView metadata(PlatformUserPrincipal principal, String videoIdText) {
        PlatformVideoEntity video = requireVideo(videoIdText);
        requireViewable(principal, video);
        return toView(video);
    }

    public VideoPlayback playback(PlatformUserPrincipal principal, String videoIdText) {
        PlatformVideoEntity video = requireVideo(videoIdText);
        requireViewable(principal, video);
        PlatformFileEntity file = fileService.requireFile(String.valueOf(video.getFileId()));
        Path path = storage.resolve(file.getStorageKey());
        return new VideoPlayback(toView(video), file, path);
    }

    public PlatformVideoEntity requireVideo(String videoIdText) {
        Long videoId = PlatformIds.parse(videoIdText, "videoId");
        PlatformVideoEntity video = videoMapper.selectById(videoId);
        if (video == null) {
            throw ApiException.notFound("VIDEO_NOT_FOUND", "未找到该录屏");
        }
        return video;
    }

    public boolean canView(PlatformUserPrincipal principal, PlatformVideoEntity video) {
        if (principal == null) {
            return false;
        }
        if (accessService.isAdmin(principal) || principal.getAccountId().equals(video.getUploadedBy())) {
            return true;
        }
        return accessService.classScope(principal).covers(video.getClassId());
    }

    private void requireViewable(PlatformUserPrincipal principal, PlatformVideoEntity video) {
        if (!canView(principal, video)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "VIDEO_ACCESS_DENIED", "无权回看该录屏");
        }
    }

    private static String videoContentType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("video/")) {
            return contentType;
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (name.endsWith(".mp4")) {
            return "video/mp4";
        }
        if (name.endsWith(".webm")) {
            return "video/webm";
        }
        throw ApiException.badRequest("INVALID_VIDEO_TYPE", "仅支持视频文件上传");
    }

    public static VideoView toView(PlatformVideoEntity video) {
        return new VideoView(
                String.valueOf(video.getId()),
                String.valueOf(video.getFileId()),
                String.valueOf(video.getSessionId()),
                String.valueOf(video.getClassId()),
                video.getStatus(),
                video.getTranscriptStatus(),
                video.getEvaluationStatus(),
                String.valueOf(video.getUploadedBy()),
                PlatformTime.toView(video.getCreatedAt()));
    }

    public record VideoPlayback(VideoView metadata, PlatformFileEntity file, Path path) {
    }
}
