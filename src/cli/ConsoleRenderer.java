package cli;

import model.Status;
import model.Task;
import service.TaskService;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

public class ConsoleRenderer {

    private static final boolean USE_COLOR = System.console() != null;
    private static final String RESET = USE_COLOR ? "\u001B[0m" : "";
    private static final String BOLD = USE_COLOR ? "\u001B[1m" : "";
    private static final String CYAN = USE_COLOR ? "\u001B[36m" : "";
    private static final String YELLOW = USE_COLOR ? "\u001B[33m" : "";
    private static final String GREEN = USE_COLOR ? "\u001B[32m" : "";

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private ConsoleRenderer(){}

    public static void render(TaskService.Outcome outcome){
        switch (outcome){
            case TaskService.Outcome.MessageOnly(var message) -> System.out.println(GREEN + "✓ " + RESET + message);

            case TaskService.Outcome.TaskList(var tasks, var header) -> renderTable(tasks, header);

            case TaskService.Outcome.SummaryStats(var total, var counts) -> renderStats(total, counts);
            case TaskService.Outcome.ShowHelp() -> renderHelp();
            case TaskService.Outcome.StartWatch() -> {
                //handle directly by Main via WatcherService
            }
        }
    }

    private static void renderHelp() {

        System.out.println("""
                Task Tracker CLI (Pure Java 21+)
                Usage:
                  task-cli add "<description>"          Add a new task
                  task-cli update <id> "<description>"  Update a task description
                  task-cli delete <id>                  Delete a task
                  task-cli mark-in-progress <id>        Mark a task as in-progress
                  task-cli mark-done <id>               Mark a task as done
                  task-cli list [todo|in-progress|done] List all tasks or filter by status
                  task-cli search "<keyword>"           Search tasks by keyword
                  task-cli stats                        Show completion progress bar
                  task-cli watch                        Live terminal dashboard (WatchService)
                """);

    }

    private static void renderStats(long total, Map<Status, Long> counts) {
        long todo = counts.getOrDefault(Status.TODO, 0L);
        long inProgress = counts.getOrDefault(Status.IN_PROGRESS, 0L);
        long done = counts.getOrDefault(Status.DONE, 0L);
        int pct = total == 0 ? 0 : (int) Math.round((done * 100.0) / total);

        int filled = pct / 5;
        String bar = GREEN + "█".repeat(filled) + RESET + "░".repeat(20 - filled);


        System.out.println(BOLD + "Task Progress" + RESET);
        System.out.printf("  [%s] %d%% (%d/%d done)%n", bar, pct, done, total);
        System.out.printf("  Todo: %d | In Progress: %d | Done: %d%n", todo, inProgress, done);
    }

    private static void renderTable(List<Task> tasks, String header) {
        System.out.println(BOLD + header + RESET);
        if (tasks.isEmpty()){
            System.out.println(" (No tasks found)");
            return;
        }

        int descWidth = Math.max(
                11,
                tasks.stream().mapToInt(t -> t.description().length()).max().orElse(11)
        );

        String format = "  %-4s | %-13s | %-" + descWidth + "s | %-16s%n";
        System.out.printf(BOLD + format + RESET, "ID", "STATUS", "DESCRIPTION", "UPDATED");
        System.out.println("  " + "-".repeat(44 + descWidth));

        for (Task task : tasks){
            System.out.printf(
                    " %-4d | %s | %-" + descWidth + "s | %-16s%n",
                    task.id(),
                    formatStatusBadge(task.status()),
                    task.description(),
                    task.updatedAt().format(TS_FMT)
            );
        }
    }

    private static String formatStatusBadge(Status status) {
        String raw = String.format("%-13s", "[" + status.label() + "]");
        return switch (status){
            case TODO -> CYAN + raw + RESET;
            case IN_PROGRESS -> YELLOW + raw + RESET;
            case  DONE -> GREEN + raw + RESET;
        };
    }
}
