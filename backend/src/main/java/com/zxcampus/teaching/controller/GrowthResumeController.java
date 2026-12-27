package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.GrowthResumeView;
import com.zxcampus.teaching.service.GrowthResumeService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teaching")
public class GrowthResumeController {

    private final GrowthResumeService service;

    public GrowthResumeController(GrowthResumeService service) {
        this.service = service;
    }

    /** 乙05：学生查看本人成长履历（进度与已提交作品并列）。 */
    @GetMapping("/growth-records/me")
    public GrowthResumeView mine(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.myResume(principal);
    }

    /** 乙05：教师按班级范围、管理员全量查看指定学生的成长履历。 */
    @GetMapping("/growth-records")
    public GrowthResumeView byStudent(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam String studentId) {
        return service.resume(principal, studentId);
    }
}
