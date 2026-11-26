package com.Harsh.Productivity.Os.ai.assistant;
import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.config.AiReliabilityProperties;
import com.Harsh.Productivity.Os.ai.dto.AssistantResponse;
import com.Harsh.Productivity.Os.ai.dto.PendingActionView;
import com.Harsh.Productivity.Os.ai.exception.AiResponseException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.observability.AiMetrics;
import com.Harsh.Productivity.Os.ai.security.AssistantOutputGuard;
import com.Harsh.Productivity.Os.ai.security.AuthenticatedUser;
import dev.langchain4j.service.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
@Service
public class AssistantService {
    static final String OFFLINE_NOTICE =
            "The AI assistant is unavailable right now, so this answer comes from simple rules instead of the AI.";    private static final Logger logger = LoggerFactory.getLogger(AssistantService.class);
    private final AiGateway aiGateway;
    private final PendingActionService pendingActions;
    private final OfflineTaskAnswerer offline;
    private final AiReliabilityProperties reliability;
    private final AiMetrics metrics;
    @Autowired
    public AssistantService(AiGateway gateway, PendingActionService pendingActions,OfflineTaskAnswerer offline, AiReliabilityProperties reliability, AiMetrics metrics) {
        this.aiGateway = gateway;
        this.pendingActions = pendingActions;
        this.offline = offline;
        this.reliability = reliability;
        this.metrics = metrics;
    }
    public AssistantService(AiGateway gateway, PendingActionService pendingActions, OfflineTaskAnswerer offline,
                            AiReliabilityProperties reliability) {
        this(gateway, pendingActions, offline, reliability, AiMetrics.noop());
    }
    public AssistantResponse ask(String message){
        String owner = AuthenticatedUser.requireName();
        String today = LocalDate.now().toString();
        try {
            Result<String> result = aiGateway.call(ProductivityAssistant.class, ai -> {
                Result<String> r = ai.chat(message, today);
                if (r == null || r.content() == null || r.content().isBlank()) {
                    throw new AiResponseException("Empty assistant answer");   // empty is a bad answer, so fall back
                }
                return r;
            });
            List<String> tools = result.toolExecutions().stream().map(t -> t.request().name()).toList();
            tools.forEach(metrics::toolCall);
            List<PendingActionView> pending = pendingViews(owner);
            logger.info("assistant answered; tools={} pendingActions={}", tools,pending.size());
            String answer = AssistantOutputGuard.sanitize(result.content());
            if (answer.isBlank()) {
                answer = "I could not produce a usable answer. Please rephrase your question.";
            }
            if (!pending.isEmpty()) {
                answer += "\n\n(" + pending.size() + " proposed action(s) waiting for your confirmation. Nothing has been changed yet.)";
            }
            metrics.assistantRequest("answered");
            return new AssistantResponse(answer, tools, pending, false);
        }catch (AiUnavailableException e){
            // Only "AI is down" falls back. Bad output (502) and tool bugs (500) are never masked by rule-based answers.
            if(reliability.offlineFallbackEnabled()){
                Optional<String> simple=offline.answer(message);
                if(simple.isPresent()){
                    logger.warn("AI unavailable ({}); answered with offline rules", e.getMessage());
                    String answer=AssistantOutputGuard.sanitize(OFFLINE_NOTICE+"\n\n"+simple.get());
                    metrics.assistantRequest("degraded");
                    return new AssistantResponse(answer,List.of("offline-rules"),pendingViews(owner),true);
                }
            }
            metrics.assistantRequest("unavailable");
            throw e;
        }
    }
    private List<PendingActionView> pendingViews(String owner){
        return pendingActions.listPending(owner).stream().map(PendingActionView::from).toList();
    }
}
