package com.zxcampus.academic.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zxcampus.academic.dto.AcademicResourceViews.ResourceDeliveryView;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceView;
import com.zxcampus.academic.service.AcademicResourceService;
import com.zxcampus.common.security.SecurityConfig;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AcademicResourceController.class)
@Import(SecurityConfig.class)
@AutoConfigureMockMvc(addFilters = false)
class AcademicResourceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademicResourceService service;

    @Test
    void createResourceReturns201() throws Exception {
        when(service.createResource(any())).thenReturn(new ResourceView("9001", "RES-01", "项目库一", null, "ACTIVE"));

        mockMvc.perform(post("/api/v1/academic/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resourceCode\":\"RES-01\",\"name\":\"项目库一\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resourceId").value("9001"));
    }

    @Test
    void deliverReturnsSnapshot() throws Exception {
        when(service.deliver(any(), any())).thenReturn(new ResourceDeliveryView(
                "9201", "9101", "项目库一", 1, null, "清单 v1", "3",
                "1001", "2001", null, null, "DELIVERED", LocalDateTime.now()));

        mockMvc.perform(post("/api/v1/academic/resources/deliveries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resourceVersionId\":\"9101\",\"classId\":\"1001\",\"teacherId\":\"2001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.checklist").value("清单 v1"))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    void listDeliveriesReturnsArray() throws Exception {
        when(service.listDeliveries(any())).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/academic/resources/deliveries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
