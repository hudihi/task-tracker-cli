import cli.CommandParser;
import cli.ConsoleRenderer;
import fp.Result;
import service.TaskService;
import service.WatcherService;
import storage.TaskStore;

import java.nio.file.Path;
import java.util.Scanner;
import java.util.regex.Pattern;

public class Main {

    private static final Path DEFAULT_STORAGE = Path.of("tasks.json");
    private static final Pattern ARG_TOKENIZER = Pattern.compile("\"([^\"]*)\"|(\\S+)");

    static void main(String[] args) {
        Path storagePath = Path.of(System.getProperty("task.storage", DEFAULT_STORAGE.toString()));

        TaskStore store = new TaskStore(storagePath);
        TaskService service = new TaskService(store);
        WatcherService watcher = new WatcherService(storagePath, service, ConsoleRenderer::render);

        if (args.length == 0) {
            runInteractiveShell(service, watcher);
            return;
        }

        Result<Void> executionResult = executeOnce(args, service, watcher);

        switch (executionResult) {
            case Result.Success<Void>(_, var msg) -> {
                if (!msg.isBlank()) {
                    System.out.println(msg);
                }
                System.exit(0);
            }
            case Result.Failure<Void>(var error) -> {
                System.err.println("Error: " + error);
                System.exit(1);
            }
        }
    }

    private static Result<Void> executeOnce(
            String[] args,
            TaskService service,
            WatcherService watcher
    ) {
        return CommandParser.parse(args)
                .flatMap(service::execute)
                .flatMap(outcome -> switch (outcome) {
                    case TaskService.Outcome.StartWatch() -> watcher.watchUntilStopped();
                    default -> {
                        ConsoleRenderer.render(outcome);
                        yield Result.ok(null);
                    }
                });
    }

    private static void runInteractiveShell(
            TaskService service, WatcherService watcher
    ){
        System.out.println("Interactive Task Shell- - type 'help' for commands, 'exit' to quit.");
        var scanner = new Scanner(System.in);

        while (true){
            System.out.print("\ntask-cli> ");
            if (!scanner.hasNextLine()) break;
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;
            if (line.equalsIgnoreCase("exit") || line.equalsIgnoreCase("quit")){
                System.out.println("Goodbye!");
                break;
            }

            String[] tokens = tokenizeArgs(line);
            CommandParser.parse(tokens)
                    .flatMap(service::execute)
                    .flatMap(outcome -> switch (outcome) {
                        case TaskService.Outcome.StartWatch() -> watcher.watchUntilStopped();
                        default -> {
                            ConsoleRenderer.render(outcome);
                            yield Result.ok(null);
                        }
                    });
        }
    }

    private static String[] tokenizeArgs(String input) {
        var tokens = new java.util.ArrayList<String>();
        var matcher = java.util.regex.Pattern.compile("\"([^\"]*)\"|(\\S+)").matcher(input);
        while (matcher.find()) {
            tokens.add(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
        }
        return tokens.toArray(String[]::new);
    }
}