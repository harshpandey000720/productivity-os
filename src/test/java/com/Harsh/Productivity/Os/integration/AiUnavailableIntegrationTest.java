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

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AiUnavailableIntegrationTest {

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
        register.setName("Outage User");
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

    private void createTask(String token, String title, LocalDate deadline) throws Exception {
        Task task = new Task();
        task.setTitle(title);
        task.setStatus("TODO");
        task.setPriority("HIGH");
        task.setDeadline(deadline);
        mockMvc.perform(post("/Tasks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(task)))
                .andExpect(status().isCreated());
    }

    @Test
    void taskCrudKeepsWorkingWhileTheAiIsDown() throws Exception {
        String token = getToken("down_crud@gmail.com");
        createTask(token, "Works without AI", LocalDate.of(2029, 9, 1));

        mockMvc.perform(get("/Tasks").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Works without AI"));
        assertEquals(1, taskRepository.count());
    }

    @Test
    void simpleReadQuestionsAreAnsweredByRulesAndLabelledAsSuch() throws Exception {
        String token = getToken("down_read@gmail.com");
        createTask(token, "Old report", LocalDate.of(2020, 1, 1));

        mockMvc.perform(post("/api/ai/assistant").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"What tasks are overdue?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.degraded").value(true))
                .andExpect(jsonPath("$.answer").value(containsString("Old report")))
                .andExpect(jsonPath("$.answer").value(containsString("simple rules")));
    }

    @Test
    void everythingElseGetsAControlledServiceUnavailable() throws Exception {
        String token = getToken("down_other@gmail.com");

        mockMvc.perform(post("/api/ai/assistant").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Create a task called x due tomorrow\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error").value("AI_UNAVAILABLE"));
        assertEquals(0, taskRepository.count());   // an outage never turns into a write
    }
}