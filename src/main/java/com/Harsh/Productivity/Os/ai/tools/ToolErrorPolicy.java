package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import dev.langchain4j.service.tool.ToolArgumentsErrorHandler;
import dev.langchain4j.service.tool.ToolErrorHandlerResult;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Optional;
public final class ToolErrorPolicy {
    private static final Logger LOGGER = LoggerFactory.getLogger(ToolErrorPolicy.class);
    static final String ARGUMENT_HELP="The tool arguments were invalid. Check the parameter descriptions and call the tool again with corrected arguments.";
    private ToolErrorPolicy() {}
    public static ToolArgumentsErrorHandler argumentsHandler(){
        return (error,context)->{
            LOGGER.warn("Tool arguments rejected: {}", error.getClass().getSimpleName());
            return ToolErrorHandlerResult.text(ARGUMENT_HELP);
        };
    }
    public static ToolExecutionErrorHandler executionHandler(){
        return (error,context)->{
            Optional<String> visible=visibleMessage(error);
            if(visible.isPresent()){
                return ToolErrorHandlerResult.text(visible.get());
            }
            LOGGER.error("Tool execution failed: {}", error.getClass().getSimpleName());
            LOGGER.debug("Tool failure detail", error);
            throw new AiToolFailureException("A tool failed while answering", error);
        };
    }
    static Optional<String> visibleMessage(Throwable error){
        int depth=0;
        for(Throwable t=error;t!=null&&depth<10;t=t.getCause(),depth++){
            if (t instanceof VisibleToolException){
                return Optional.of(t.getMessage());
            }
        }
        return Optional.empty();
    }
}
