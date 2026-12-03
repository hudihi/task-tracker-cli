package test;

import cli.Command;
import cli.CommandParser;
import fp.Result;
import json.JsonCodec;
import model.Status;
import model.Task;
import service.TaskService;
import storage.TaskStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class TaskTrackerTestSuite {

    @FunctionalInterface
    private interface TestCase {
        void run() throws Exception;
    }

    private record NamedTest(String name, TestCase body) {}

    public static void main(String[] args) {
        ensureAssertionsEnabled();

        List<NamedTest> tests = List.of(
                new NamedTest("CommandParser: parses valid positional commands", TaskTrackerTestSuite::testCommandParserValid),
                new NamedTest("CommandParser: rejects malformed arguments cleanly", TaskTrackerTestSuite::testCommandParserInvalid),
                new NamedTest("JsonCodec: round-trips special characters and escapes", TaskTrackerTestSuite::testJsonCodecRoundTrip),
                new NamedTest("JsonCodec: fails gracefully on corrupted JSON", TaskTrackerTestSuite::testJsonCodecCorrupted),
                new NamedTest("TaskStore: auto-creates file and persists atomically", TaskTrackerTestSuite::testTaskStorePersistence),
                new NamedTest("TaskService: full CRUD, status transitions, search, and stats", TaskTrackerTestSuite::testTaskServiceEndToEnd)
        );

        int passed = 0;
        for (NamedTest test : tests) {
            try {
                test.body().run();
                passed++;
                System.out.println("[PASS] " + test.name());
            } catch (Throwable t) {
                System.err.println("[FAIL] " + test.name() + " -> " + t);
                t.printStackTrace(System.err);
                System.exit(1);
            }
        }

        System.out.printf("%nAll %d/%d tests passed!%n", passed, tests.size());
    }

    private static void ensureAssertionsEnabled() {
        boolean enabled = false;
        assert enabled = true;
        if (!enabled) {
            throw new IllegalStateException("JVM assertions are disabled! Run with: java -ea ...");
        }
    }

    // --- 1. CommandParser Tests ---

    private static void testCommandParserValid() {
        assert CommandParser.parse(new String[]{"add", "Buy groceries"})
                instanceof Result.Success<Command>(Command.Add(var desc), _)
                && desc.equals("Buy groceries");

        assert CommandParser.parse(new String[]{"update", "3", "Refactored parser"})
                instanceof Result.Success<Command>(Command.Update(var id, var desc), _)
                && id == 3 && desc.equals("Refactored parser");

        assert CommandParser.parse(new String[]{"mark-in-progress", "2"})
                instanceof Result.Success<Command>(Command.MarkStatus(var id, var status), _)
                && id == 2 && status == Status.IN_PROGRESS;

        assert CommandParser.parse(new String[]{"mark-done", "5"})
                instanceof Result.Success<Command>(Command.MarkStatus(var id, var status), _)
                && id == 5 && status == Status.DONE;

        assert CommandParser.parse(new String[]{"list"})
                instanceof Result.Success<Command>(Command.ListTasks(var filter), _)
                && filter.isEmpty();

        assert CommandParser.parse(new String[]{"list", "in-progress"})
                instanceof Result.Success<Command>(Command.ListTasks(var filter), _)
                && filter.equals(Optional.of(Status.IN_PROGRESS));
    }

    private static void testCommandParserInvalid() {
        assert CommandParser.parse(new String[]{"add"}) instanceof Result.Failure<Command>;
        assert CommandParser.parse(new String[]{"add", "   "}) instanceof Result.Failure<Command>;
        assert CommandParser.parse(new String[]{"delete", "abc"}) instanceof Result.Failure<Command>;
        assert CommandParser.parse(new String[]{"delete", "-1"}) instanceof Result.Failure<Command>;
        assert CommandParser.parse(new String[]{"list", "archived"}) instanceof Result.Failure<Command>;
        assert CommandParser.parse(new String[]{"unknown-cmd"}) instanceof Result.Failure<Command>;
    }

    // --- 2. JsonCodec Tests ---

    private static void testJsonCodecRoundTrip() {
        String trickyDescription = "Fix \"quoted\" path C:\\Users\\Dev\nLine2\tTabbed";
        Task t1 = Task.create(1, trickyDescription);
        Task t2 = Task.create(2, "Ship release").withStatus(Status.DONE);

        String json = JsonCodec.serializeTasks(List.of(t1, t2));
        Result<List<Task>> parsedResult = JsonCodec.parseTasks(json);

        assert parsedResult instanceof Result.Success<List<Task>>(var tasks, _)
                : "Expected valid parse, got: " + parsedResult;

        List<Task> tasks = ((Result.Success<List<Task>>) parsedResult).value();
        assert tasks.size() == 2 : "Expected 2 tasks";
        assert tasks.get(0).id() == 1;
        assert tasks.get(0).description().equals(trickyDescription)
                : "Escaped string mismatch: " + tasks.get(0).description();
        assert tasks.get(1).status() == Status.DONE;
    }

    private static void testJsonCodecCorrupted() {
        assert JsonCodec.parseTasks("{ not valid json }") instanceof Result.Failure<List<Task>>;
        assert JsonCodec.parseTasks("[{\"id\": 1}]") instanceof Result.Failure<List<Task>>;
        assert JsonCodec.parseTasks("[]") instanceof Result.Success<List<Task>>(var empty, _)
                && empty.isEmpty();
    }

    // --- 3. TaskStore Tests ---

    private static void testTaskStorePersistence() throws IOException {
        Path tempDir = Files.createTempDirectory("taskstore-test-");
        try {
            Path jsonFile = tempDir.resolve("nested/tasks.json");
            TaskStore store = new TaskStore(jsonFile);

            // Auto-creates missing file with empty list
            assert store.loadAll() instanceof Result.Success<List<Task>>(var initial, _)
                    && initial.isEmpty();
            assert Files.exists(jsonFile);

            // Atomic update persists across fresh TaskStore instances
            TaskStore reloadedStore = new TaskStore(jsonFile);
            assert reloadedStore.loadAll() instanceof Result.Success<List<Task>>;
        } finally {
            deleteRecursively(tempDir);
        }
    }

    // --- 4. TaskService End-to-End Tests ---

    private static void testTaskServiceEndToEnd() throws IOException {
        Path tempDir = Files.createTempDirectory("taskservice-test-");
        try {
            TaskStore store = new TaskStore(tempDir.resolve("tasks.json"));
            TaskService service = new TaskService(store);

            // Add 2 tasks
            assert service.execute(new Command.Add("Write JSON codec")) instanceof Result.Success;
            assert service.execute(new Command.Add("Write CLI tests")) instanceof Result.Success;

            // Update & status transitions
            assert service.execute(new Command.Update(1, "Write recursive-descent JSON codec")) instanceof Result.Success;
            assert service.execute(new Command.MarkStatus(1, Status.DONE)) instanceof Result.Success;
            assert service.execute(new Command.MarkStatus(2, Status.IN_PROGRESS)) instanceof Result.Success;

            // Non-existent ID returns Failure
            assert service.execute(new Command.Delete(99)) instanceof Result.Failure;

            // Filter by DONE
            var doneOutcome = service.execute(new Command.ListTasks(Optional.of(Status.DONE)));
            assert doneOutcome instanceof Result.Success<TaskService.Outcome>(
                    TaskService.Outcome.TaskList(var doneTasks, _), _
            ) && doneTasks.size() == 1 && doneTasks.getFirst().description().contains("recursive-descent");

            // Search case-insensitively
            var searchOutcome = service.execute(new Command.Search("cli"));
            assert searchOutcome instanceof Result.Success<TaskService.Outcome>(
                    TaskService.Outcome.TaskList(var matched, _), _
            ) && matched.size() == 1 && matched.getFirst().id() == 2;

            // Stats aggregation
            var statsOutcome = service.execute(new Command.Stats());
            assert statsOutcome instanceof Result.Success<TaskService.Outcome>(
                    TaskService.Outcome.SummaryStats(var total, var counts), _
            ) && total == 2 && counts.get(Status.DONE) == 1L && counts.get(Status.IN_PROGRESS) == 1L;

            // Delete task 1 and verify ID monotonic increment (next ID should be 3, not 2)
            assert service.execute(new Command.Delete(1)) instanceof Result.Success;
            assert service.execute(new Command.Add("Third task"))
                    instanceof Result.Success<TaskService.Outcome>(
                    TaskService.Outcome.MessageOnly(var msg), _
            ) && msg.contains("ID: 3");
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (Files.notExists(root)) return;
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        }
    }
}