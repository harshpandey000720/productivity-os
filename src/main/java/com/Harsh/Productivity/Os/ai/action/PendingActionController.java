package com.Harsh.Productivity.Os.ai.action;

import com.Harsh.Productivity.Os.ai.dto.PendingActionView;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The only place a proposal becomes a real change. A person calls this; the model has no way to. */
@RestController
@RequestMapping("/api/ai/actions")
public class PendingActionController {

    private final PendingActionService actions;

    public PendingActionController(PendingActionService actions) {
        this.actions = actions;
    }

    @GetMapping
    public List<PendingActionView> list(Authentication authentication) {
        return actions.listPending(authentication.getName()).stream().map(PendingActionView::from).toList();
    }

    @PostMapping("/{id}/confirm")
    public ActionResult confirm(@PathVariable String id, Authentication authentication) {
        return actions.confirm(authentication.getName(), id);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable String id, Authentication authentication) {
        actions.cancel(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}