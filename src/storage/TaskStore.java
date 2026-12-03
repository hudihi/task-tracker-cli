package storage;

import fp.Result;
import json.JsonCodec;
import model.Task;
import repo.TaskRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

public final class TaskStore implements TaskRepository {
    private final Path storagePath;
    private final ReentrantLock lock = new ReentrantLock();

    public TaskStore(Path storagePath) {
        this.storagePath = Objects.requireNonNull(storagePath).toAbsolutePath().normalize();
    }

    @Override
    public Result<List<Task>> loadAll() {
        lock.lock();
        try {
            return readTasksUnlocked();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public <R> Result<R> updateAtomically(Function<List<Task>, Result<Mutation<R>>> transformer) {
        Objects.requireNonNull(transformer);
        lock.lock();
        try {
            return readTasksUnlocked()
                    .flatMap(transformer)
                    .flatMap(mutation -> writeTasksUnlocked(mutation.updatedTasks())
                            .map(_ -> mutation.output()));
        } finally {
            lock.unlock();
        }
    }

    private Result<List<Task>> readTasksUnlocked() {
        try {
            if (Files.notExists(storagePath)) {
                Path parent = storagePath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(storagePath, "[]", StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                return Result.ok(List.of());
            }

            String rawJson = Files.readString(storagePath, StandardCharsets.UTF_8);
            return JsonCodec.parseTasks(rawJson);
        } catch (IOException e) {
            return Result.fail("Failed to read " + storagePath.getFileName() + ": " + e.getMessage());
        }
    }

    private Result<Void> writeTasksUnlocked(List<Task> tasks) {
        try {
            Path parent = storagePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            String json = JsonCodec.serializeTasks(tasks);
            Path tempFile = Files.createTempFile(
                    parent != null ? parent : Path.of("."),
                    storagePath.getFileName().toString(),
                    ".tmp"
            );

            Files.writeString(
                    tempFile,
                    json,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );

            try {
                Files.move(tempFile, storagePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, storagePath, StandardCopyOption.REPLACE_EXISTING);
            }

            return Result.ok(null);
        } catch (IOException e) {
            return Result.fail("Failed to save " + storagePath.getFileName() + ": " + e.getMessage());
        }
    }
}
