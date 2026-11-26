package com.Harsh.Productivity.Os.ai.testsupport;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** A fake model that plays back a fixed script (answers, tool calls, failures) so tool loops run without Ollama. */
public class ScriptedChatModel implements ChatModel {

    private final Deque<Object> script = new ArrayDeque<>();
    private final List<ChatRequest> requests = new ArrayList<>();

    public ScriptedChatModel thenText(String text) {
        script.add(AiMessage.from(text));
        return this;
    }

    public ScriptedChatModel thenToolCall(String toolName, String jsonArguments) {
        script.add(AiMessage.from(ToolExecutionRequest.builder()
                .id("call-" + (requests.size() + script.size() + 1)).name(toolName).arguments(jsonArguments).build()));
        return this;
    }

    public ScriptedChatModel thenThrow(RuntimeException failure) {
        script.add(failure);
        return this;
    }

    public List<ChatRequest> requests() {
        return requests;
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        requests.add(chatRequest);
        Object next = script.poll();
        if (next == null) {
            throw new IllegalStateException("The script has no reply left for request #" + requests.size());
        }
        if (next instanceof RuntimeException failure) {
            throw failure;
        }
        return ChatResponse.builder().aiMessage((AiMessage) next).build();
    }
    public void reset() {
        script.clear();
        requests.clear();
    }
}