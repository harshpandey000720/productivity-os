package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.action.ActionType;
import com.Harsh.Productivity.Os.ai.action.PendingAction;
import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.exception.ActionLimitExceededException;
import com.Harsh.Productivity.Os.ai.security.AuthenticatedUser;
import com.Harsh.Productivity.Os.ai.security.UntrustedText;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.service.TaskService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
/**
 * Write tools that can only PROPOSE. There is deliberately no confirm, delete or execute tool: the model cannot
 * change anything, it can only ask the user. Every argument is untrusted input and is validated like a public API.
 */
@Component
public class TaskActionTools {
    static final int MAX_TITLE=200;
    static final int MAX_DESCRIPTION=2000;
    static final int MAX_YEARS_AHEAD=5;
    private static final List<String> STATUSES=List.of("TODO","IN_PROGRESS","DONE");
    private static final List<String> PRIORITIES=List.of("LOW","MEDIUM","HIGH");
    private final  TaskService taskService;
    private final PendingActionService actions;
    private final Clock clock;
    @Autowired
    public TaskActionTools(TaskService taskService, PendingActionService actions) {
        this(taskService,actions,Clock.systemDefaultZone());
    }
    public TaskActionTools(TaskService taskService, PendingActionService actions, Clock clock) {
        this.taskService = taskService;
        this.actions = actions;
        this.clock = clock;
    }
    @Tool("Proposes creating a new task for the signed-in user. It does NOT create the task: it only records a "
            + "proposal that the user must confirm in the app. Call it only when the user clearly asked to create a "
            + "task. Afterwards tell the user the task has NOT been created yet and needs their confirmation.")
    public ActionProposal proposeCreateTask(
            @P("Short task title, at most 200 characters") String title,
            @P(value = "Optional details, at most 2000 characters", required = false) String description,
            @P(value = "LOW, MEDIUM or HIGH. Defaults to MEDIUM.", required = false) String priority,
            @P(value = "Deadline as an ISO date yyyy-MM-dd, today or later. Omit when there is none.", required = false) String deadline) {
        String owner = AuthenticatedUser.requireName();
        String cleanTitle = cleanTitle(title);
        String cleanDescription = cleanDescription(description);
        String cleanPriority = normalize(priority, PRIORITIES, "priority");
        if (cleanPriority == null) {
            cleanPriority = "MEDIUM";
        }
        LocalDate date = parseDeadline(deadline);
        rejectExistingDuplicate(cleanTitle, date);

        Map<String, String> payload = Map.of(
                "title", cleanTitle,
                "description", cleanDescription,
                "priority", cleanPriority,
                "deadline", date == null ? "" : date.toString());
        String summary = "Create task \"" + cleanTitle + "\" (priority " + cleanPriority
                + ", deadline " + (date == null ? "none" : date) + ")";
        return propose(owner, ActionType.CREATE_TASK, payload, summary);
    }
    @Tool("Proposes changing the status, priority and/or deadline of one of the signed-in user's existing tasks. It "
            + "does NOT change anything: it only records a proposal that the user must confirm in the app. Use a task "
            + "id returned by another tool. Call it only when the user clearly asked for the change. Afterwards tell "
            + "the user the change has NOT been made yet and needs their confirmation.")
    public ActionProposal proposeUpdateTask(
            @P("The numeric id of the task, taken from a task list returned by another tool") Integer taskId,
            @P(value = "New status: TODO, IN_PROGRESS or DONE", required = false) String status,
            @P(value = "New priority: LOW, MEDIUM or HIGH", required = false) String priority,
            @P(value = "New deadline as an ISO date yyyy-MM-dd, today or later", required = false) String deadline) {
        String owner = AuthenticatedUser.requireName();
        requireTaskId(taskId);
        String newStatus = normalize(status, STATUSES, "status");
        String newPriority = normalize(priority, PRIORITIES, "priority");
        LocalDate newDeadline = parseDeadline(deadline);
        if (newStatus == null && newPriority == null && newDeadline == null) {
            throw new VisibleToolException("Provide at least one of status, priority or deadline to change.");
        }
        Task current = currentTask(taskId);

        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("taskId", String.valueOf(taskId));
        List<String> changes = new ArrayList<>();
        if (newStatus != null && !newStatus.equals(statusOf(current))) {
            payload.put("status", newStatus);
            changes.add("status " + statusOf(current) + " -> " + newStatus);
        }
        if (newPriority != null && !newPriority.equals(priorityOf(current))) {
            payload.put("priority", newPriority);
            changes.add("priority " + priorityOf(current) + " -> " + newPriority);
        }
        if (newDeadline != null && !newDeadline.equals(current.getDeadline())) {
            payload.put("deadline", newDeadline.toString());
            changes.add("deadline " + (current.getDeadline() == null ? "none" : current.getDeadline()) + " -> " + newDeadline);
        }
        if (changes.isEmpty()) {
            throw new VisibleToolException("The task already has those values, so nothing was proposed.");
        }
        String summary = "Update task #" + taskId + " \"" + current.getTitle() + "\": " + String.join(", ", changes);
        return propose(owner, ActionType.UPDATE_TASK, payload, summary);
    }

