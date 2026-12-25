package com.zxcampus.academic.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.dto.TeacherView;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.academic.service.AcademicHandoverService;
import com.zxcampus.academic.service.AcademicScopeService;
import com.zxcampus.common.security.SecurityConfig;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AcademicDirectoryController.class)
@Import(SecurityConfig.class)
@AutoConfigureMockMvc(addFilters = false)
class AcademicDirectoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademicDirectoryService service;

    @MockitoBean
    private AcademicScopeService scopeService;

    @MockitoBean
    private AcademicHandoverService handoverService;

    @Test
    void createTeacherReturns201WithStringId() throws Exception {
        when(service.createTeacher(any())).thenReturn(
                new TeacherView("2001", "T2001", "张豪", "2001", "Web 全栈", "讲师", null, null, "ACTIVE"));

        mockMvc.perform(post("/api/v1/academic/teachers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeNo\":\"T2001\",\"name\":\"张豪\",\"accountId\":\"2001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.teacherId").value("2001"))
                .andExpect(jsonPath("$.employeeNo").value("T2001"));
    }

    @Test
    void createTeacherWithBlankEmployeeNoReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/academic/teachers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeNo\":\"  \",\"name\":\"张豪\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void getRosterReturnsClassAndStudents() throws Exception {
        ClassView classView = new ClassView("1001", "ZX-2026-A", "知行课堂-2026春-软件1班", "2001", "4001", "ACTIVE");
        when(scopeService.getScopedRoster(nullable(PlatformUserPrincipal.class), eq("1001")))
                .thenReturn(new RosterView(classView, null, List.of()));

        mockMvc.perform(get("/api/v1/academic/classes/1001/roster"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classInfo.classId").value("1001"))
                .andExpect(jsonPath("$.students").isArray());
    }

    @Test
    void handoverReturnsTransferredAndPreservedCounts() throws Exception {
        when(handoverService.handover(eq("2001"), any())).thenReturn(
                new com.zxcampus.academic.dto.TeacherHandoverView(
                        "2001", "张豪", "2002", "接任老师", "岗位调整",
                        List.of("1001"), List.of("11"), List.of(), List.of("7"), List.of("3"),
                        4, 2, 1));

        mockMvc.perform(post("/api/v1/academic/teachers/2001/handover")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"successorTeacherId\":\"2002\",\"reason\":\"岗位调整\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferredClassIds[0]").value("1001"))
                .andExpect(jsonPath("$.preservedSessionCount").value(4))
                .andExpect(jsonPath("$.preservedReviewCount").value(2));
    }
}
