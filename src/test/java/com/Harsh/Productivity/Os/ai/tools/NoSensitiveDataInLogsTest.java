package com.Harsh.Productivity.Os.ai.tools;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.provider.ChatModelProvider;
import com.Harsh.Productivity.Os.ai.testsupport.ScriptedChatModel;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.service.TaskService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** INFO, WARN and ERROR logs must never contain task text, tokens or exception messages that could hold them. */
class NoSensitiveDataInLogsTest {

    private static final String SECRET_TITLE = "TOP-SECRET-PROJECT-OMEGA";
    private static final String SECRET_JWT = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJzZWNyZXQifQ.c2VjcmV0c2lnbmF0dXJl";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-10T00:00:00Z"), ZoneOffset.UTC);
    private static final AiProvidersProperties.Resilience CFG =
            new AiProvidersProperties.Resilience(2, Duration.ofMillis(1), 10, 5, 50f, Duration.ofSeconds(30));

    private final TaskService taskService = mock(TaskService.class);
    private final PendingActionService actions = new PendingActionService(taskService, CLOCK);
    private final ToolRegistry registry = new ToolRegistry(new TaskQueryTools(taskService, CLOCK), new TaskActionTools(taskService, actions, CLOCK));

    private ch.qos.logback.classic.Logger root;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attach() {
        root = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("alice@test.com", null, List.of()));
    }

    @AfterEach
    void detach() {
        root.detachAppender(appender);
        SecurityContextHolder.clearContext();
    }

    private AiGateway gatewayWith(ScriptedChatModel model) {
        return new AiGateway(List.of(new ChatModelProvider("p", "p", model, registry) {
        }), CFG);
    }

    private void assertNothingSecretWasLogged() {
        for (ILoggingEvent event : appender.list) {
            if (!event.getLevel().isGreaterOrEqual(Level.INFO)) {
                continue;
            }
            StringBuilder text = new StringBuilder(event.getFormattedMessage());
            for (IThrowableProxy p = event.getThrowableProxy(); p != null; p = p.getCause()) {
                text.append(' ').append(p.getMessage());
            }
            assertFalse(text.toString().contains(SECRET_TITLE) || text.toString().contains(SECRET_JWT) || text.toString().contains("hunter2"),
                    "leaked at " + event.getLevel() + ": " + text);
        }
    }

    @Test
    void aNormalToolCallLogsNoTaskText() {
        Task t = new Task();
        t.setId(1);
        t.setTitle(SECRET_TITLE);
        t.setStatus("TODO");
        t.setPriority("HIGH");
        t.setDeadline(LocalDate.of(2026, 11, 1));
        when(taskService.getTasks()).thenReturn(List.of(t));

        gatewayWith(new ScriptedChatModel().thenToolCall("getOverdueTasks", "{}").thenText("one overdue task"))
                .call(ProductivityAssistant.class, ai -> ai.chat("q", "2026-11-10"));

        assertNothingSecretWasLogged();
    }

    @Test
    void aToolCrashLogsNoPrivateExceptionText() {
        when(taskService.getTasks()).thenThrow(new IllegalStateException("failed for " + SECRET_TITLE + " token " + SECRET_JWT + " password=hunter2"));

        assertThrows(AiToolFailureException.class, () -> gatewayWith(new ScriptedChatModel().thenToolCall("getOverdueTasks", "{}"))
                .call(ProductivityAssistant.class, ai -> ai.chat("q", "2026-11-10")));

        assertNothingSecretWasLogged();
    }

    @Test
    void aModelFailureLogsNoExceptionMessage() {
        ScriptedChatModel model = new ScriptedChatModel()
                .thenThrow(new RuntimeException("model echoed " + SECRET_TITLE + " " + SECRET_JWT))
                .thenThrow(new RuntimeException("model echoed " + SECRET_TITLE));

        assertThrows(AiUnavailableException.class, () -> gatewayWith(model).call(ProductivityAssistant.class, ai -> ai.chat("q", "2026-11-10")));

        assertNothingSecretWasLogged();
    }
}