    @Tool("Returns the recommended priority for one of the signed-in user's tasks. "
            + "Call this for ANY question about what priority a task should have. "
            + "Never work out a priority yourself. It only suggests and changes nothing.")
    public PriorityAdvice suggestPriority(
            @P("Numeric task id taken from getMyTasks. Do not pass the task title.") Integer taskId) {
        AuthenticatedUser.requireName();
        requireTaskId(taskId);
        Task task = currentTask(taskId);
        String current = priorityOf(task);
        if ("DONE".equals(statusOf(task))) {
            return new PriorityAdvice(taskId, task.getTitle(), current, current, null,
                    "The task is already DONE, so its priority no longer matters.");
        }
        if (task.getDeadline() == null) {
            return new PriorityAdvice(taskId, task.getTitle(), current, "LOW", null, "The task has no deadline.");
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(clock), task.getDeadline());
        if (days < 0) {
            return new PriorityAdvice(taskId, task.getTitle(), current, "HIGH", days, "The task is overdue by " + (-days) + " days.");
        }
        if (days <= 2) {
            return new PriorityAdvice(taskId, task.getTitle(), current, "HIGH", days, "The deadline is in " + days + " days.");
        }
        if (days <= 7) {
            return new PriorityAdvice(taskId, task.getTitle(), current, "MEDIUM", days, "The deadline is in " + days + " days.");
        }
        return new PriorityAdvice(taskId, task.getTitle(), current, "LOW", days, "The deadline is more than a week away.");
    }
    private ActionProposal propose(String owner,ActionType type,Map<String,String> payload,String summary){
        try{
            PendingAction action=actions.propose(owner,type,payload,summary);
            return new ActionProposal(action.id(), "AWAITING_USER_CONFIRMATION", action.summary(),
                    (int) PendingActionService.TTL.toMinutes(),
                    "NOT DONE YET. Tell the user this is only a proposal and that they must confirm it in the app.");
        }catch (ActionLimitExceededException e){
            throw new VisibleToolException("There are already " + PendingActionService.MAX_PENDING_PER_USER
                    + " proposals waiting for the user. Ask the user to confirm or cancel them first.");
        }
    }
    private Task currentTask(int id) {
        Task task;
        try {
            task = taskService.getTaskById(id);
        }
        catch (ResourceNotFoundException e) {
            task = null;
        }

        if (task == null)
            throw new VisibleToolException("The user has no task with id " + id + ".");

        return task;
    }
    private void rejectExistingDuplicate(String title,LocalDate deadline){
        List<Task> mine=taskService.getTasks();
        if (mine==null){
            return;
        }
        boolean exists=mine.stream().anyMatch(t->title.equalsIgnoreCase(t.getTitle()==null?"":t.getTitle().strip())
                &&Objects.equals(deadline,t.getDeadline()));
        if(exists){
            throw new VisibleToolException("The user already has a task with that title and deadline, so nothing was proposed.");
        }
    }
    private static void requireTaskId(Integer taskId){
        if(taskId==null||taskId<1){
            throw new VisibleToolException("taskId must be a positive whole number taken from a task list.");
        }
    }
    private static String cleanTitle(String title){
        String cleaned= UntrustedText.normalizeLine(title);
        if(cleaned.isEmpty()){
            throw new VisibleToolException("The title must not be empty.");
        }
        if(cleaned.length()>MAX_TITLE){
            throw new VisibleToolException("The title must be at most"+MAX_TITLE+" characters.");
        }
        return cleaned;
    }
    private static String cleanDescription(String description){
        String cleaned= UntrustedText.normalizeBlock(description);
        if (cleaned.length()>MAX_DESCRIPTION){
            throw new VisibleToolException("The description must be at most " + MAX_DESCRIPTION + " characters.");
        }
        return cleaned;
    }
    private LocalDate parseDeadline(String deadline){
        if(deadline==null||deadline.isBlank()){
            return null;
        }
        LocalDate date;
        try {
            date = LocalDate.parse(deadline.strip());
        }catch (DateTimeParseException e) {
            throw new VisibleToolException("The deadline must be written as yyyy-MM-dd, for example 2026-12-31. Omit it if there is none.");
        }
        LocalDate today = LocalDate.now(clock);
        if(date.isBefore(today)){
            throw new VisibleToolException("The deadline must be today or later.");
        }
        if (date.isAfter(today.plusYears(MAX_YEARS_AHEAD))) {
            throw new VisibleToolException("The deadline is too far in the future.");
        }
        return date;
    }
    private static String normalize(String value,List<String> allowed,String field){
        if(value==null||value.isBlank()){
            return null;
        }
        String cleaned=value.strip().toUpperCase(Locale.ROOT).replace(' ','_').replace('-','_');
        if(!allowed.contains(cleaned)){
            throw new VisibleToolException(field+" must be one of: "+String.join(", ", allowed)+".");
        }
        return cleaned;
    }
    private static String statusOf(Task t){
        return t.getStatus()==null?"TODO":t.getStatus().strip().toUpperCase(Locale.ROOT);
    }
    private static String priorityOf(Task t){
        return t.getPriority()==null?"MEDIUM":t.getPriority().strip().toUpperCase(Locale.ROOT);
    }
}
