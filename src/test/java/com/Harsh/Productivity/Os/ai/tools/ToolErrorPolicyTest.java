package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
public class ToolErrorPolicyTest {
    @Test
    void visibleMessageIsFoundEvenWhenWrapped(){
        Throwable wrapped=new RuntimeException("wrapper",new VisibleToolException("Use yyyy-MM-dd."));
        assertEquals("Use yyyy-MM-dd.",ToolErrorPolicy.visibleMessage(wrapped).orElseThrow());
    }
    @Test
    void ordinaryExceptionsAreNeverVisible(){
        assertTrue(ToolErrorPolicy.visibleMessage(new IllegalStateException("jdbc:postgresql://secret")).isEmpty());
    }
    @Test
    void internalErrorsFailTheInvocationWithoutLeakingTheirMessage(){
        AiToolFailureException ex = assertThrows(AiToolFailureException.class,
                () -> ToolErrorPolicy.executionHandler().handle(new IllegalStateException("password=secret"), null));
        assertFalse(ex.getMessage().contains("secret"));
    }
    @Test
    void visibleErrorsBecomeTextForTheModel() {
        assertNotNull(ToolErrorPolicy.executionHandler().handle(new VisibleToolException("Try again."), null));
    }
}
