package com.Harsh.Productivity.Os.ai.action;
import com.Harsh.Productivity.Os.ai.exception.ActionLimitExceededException;
import com.Harsh.Productivity.Os.ai.exception.PendingActionExpiredException;
import com.Harsh.Productivity.Os.ai.exception.PendingActionNotFoundException;
import com.Harsh.Productivity.Os.ai.exception.PendingActionStateException;
import com.Harsh.Productivity.Os.ai.observability.AiMetrics;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.service.TaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
/**
 * Holds proposed changes until the signed-in user confirms or cancels them, then performs them through the existing
 * TaskService (so its ownership and duplicate rules still apply). In-memory and single-instance on purpose: proposals
 * are short-lived. Methods are synchronized so "confirm twice" can never write twice.
 */
@Service
public class PendingActionService{
    public static final Duration TTL=Duration.ofMinutes(10);
    public static final int MAX_PENDING_PER_USER=5;
    private static final Duration KEEP_AFTER_EXPIRY = Duration.ofHours(1);
    private final TaskService taskService;
    private final Clock clock;
    private final Map<String,PendingAction> actions = new LinkedHashMap<>();
    private final AiMetrics metrics;
    @Autowired
    public PendingActionService(TaskService taskService,AiMetrics metrics){
        this(taskService, Clock.systemDefaultZone(),metrics);
    }
    public PendingActionService(TaskService taskService) {
        this(taskService, Clock.systemDefaultZone(), AiMetrics.noop());
    }
    public PendingActionService(TaskService taskService, Clock clock) {
        this(taskService, clock, AiMetrics.noop());
    }
    public PendingActionService(TaskService taskService, Clock clock,AiMetrics metrics) {
        this.taskService = taskService;
        this.clock = clock;
        this.metrics = metrics;
    }
    /** Proposing the same thing twice returns the existing proposal, so a model retry cannot stack duplicates. */
//    synchronized handles simultaneous requests (milliseconds apart)
//    same handles delayed or sequential requests (seconds or minutes apart)
    public synchronized PendingAction propose(String owner,ActionType type,Map<String,String>payload,String summary){
        purgeOld();
        List<PendingAction> mine=livePending(owner);
        Optional<PendingAction> same=mine.stream()
                .filter(a->a.type()==type&&a.payload().equals(payload))
                .findFirst();
        if(same.isPresent()){
            return same.get();
        }
        if(mine.size()>=MAX_PENDING_PER_USER){
            throw new ActionLimitExceededException("Too many unconfirmed proposals");
        }
        Instant now=clock.instant();
        PendingAction action = new PendingAction(UUID.randomUUID().toString(), owner, type, payload, summary,
                now, now.plus(TTL), ActionState.PENDING, null);
        actions.put(action.id(), action);
        metrics.actionEvent("proposed");
        return action;
    }
    public synchronized List<PendingAction> listPending(String owner){
        purgeOld();
        return livePending(owner);
    }
    public synchronized ActionResult confirm(String owner,String id){
        PendingAction action=find(owner, id);
        if(action.state()==ActionState.CONFIRMED){
            return result(action,true);
        }
        if(action.state()==ActionState.CANCELLED){
            throw new PendingActionStateException("This action was cancelled");
        }
        if(!action.expiresAt().isAfter(clock.instant())){
            metrics.actionEvent("expired");
            throw new PendingActionExpiredException("This action has expired.Ask the assistant again.");
        }
        Integer taskId=execute(action);
        PendingAction done=action.withState(ActionState.CONFIRMED,taskId);
        actions.put(id,done);
        metrics.actionEvent("confirmed");
        return result(done,false);
    }
    public synchronized void cancel(String owner,String id){
        PendingAction action=find(owner, id);
        if(action.state()==ActionState.CONFIRMED){
            throw new PendingActionStateException("This action was already confirmed.");
        }
        if (action.state()==ActionState.PENDING) {
            actions.put(id,action.withState(ActionState.CANCELLED,null));
            metrics.actionEvent("cancelled");
        }
    }
    private PendingAction find(String owner,String id){
        PendingAction action = actions.get(id);
        if(action == null||!action.owner().equals(owner)){
            throw new PendingActionNotFoundException("Action not found");
        }
        return action;
    }
    private List<PendingAction> livePending(String owner){
        Instant now = clock.instant();
        return actions.values().stream()
                .filter(a->a.owner().equals(owner)&&a.state()==ActionState.PENDING&&a.expiresAt().isAfter(now))
                .sorted(Comparator.comparing(PendingAction::createdAt))
                .toList();
    }
    private void purgeOld(){
        Instant cutoff=clock.instant().minus(KEEP_AFTER_EXPIRY);
        actions.values().removeIf(a->a.expiresAt().isBefore(cutoff));
    }
    private ActionResult result(PendingAction a,boolean again){
        return new ActionResult(a.id(),a.state().name(),a.resultTaskId(),again,a.summary());
    }
    private Integer execute(PendingAction a){
        return switch (a.type()){
            case CREATE_TASK -> createTask(a.payload());
            case UPDATE_TASK -> updateTask(a.payload());
        };
    }
    private Integer createTask(Map<String,String> p){
        Task task = new Task();
        task.setTitle(p.get("title"));
        task.setDescription(p.get("description"));
        task.setPriority(p.get("priority"));
        task.setStatus("TODO");
        String deadline = p.get("deadline");
        task.setDeadline(deadline==null||deadline.isBlank()?null:LocalDate.parse(deadline));
        LocalDateTime now = LocalDateTime.now(clock);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        return taskService.addTask(task).getId();
    }
    private Integer updateTask(Map<String,String> p){
        int id=Integer.parseInt(p.get("taskId"));
        Task current=taskService.getTaskById(id);
        Task merged=new Task();
        merged.setTitle(current.getTitle());
        merged.setDescription(current.getDescription());
        merged.setStatus(p.getOrDefault("status",current.getStatus()));
        merged.setPriority(p.getOrDefault("priority", current.getPriority()));
        merged.setDeadline(p.containsKey("deadline") ? LocalDate.parse(p.get("deadline")) : current.getDeadline());
        taskService.updateTask(id,merged);
        return id;
    }
}
