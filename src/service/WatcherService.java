package service;

import cli.Command;
import fp.Result;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.StructuredTaskScope;
import static java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.function.Consumer;

public final class WatcherService {
    private final Path storageFile;
    private final TaskService taskService;
    private final Consumer<TaskService.Outcome> renderer;

    public WatcherService(
            Path storageFile,
            TaskService taskService,
            Consumer<TaskService.Outcome> renderer
    ) {
        this.storageFile = Objects.requireNonNull(storageFile).toAbsolutePath().normalize();
        this.taskService = Objects.requireNonNull(taskService);
        this.renderer = Objects.requireNonNull(renderer);
    }

    public Result<Void> watchUntilStopped() {
        Path parentDir = storageFile.getParent();
        Path targetFileName = storageFile.getFileName();
        if (parentDir == null || targetFileName == null) {
            return Result.fail("Invalid storage path: " + storageFile);
        }

        renderSnapshot();

        // Java 25+ Structured Concurrency: cancels remaining subtasks as soon as one finishes
        try (var scope = StructuredTaskScope.open(Joiner.anySuccessfulResultOrThrow())) {
            // Virtual Thread 1: OS filesystem watcher for tasks.json changes
            scope.fork(() -> watchDirectoryLoop(parentDir, targetFileName));

            // Virtual Thread 2: Console listener; returning cancels Virtual Thread 1 automatically
            scope.fork(this::waitForQuitInput);

            scope.join();
            return Result.ok(null, "Stopped watching " + targetFileName);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.ok(null, "Watch interrupted.");
        } catch (UncheckedIOException e) {
            return Result.fail("I/O error while watching: " + e.getCause().getMessage());
        } catch (Exception e) {
            return Result.fail("Watcher error: " + e.getMessage());
        }
    }

    private Void waitForQuitInput() {
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
            while (!Thread.currentThread().isInterrupted()) {
                String line = reader.readLine();
                if (line == null || line.trim().equalsIgnoreCase("q") || line.isEmpty()) {
                    return null;
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Void watchDirectoryLoop(Path parentDir, Path targetFileName) {
        try (WatchService watchService = FileSystems.getDefault().newWatchService()) {
            parentDir.register(
                    watchService,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY,
                    StandardWatchEventKinds.ENTRY_DELETE
            );

            while (!Thread.currentThread().isInterrupted()) {
                WatchKey key = watchService.take(); // Parks virtual thread cheaply without pinning carrier thread
                boolean relevantChange = false;

                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                        relevantChange = true;
                        continue;
                    }
                    if (event.context() instanceof Path changed && changed.equals(targetFileName)) {
                        relevantChange = true;
                    }
                }

                if (!key.reset()) {
                    break;
                }

                if (relevantChange) {
                    Thread.sleep(50);
                    renderSnapshot();
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            // Expected when sibling task finishes and Joiner cancels this subtask
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private void renderSnapshot() {
        System.out.print("\033[H\033[2J");
        System.out.flush();
        System.out.println("LIVE WATCH MODE — " + storageFile + " (Updated: " + Instant.now() + ")");
        System.out.println("Press [ENTER] or 'q' + [ENTER] to exit.\n");

        switch (taskService.execute(new Command.ListTasks(Optional.empty()))) {
            case Result.Success<TaskService.Outcome>(var outcome, _) -> renderer.accept(outcome);
            case Result.Failure<TaskService.Outcome>(var err) -> System.err.println("Reload error: " + err);
        }
    }
}