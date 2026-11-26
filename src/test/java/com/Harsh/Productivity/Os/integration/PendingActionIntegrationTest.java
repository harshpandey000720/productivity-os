package com.Harsh.Productivity.Os.integration;
import com.Harsh.Productivity.Os.ai.action.ActionType;
import com.Harsh.Productivity.Os.ai.action.PendingAction;
import com.Harsh.Productivity.Os.ai.action.PendingActionService;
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
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class PendingActionIntegrationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TaskRepository taskRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PendingActionService pendingActionService;
    @BeforeEach
    void cleanDatabase(){
        taskRepository.deleteAll();
        userRepository.deleteAll();
    }
    private String getToken(String email)throws Exception{
        RegisterRequest register=new RegisterRequest();
        register.setName("Action User");
        register.setEmail(email);
        register.setPassword("password");
        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(register))).andExpect(status().isOk());
        LoginRequest login=new LoginRequest();
        login.setEmail(email);
        login.setPassword("password");
        MvcResult result=mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(login))).andExpect(status().isOk()).andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(),AuthResponse.class).getMessage();
    }
    private PendingAction proposeCreate(String owner,String title){
        return pendingActionService.propose(owner,ActionType.CREATE_TASK,Map.of("title",title,"description","","priority","HIGH","deadline","2029-09-01"),"Create task \""+title+"\"");
    }
    @Test
    void nothingIsWrittenUntilTheUserConfirms() throws Exception{
        String token = getToken("action_a1@gmail.com");
        PendingAction p=proposeCreate("action_a1@gmail.com","Prepare slides");
        assertEquals(0,taskRepository.count());
        mockMvc.perform(post("/api/ai/actions/"+p.id()+"/confirm").header("Authorization","Bearer "+token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.alreadyConfirmed").value("false"));
        assertEquals(1,taskRepository.count());
        assertEquals("Prepare slides",taskRepository.findAll().get(0).getTitle());
    }
    @Test
    void confirmingTwiceCreatesOnlyOneTask() throws Exception{
        String token = getToken("action_a2@gmail.com");
        PendingAction p = proposeCreate("action_a2@gmail.com", "Only once");
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyConfirmed").value(true));
        assertEquals(1, taskRepository.count());
    }
    @Test
    void anotherUserCannotConfirmOrCancelMyActions() throws Exception{
        String alice = getToken("action_a3@gmail.com");
        String bob = getToken("action_b3@gmail.com");
        PendingAction p = proposeCreate("action_a3@gmail.com", "Alice's task");
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/confirm").header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/cancel").header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
        assertEquals(0, taskRepository.count());
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/confirm").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk());
    }
    @Test
    void confirmingWithoutAJwtIsRejected() throws Exception{
        PendingAction p=proposeCreate("action_a4@gmail.com","Nobody");
        mockMvc.perform(post("/api/ai/actions"+p.id()+"/confirm")).andExpect(status().is4xxClientError());
        assertEquals(0,taskRepository.count());
    }
    @Test
    void aCancelledActionCanNeverBeConfirmed() throws Exception{
        String token=getToken("action_a5@gmail.com");
        PendingAction p=proposeCreate("action_a5@gmail.com","Changed my mind");
        mockMvc.perform(post("/api/ai/actions/"+p.id()+"/cancel").header("Authorization","Bearer "+token))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
        assertEquals(0,taskRepository.count());
    }
    @Test
    void listShowsOnlyMyPendingActions() throws Exception{
        String alice=getToken("action_a6@gmail.com");
        getToken("action_b6@gmail.com");
        proposeCreate("action_a6@gmail.com","First");
        proposeCreate("action_a6@gmail.com", "Second");
        proposeCreate("action_b6@gmail.com", "Bob's");
        mockMvc.perform(get("/api/ai/actions").header("Authorization","Bearer "+alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }
    @Test
    void ifTheTaskAppearedMeanwhileConfirmIsRejectedAndNothingIsDuplicated()throws Exception{
        String token=getToken("action_a7@gmail.com");
        PendingAction p=proposeCreate("action_a7@gmail.com","Race condition");
        Task same=new Task();
        same.setTitle("Race condition");
        same.setStatus("TODO");
        same.setPriority("HIGH");
        same.setDeadline(LocalDate.of(2029,9,1));
        mockMvc.perform(post("/Tasks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(same)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/ai/actions/" + p.id() + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(content().string("Task already exists"));
        assertEquals(1,taskRepository.count());
    }
}