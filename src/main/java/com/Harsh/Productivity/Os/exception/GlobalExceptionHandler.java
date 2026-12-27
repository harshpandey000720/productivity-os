package com.Harsh.Productivity.Os.exception;
import com.Harsh.Productivity.Os.ai.exception.*;
import com.Harsh.Productivity.Os.ai.security.AiInputRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    // Handles 400 Bad Request (Triggers automatically when @Valid payload fails)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> handleBadRequest(MethodArgumentNotValidException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body("Invalid input data: Please check your fields.");
    }
    // Handles 409 Conflict (Triggers when your service throws your custom duplicate exception)
    @ExceptionHandler(TaskAlreadyExistsException.class)
    public ResponseEntity<String> handleConflict(TaskAlreadyExistsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ex.getMessage());
    }
    //Handles 404 Not Found
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<String> handleResourceNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ex.getMessage());
    }
    //Handles 403 Access denied
    @ExceptionHandler(TaskAccessDeniedException.class)
    public ResponseEntity<String> handleAccessDenied(TaskAccessDeniedException ex) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ex.getMessage());
    }
    // 502: a provider answered, but the answer was unusable (every provider tried)
    @ExceptionHandler(AiResponseException.class)
    public ResponseEntity<Map<String, String>> handleAiResponse(AiResponseException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", "AI_RESPONSE_INVALID", "message", "The AI returned an unusable response"));
    }
    // 503: no provider could be reached / all circuits open / none configured
    @ExceptionHandler(AiUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleAiUnavailable(AiUnavailableException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header("Retry-After", "30")
                .body(Map.of("error", "AI_UNAVAILABLE", "message", ex.getMessage()));
    }
    // 500: a tool failed internally. The details are in the logs, never in the response.
    @ExceptionHandler(AiToolFailureException.class)
    public ResponseEntity<Map<String, String>> handleAiToolFailure(AiToolFailureException ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "AI_TOOL_FAILURE", "message", "The assistant could not complete that request."));
    }
    @ExceptionHandler(PendingActionNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleActionNotFound(PendingActionNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "ACTION_NOT_FOUND", "message", ex.getMessage()));
    }

    @ExceptionHandler(PendingActionExpiredException.class)
    public ResponseEntity<Map<String, String>> handleActionExpired(PendingActionExpiredException ex) {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(Map.of("error", "ACTION_EXPIRED", "message", ex.getMessage()));
    }

    @ExceptionHandler(PendingActionStateException.class)
    public ResponseEntity<Map<String, String>> handleActionState(PendingActionStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "ACTION_STATE_CONFLICT", "message", ex.getMessage()));
    }

    @ExceptionHandler(InvalidDocumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidDocument(InvalidDocumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "INVALID_DOCUMENT", "message", ex.getMessage()));
    }

    @ExceptionHandler(DuplicateDocumentException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateDocument(DuplicateDocumentException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "DUPLICATE_DOCUMENT", "message", ex.getMessage()));
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleDocumentNotFound(DocumentNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "DOCUMENT_NOT_FOUND", "message", ex.getMessage()));
    }

    @ExceptionHandler(AiInputRejectedException.class)
    public ResponseEntity<ProblemDetail> handleAiInputRejected(
            AiInputRejectedException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                exception.getMessage()
        );

        problem.setTitle("AI request rejected");
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(AiCapacityExceededException.class)
    public ResponseEntity<Map<String, String>> handleAiCapacity(AiCapacityExceededException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Retry-After", "10")
                .body(Map.of("error", "AI_BUSY", "message", "The assistant is busy. Please retry shortly."));
    }
}

