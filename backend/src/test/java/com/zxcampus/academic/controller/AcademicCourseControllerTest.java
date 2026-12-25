package com.zxcampus.academic.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zxcampus.academic.dto.CourseDraftView;
import com.zxcampus.academic.dto.CoursePublicationView;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.DraftReviewView;
import com.zxcampus.academic.dto.OutlineImportView;
import com.zxcampus.academic.service.AcademicCourseDraftService;
import com.zxcampus.academic.service.AcademicCourseService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AcademicCourseController.class)
@AutoConfigureMockMvc(addFilters = false)
class AcademicCourseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademicCourseService service;

    @MockitoBean
    private AcademicCourseDraftService draftService;

    @Test
    void createCourseVersionReturns201WithStringId() throws Exception {
        when(service.createCourseVersion(any())).thenReturn(
                new CourseVersionView("4001", "4001", "旧版", "DRAFT", null));

        mockMvc.perform(post("/api/v1/academic/course-versions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionCode\":\"4001\",\"name\":\"旧版\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.courseVersionId").value("4001"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void blankVersionCodeReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/academic/course-versions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionCode\":\" \",\"name\":\"旧版\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void publishReturnsPublicationSummary() throws Exception {
        when(service.publishCourseVersion("4001")).thenReturn(
                new CoursePublicationView("4001", "4001", "旧版", 1, 1, 1, 2, 10, null));

        mockMvc.perform(post("/api/v1/academic/course-versions/4001/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonCount").value(2))
                .andExpect(jsonPath("$.totalHours").value(10));
    }

    @Test
    void listVersionsReturnsArray() throws Exception {
        when(service.listCourseVersions()).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/academic/course-versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void importIgnoresExtraSourceColumnsAndReturnsCounts() throws Exception {
        when(service.importOutlineItems(any(), any())).thenReturn(new OutlineImportView(1, 1, List.of("阶段一"), List.of()));

        mockMvc.perform(post("/api/v1/academic/course-versions/4001/outline-items/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rows\":[{\"level\":\"STAGE\",\"name\":\"阶段一\",\"standardHours\":2,"
                                + "\"owner\":\"张三\",\"plannedAt\":\"2026-12-24\",\"progress\":50}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.skipped").value(1));
    }

    @Test
    void exportPassesFilterParams() throws Exception {
        when(service.exportOutlineItems("4001", "vue", "LESSON", "ACTIVE", true)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/academic/course-versions/4001/outline-items/export")
                        .param("keyword", "vue").param("level", "LESSON")
                        .param("status", "ACTIVE").param("aiReviewed", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void generateCourseDraftReturns201WithSimulatedFlag() throws Exception {
        when(draftService.generateCourseDraft(any())).thenReturn(
                new CourseDraftView("9501", "9501-v1", "1", "9", true, 1, List.of()));

        mockMvc.perform(post("/api/v1/academic/course-versions/drafts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionCode\":\"9501-v1\",\"name\":\"Web 全栈课程\",\"initiatorId\":\"2001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invocationId").value("1"))
                .andExpect(jsonPath("$.simulated").value(true))
                .andExpect(jsonPath("$.unreviewedCount").value(1));
    }

    @Test
    void reviewDraftMarksReviewedAndCanPublish() throws Exception {
        when(draftService.reviewDraft(eq("9501"), any())).thenReturn(
                new DraftReviewView("9501", 1, 0, true));

        mockMvc.perform(post("/api/v1/academic/course-versions/9501/draft-review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemIds\":[\"4\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canPublish").value(true));
    }
}
