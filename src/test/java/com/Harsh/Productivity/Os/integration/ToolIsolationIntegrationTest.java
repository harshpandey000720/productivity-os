package com.Harsh.Productivity.Os.integration;
import com.Harsh.Productivity.Os.ai.tools.TaskActionTools;
import com.Harsh.Productivity.Os.ai.tools.TaskListResult;
import com.Harsh.Productivity.Os.ai.tools.TaskQueryTools;
import com.Harsh.Productivity.Os.ai.tools.TaskView;
import com.Harsh.Productivity.Os.ai.tools.VisibleToolException;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest
@AutoConfigureMockMvc
class ToolIsolationIntegrationTest {
    private static final String ALICE = "tool_alice@gmail.com";
    private static final String BOB = "tool_bob@gmail.com";
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private TaskQueryTools queryTools;
    @Autowired private TaskActionTools actionTools;
    @Autowired private PlatformTransactionManager transactionManager;
    @BeforeEach
    void cleanDatabase() {
        taskRepository.deleteAll();
        userRepository.deleteAll();
    }
    private String getToken(String email) throws Exception {
        RegisterRequest register = new RegisterRequest();
        register.setName("Tool User");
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
    private int createTask(String token, String title) throws Exception {
        Task task = new Task();
        task.setTitle(title);
        task.setDescription("details");
        task.setStatus("TODO");
        task.setPriority("LOW");
        task.setDeadline(LocalDate.of(2029, 9, 1));
        MvcResult result = mockMvc.perform(post("/Tasks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(task)))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), Task.class).getId();
    }
    /** Runs a tool as the given user, inside a transaction so lazy task collections can load like they do in a request. */
    private <T> T asUser(String email, Supplier<T> action) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(email, null, List.of()));
        try {
            return new TransactionTemplate(transactionManager).execute(status -> action.get());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
    @Test
    void aToolOnlyEverSeesTheSignedInUsersTasks() throws Exception {
        String alice = getToken(ALICE);
        String bob = getToken(BOB);
        createTask(alice, "Alice secret plan");
        createTask(bob, "Bob groceries");

        TaskListResult forBob = asUser(BOB, () -> queryTools.getMyTasks(null, null));

        assertEquals(List.of("Bob groceries"), forBob.tasks().stream().map(TaskView::title).toList());
    }
    @Test
    void aUserCannotProposeChangesToSomeoneElsesTask() throws Exception {
        String alice = getToken(ALICE);
        getToken(BOB);
        int aliceTaskId = createTask(alice, "Alice secret plan");
        VisibleToolException ex = assertThrows(VisibleToolException.class,
                () -> asUser(BOB, () -> actionTools.proposeUpdateTask(aliceTaskId, "DONE", null, null)));
        assertFalse(ex.getMessage().contains("Alice"));
        assertThrows(VisibleToolException.class, () -> asUser(BOB, () -> actionTools.suggestPriority(aliceTaskId)));
        assertEquals("TODO", taskRepository.findById(aliceTaskId).orElseThrow().getStatus());
    }
}