package com.Harsh.Productivity.Os.integration;

import com.Harsh.Productivity.Os.dto.AuthResponse;
import com.Harsh.Productivity.Os.dto.LoginRequest;
import com.Harsh.Productivity.Os.dto.RegisterRequest;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.repository.TaskRepository;
import com.Harsh.Productivity.Os.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ActuatorMetricsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private TaskRepository taskRepository;

    @BeforeEach
    void cleanDatabase() {
        taskRepository.deleteAll();
        userRepository.deleteAll();
    }

    private String getToken(String email) throws Exception {
        RegisterRequest register = new RegisterRequest();
        register.setName("Metrics User");
        register.setEmail(email);
        register.setPassword("password");
        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(register))).andExpect(status().isOk());
        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("password");
        MvcResult result = mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login))).andExpect(status().isOk()).andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class).getMessage();
    }

    @Test
    void actuatorRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().is4xxClientError());
    }

    @Test
    void onlyHealthAndMetricsAreExposed() throws Exception {
        String token = getToken("act_expose@gmail.com");
        mockMvc.perform(get("/actuator/health").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/metrics").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/env").header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/heapdump").header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
    }

    @Test
    void aiCallsAreMeasuredAndReadableThroughTheMetricsEndpoint() throws Exception {
        String token = getToken("act_metrics@gmail.com");
        Task task = new Task();
        task.setTitle("Old report");
        task.setStatus("TODO");
        task.setPriority("HIGH");
        task.setDeadline(LocalDate.of(2020, 1, 1));
        mockMvc.perform(post("/Tasks").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(task))).andExpect(status().isCreated());

        mockMvc.perform(post("/api/ai/assistant").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"What tasks are overdue?\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.degraded").value(true));

        mockMvc.perform(get("/actuator/metrics/ai.gateway.call").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("ai.gateway.call"));
        mockMvc.perform(get("/actuator/metrics/ai.assistant.requests?tag=outcome:degraded").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.measurements[0].value", greaterThanOrEqualTo(1.0)));
    }

    @Test
    void everyResponseCarriesACorrelationId() throws Exception {
        mockMvc.perform(get("/Tasks")).andExpect(header().exists("X-Correlation-Id"));
        mockMvc.perform(get("/Tasks").header("X-Correlation-Id", "test-correlation-1234"))
                .andExpect(header().string("X-Correlation-Id", "test-correlation-1234"));
    }
}