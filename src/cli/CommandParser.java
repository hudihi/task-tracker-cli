package cli;

import fp.Result;
import model.Status;

import java.util.Optional;

public final class CommandParser {

    private CommandParser(){}

    public static Result<Command> parse(String[] args){
        if (args == null || args.length == 0){
            return Result.ok(new Command.Help());
        }

        String action = args[0].trim().toLowerCase();
        return switch (action){
            case "help", "--help", "-h" -> Result.ok(new Command.Help());

            case "add" -> requireArg(args, 1, "Usage: task-cli add <description>")
                    .flatMap(CommandParser::requireNonBlank)
                    .map(Command.Add::new);

            case "update" -> parseId(args, 1, "Usage: task-cli update <id> <description>")
                    .flatMap(id -> requireArg(args, 2, "Usage: task-cli update <id> <description>")
                            .flatMap(CommandParser::requireNonBlank)
                            .map(desc -> new Command.Update(id, desc))
                    );

            case "delete" -> parseId(args, 1, "Usage: task-cli delete <id>")
                    .map(Command.Delete::new);

            case "mark-in-progress" -> parseId(args, 1, "Usage: task-cli mark in progress")
                    .map(id ->new Command.MarkStatus(id, Status.IN_PROGRESS));

            case "mark-done" -> parseId(args, 1, "Usage: task-cli mark-done <id>")
                    .map(id -> new Command.MarkStatus(id, Status.DONE));

            case "list" -> parseListFilter(args);

            case "search" -> requireArg(args, 1, "Usage: task-cli search <keyword>")
                    .flatMap(CommandParser::requireNonBlank)
                    .map(Command.Search::new);

            case "stats" -> Result.ok(new Command.Stats());
            case "watch" -> Result.ok(new Command.Watch());

            default -> Result.fail("Unknown command: " + args[0] + "'. Run 'task-cli help' for usage. ");
        };
    }

    private static Result<Command> parseListFilter(String[] args){
        if (args.length == 1){
            return Result.ok(new Command.ListTasks(Optional.empty()));
        }
        return Result.fromOptional(
                Status.parse(args[1]),
                () -> "Invalid status filter: '" + args[1] + "'.Expected: todo, in-progress, or done."
        ).map(status -> new Command.ListTasks(Optional.of(status)));
    }

    private static Result<String> requireArg(String[] args, int index, String usageError){
        return args.length > index
                ? Result.ok(args[index])
                : Result.fail(usageError);
    }

    private static Result<Integer> parseId(String[] args, int index, String usageError){
        return requireArg(args, index, usageError).flatMap(raw -> {
            try {
                int id = Integer.parseInt(raw.trim());
                return id > 0
                        ? Result.ok(id)
                        : Result.fail("Task ID must be a positive integer, got: " + id);
            } catch (NumberFormatException e){
                return Result.fail("Invalid task ID '" + raw + "'.Expected a positive integer.");
            }
        });
    }

    private static Result<String> requireNonBlank(String value){
        return (value != null && !value.isBlank())
                ? Result.ok(value.trim())
                : Result.fail("Description or keyword cannot be blank.");
    }
}
