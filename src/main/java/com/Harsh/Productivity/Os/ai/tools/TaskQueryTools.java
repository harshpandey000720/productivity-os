package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.service.TaskService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import com.Harsh.Productivity.Os.ai.security.UntrustedText;
/**
 * Read-only task tools. No tool takes a user id: the owner is whoever is authenticated, and TaskService
 * (your existing, tested ownership logic) does the scoping. Tools must run on the request thread; do not enable
 * concurrent tool execution without propagating the SecurityContext.
 */
@Component
public class TaskQueryTools {
    static final int MAX_RESULTS=20;
    static final int DEFAULT_DAYS=7;
    static final int MAX_DAYS=90;
    private static final int MAX_DESCRIPTION_CHARS=200;
    private static final List<String> STATUSES=List.of("TODO","IN_PROGRESS","DONE");
    private static final List<String> PRIORITIES=List.of("LOW","MEDIUM","HIGH");
    private static final Comparator<Task> BY_DEADLINE_THEN_ID = Comparator
            .comparing(Task::getDeadline,Comparator.nullsLast(Comparator.<LocalDate>naturalOrder()))
            .thenComparing(Task::getId,Comparator.nullsLast(Comparator.<Integer>naturalOrder()));
    private final TaskService taskService;
    private final Clock clock;
    @Autowired
    public  TaskQueryTools(TaskService taskService){
        this(taskService,Clock.systemDefaultZone());
    }
    public TaskQueryTools(TaskService taskService, Clock clock) {
        this.taskService = taskService;
        this.clock = clock;
    }
    @Tool("Lists the signed-in user's tasks, soonest deadline first, at most 20. "
            + "Status and priority arguments filter by the task's CURRENT values. "
            + "When finding a task for a priority recommendation, omit both filters. "
            + "Never use the desired or recommended priority as a filter.")
    public TaskListResult getMyTasks(@P(value="Filter by the task's current status: TODO, IN_PROGRESS or DONE. Omit to include all statuses.",required = false)String status,
                                     @P(value="Filter by the task's current priority: LOW, MEDIUM or HIGH. Omit to include all priorities.",required = false)String priority){
        String wantedStatus=normalize(status,STATUSES,"status");
        String wantedPriority=normalize(priority,PRIORITIES,"priority");
        LocalDate today=LocalDate.now(clock);
        List<Task> matching=loadTasks().stream()
                .filter(t->wantedStatus==null||wantedStatus.equals(statusOf(t)))
                .filter(t->wantedPriority==null||wantedPriority.equals(priorityOf(t)))
                .toList();
        return toResult(matching,today);
    }
    public TaskListResult getOverdueTasks() {
        return getOverdueTasks(null);
    }
    @Tool("Lists the signed-in user's overdue tasks: deadline before today and not DONE, most overdue first. "
            + "daysUntilDeadline is negative for overdue tasks. Use this for questions like 'what is overdue'.")
    public TaskListResult getOverdueTasks(
            @P(value = "Optional filter note. Leave omitted.", required = false) String filterNote) {
        LocalDate today = LocalDate.now(clock);
        List<Task> matching = loadTasks().stream()
                .filter(t -> t.getDeadline() != null && t.getDeadline().isBefore(today))
                .filter(t -> !"DONE".equals(statusOf(t)))
                .toList();
        return toResult(matching, today);
    }
    @Tool("Lists the signed-in user's tasks that are not DONE and are due from today up to a number of days ahead, "
            + "soonest first. Use this for questions like 'what is due this week' or 'what is due soon'.")
    public TaskListResult getTasksDueSoon(@P(value="How many days ahead to look,from 1 to 90. Defaults to 7.",required = false)Integer days){
        int window=days==null?DEFAULT_DAYS:days;
        if(window<1||window>MAX_DAYS){
            throw new VisibleToolException("days must be a whole number between 1 and "+MAX_DAYS+".");
        }
        LocalDate today=LocalDate.now(clock);
        LocalDate last=today.plusDays(window);
        List<Task> matching = loadTasks().stream()
                .filter(t -> t.getDeadline() != null && !t.getDeadline().isBefore(today) && !t.getDeadline().isAfter(last))
                .filter(t -> !"DONE".equals(statusOf(t)))
                .toList();
        return toResult(matching, today);
    }
    private List<Task> loadTasks(){
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if(auth==null||!auth.isAuthenticated()||auth instanceof AnonymousAuthenticationToken){
            throw new AiToolFailureException("A task tool was called without an authenticated user");
        }
        List<Task> tasks=taskService.getTasks();
        return tasks==null?List.of():tasks;
    }
    private TaskListResult toResult(List<Task> matching, LocalDate today){
        List<Task> sorted=matching.stream().sorted(BY_DEADLINE_THEN_ID).toList();
        List<TaskView> views=sorted.stream().limit(MAX_RESULTS).map(t->view(t,today)).toList();
        return new TaskListResult(sorted.size(),views.size(),TaskListResult.NOTICE,views);
    }
    private TaskView view(Task t, LocalDate today) {
        LocalDate deadline = t.getDeadline();
        Long days = deadline == null ? null : ChronoUnit.DAYS.between(today, deadline);
        return new TaskView(t.getId(), UntrustedText.singleLine(t.getTitle(),120), statusOf(t), priorityOf(t),
                deadline == null ? "none" : deadline.toString(), days, UntrustedText.block(t.getDescription(),MAX_DESCRIPTION_CHARS));
    }
    private static String statusOf(Task t) {
        return t.getStatus() == null ? "TODO" : t.getStatus().trim().toUpperCase(Locale.ROOT);
    }
    private static String priorityOf(Task t) {
        return t.getPriority() == null ? "MEDIUM" : t.getPriority().trim().toUpperCase(Locale.ROOT);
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
}
