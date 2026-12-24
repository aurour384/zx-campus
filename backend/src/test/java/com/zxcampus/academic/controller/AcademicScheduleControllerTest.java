package com.zxcampus.academic.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zxcampus.academic.dto.SessionView;
import com.zxcampus.academic.service.AcademicScheduleService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AcademicScheduleController.class)
@AutoConfigureMockMvc(addFilters = false)
class AcademicScheduleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademicScheduleService service;

    @Test
    void createSessionReturns201WithStringId() throws Exception {
        when(service.createSession(any())).thenReturn(new SessionView(
                "5001", "1", "1001", "2001", "10", "A101",
                LocalDate.of(2026, 12, 24), LocalTime.of(9, 0), LocalTime.of(10, 0), "SCHEDULED"));

        mockMvc.perform(post("/api/v1/academic/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" +
                                "\"trainingPlanId\":\"1\",\"outlineItemId\":\"10\",\"teacherId\":\"2001\"," +
                                "\"classroom\":\"A101\",\"sessionDate\":\"2026-12-24\"," +
                                "\"startTime\":\"09:00:00\",\"endTime\":\"10:00:00\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").value("5001"))
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
    }

    @Test
    void blankClassroomReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/academic/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" +
                                "\"trainingPlanId\":\"1\",\"outlineItemId\":\"10\",\"teacherId\":\"2001\"," +
                                "\"classroom\":\" \",\"sessionDate\":\"2026-12-24\"," +
                                "\"startTime\":\"09:00:00\",\"endTime\":\"10:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void listSessionsReturnsArray() throws Exception {
        when(service.listSessions(null)).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/academic/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
