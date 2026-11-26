package com.Harsh.Productivity.Os.integration;
import com.Harsh.Productivity.Os.dto.AuthResponse;
import com.Harsh.Productivity.Os.dto.LoginRequest;
import com.Harsh.Productivity.Os.dto.RegisterRequest;
import com.Harsh.Productivity.Os.repository.TaskRepository;
import com.Harsh.Productivity.Os.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "ai.security.rate-limit.max-requests=3")
class AiSecurityIntegrationTest {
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
        register.setName("Security User");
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
    void aGarbageBearerTokenIsRejectedNotACrash() throws Exception {
        mockMvc.perform(get("/Tasks").header("Authorization", "Bearer not.a.real.token"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/Tasks").header("Authorization", "Bearer "))
                .andExpect(status().is4xxClientError());
    }
    @Test
    void aValidTokenForADeletedUserIsRejectedNotACrash() throws Exception {
        String token = getToken("sec_deleted@gmail.com");
        taskRepository.deleteAll();
        userRepository.deleteAll();
        mockMvc.perform(get("/Tasks").header("Authorization", "Bearer " + token))
                .andExpect(status().is4xxClientError());
    }
    @Test
    void aiEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(post("/api/ai/assistant").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\"}")).andExpect(status().is4xxClientError());
        mockMvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"hello\"}")).andExpect(status().is4xxClientError());
    }
    @Test
    void theAssistantIsRateLimitedPerUser() throws Exception {
        String alice = getToken("sec_rate_a@gmail.com");
        String bob = getToken("sec_rate_b@gmail.com");
        for (int i = 0; i < 3; i++) {   // no providers are configured in tests, so these return 5xx quickly: never 429
            mockMvc.perform(post("/api/ai/assistant").header("Authorization", "Bearer " + alice)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hello\"}"))
                    .andExpect(status().is5xxServerError());
        }
        mockMvc.perform(post("/api/ai/assistant").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hello\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        mockMvc.perform(post("/api/ai/assistant").header("Authorization", "Bearer " + bob)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hello\"}"))
                .andExpect(status().is5xxServerError());   // another user is unaffected
    }
}