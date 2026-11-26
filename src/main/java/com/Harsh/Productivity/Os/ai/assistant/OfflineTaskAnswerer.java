package com.Harsh.Productivity.Os.ai.assistant;
import com.Harsh.Productivity.Os.ai.tools.TaskListResult;
import com.Harsh.Productivity.Os.ai.tools.TaskQueryTools;
import com.Harsh.Productivity.Os.ai.tools.TaskView;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
/**
 * Answers a few simple READ questions with fixed rules when the AI is unavailable. It never writes, never gives advice,
 * and refuses anything that looks like a change or a judgment: those need the real assistant.
 */
@Component
public class OfflineTaskAnswerer {
    private static final int MAX_MESSAGE_CHARS = 300;
    private static final Pattern WRITE_OR_ADVICE = Pattern.compile("\\b(create|add|make|new|update|change|set|mark|delete|remove|"
            + "rename|reschedule|move|finish|complete|should|why|how|plan|suggest|recommend|prioriti[sz]e|summari[sz]e|"
            + "explain|advice|best|first)\\b");
    private static final Pattern NEXT_N_DAYS = Pattern.compile("next\\s+(\\d{1,3})\\s+days?");
    private static final Pattern TASK_WORD = Pattern.compile("\\btasks?\\b|\\bto-?dos?\\b");
    private static final Pattern LIST_WORD = Pattern.compile("\\b(list|show|what|which|display|see|all|have)\\b");
    private static final Pattern PRIORITY = Pattern.compile("\\b(high|medium|low)\\s+priority\\b|\\bpriority\\s+(high|medium|low)\\b");
    private static final Pattern DONE_WORDS = Pattern.compile("\\b(done|completed|finished)\\b");
    private record Window(int toolDays, int maxDay, String label){
    }
    private final TaskQueryTools tools;
    public OfflineTaskAnswerer(TaskQueryTools tools) {
        this.tools = tools;
    }
    public Optional <String> answer(String message){
        if(message==null||message.isBlank()||message.length()>MAX_MESSAGE_CHARS){
            return Optional.empty();
        }
        String q=message.toLowerCase();
        if(WRITE_OR_ADVICE.matcher(q).find()){
            return Optional.empty();
        }
        if(q.contains("overdue")||q.contains("past due")||q.contains("past-due")){
            TaskListResult r=tools.getOverdueTasks();
            return Optional.of(render("overdue tasks",r.tasks(),r.totalMatching()));
        }
        Window window=window(q);
        if(window!=null){
            TaskListResult r=tools.getTasksDueSoon(window.toolDays);
            List<TaskView>kept=r.tasks().stream()
                    .filter(t->t.daysUntilDeadLine()!=null&&t.daysUntilDeadLine()<= window.maxDay()).toList();
            int total=kept.size()==r.tasks().size()?r.totalMatching():kept.size();
            return Optional.of(render("tasks "+window.label,kept,total));
        }
        if(TASK_WORD.matcher(q).find()&&LIST_WORD.matcher(q).find()){
            String status=statusIn(q);
            String priority=priorityIn(q);
            TaskListResult r=tools.getMyTasks(status,priority);
            return Optional.of(render(listLabel(status,priority),r.tasks(),r.totalMatching()));
        }
        return Optional.empty();
    }
    private static Window window(String q){
        if (q.contains("due today")) {
            return new Window(2, 0, "due today");
        }
        if (q.contains("due tomorrow")) {
            return new Window(2, 1, "due by tomorrow");
        }
        Matcher m=NEXT_N_DAYS.matcher(q);
        if(m.find()){
            int n=Integer.parseInt(m.group(1));
            return n >= 1 && n <= 90 ? new Window(n, n, "due in the next " + n + " days") : null;
        }
        if (q.contains("next week")) {
            return new Window(14, 14, "due in the next 14 days");
        }
        if (q.contains("this week")||q.contains("due soon") || q.contains("upcoming") || q.contains("coming up")
                || q.contains("what is due") || q.contains("what's due") || q.contains("whats due")) {
            return new Window(7, 7, "due in the next 7 days");
        }
        return null;
    }
    private static String statusIn(String q) {
        if (q.contains("in progress") || q.contains("in-progress") || q.contains("doing")) {
            return "IN_PROGRESS";
        }
        if (q.contains("todo") || q.contains("to do") || q.contains("to-do") || q.contains("pending")) {
            return "TODO";
        }
        return DONE_WORDS.matcher(q).find() ? "DONE" : null;
    }
    private static String priorityIn(String q) {
        Matcher m = PRIORITY.matcher(q);
        if (!m.find()) {
            return null;
        }
        return (m.group(1) != null ? m.group(1) : m.group(2)).toUpperCase(Locale.ROOT);
    }
    private static String listLabel(String status,String priority){
        StringBuilder sb = new StringBuilder();
        if(priority!=null){
            sb.append(priority).append(" priority ");
        }
        if (status != null) {
            sb.append(status.replace('_', ' ')).append(' ');
        }
        return sb.append("tasks").toString();
    }
    private static String render(String label, List<TaskView> tasks, int total) {
        if (tasks.isEmpty()) return "You have no " + label + ".";
        StringBuilder sb = new StringBuilder("Your ").append(label).append(" (").append(total).append("):");
        for (TaskView t : tasks) {
            sb.append("\n- ").append(t.title()).append(" [").append(t.status()).append(", ")
                    .append(t.priority()).append("], ").append(dueText(t));
        }
        if (total > tasks.size()) sb.append("\n...and ").append(total - tasks.size()).append(" more.");
        return sb.toString();
    }
    private static String dueText(TaskView t) {
        if (t.daysUntilDeadLine() == null) return "no deadline";
        long d = t.daysUntilDeadLine();
        if (d < 0)  return "due " + t.deadline() + " (" + (-d) + (d == -1 ? " day" : " days") + " overdue)";
        if (d == 0) return "due today";
        return "due " + t.deadline() + " (in " + d + (d == 1 ? " day" : " days") + ")";
    }
}
