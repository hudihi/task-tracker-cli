package service;

import cli.Command;
import fp.Result;
import fp.TaskPredicates;
import model.Status;
import model.Task;
import repo.TaskRepository;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class TaskService {

    public sealed interface Outcome permits
            Outcome.MessageOnly,
            Outcome.TaskList,
            Outcome.SummaryStats,
            Outcome.StartWatch,
            Outcome.ShowHelp {

        record MessageOnly(String message) implements Outcome {}
        record TaskList(List<Task> tasks, String header) implements Outcome {}
        record SummaryStats(long total, Map<Status, Long> countsByStatus) implements Outcome {}
        record StartWatch() implements Outcome {}
        record ShowHelp() implements Outcome {}
    }

    private final TaskRepository repository;

    public TaskService(TaskRepository repository){
        this.repository = Objects.requireNonNull(repository);
    }

    public Result<Outcome> execute(Command command){
        return switch (command) {
            case Command.Add(var description) -> addTask(description);
            case Command.Update(var id, var description) -> updateTaskDescription(id, description);
            case Command.Delete(var id) -> deleteTask(id);
            case Command.MarkStatus(var id, var status) -> markTaskStatus(id, status);
            case Command.ListTasks(var filter) -> listTasks(filter);
            case Command.Search(var keyword) -> searchTasks(keyword);
            case Command.Stats() -> computeStats();
            case Command.Watch() -> Result.ok(new Outcome.StartWatch());
            case Command.Help() -> Result.ok(new Outcome.ShowHelp());
        };
    }

    private Result<Outcome> computeStats() {
        return repository.loadAll().map(tasks -> {
            Map<Status, Long> counts = tasks.stream()
                    .collect(Collectors.groupingBy(Task::status, Collectors.counting()));
            return new Outcome.SummaryStats(tasks.size(), counts);
        });
    }

    private Result<Outcome> searchTasks(String keyword) {
        return queryTasks(
                TaskPredicates.descriptionContains(keyword),
                "Search results for '" + keyword + "'"
        );
    }

    private Result<Outcome> listTasks(Optional<Status> statusFilter) {
        return queryTasks(
                TaskPredicates.hasOptionalStatus(statusFilter),
                statusFilter
                        .map(s -> "Tasks (" + s.label() + ")")
                        .orElse("All Tasks")
        );
    }

    private Result<Outcome> queryTasks(Predicate<Task> taskPredicate, String header) {
        return repository.loadAll().map(tasks -> {
            List<Task> matched = tasks.stream()
                    .filter(taskPredicate)
                    .sorted(Comparator.comparing(Task::id))
                    .toList();
            return new Outcome.TaskList(matched, header);
        });
    }

    private Result<Outcome> markTaskStatus(int id, Status newStatus) {
        return transformSingleTask(
                id,
                task -> task.withStatus(newStatus),
                "Task " + id + " marked as " + newStatus.label() + "."
        );
    }

    private Result<Outcome> deleteTask(int id) {
        return repository.updateAtomically(
                tasks -> {
                    Predicate<Task> target = TaskPredicates.hasId(id);
                    if (tasks.stream().noneMatch(target)){
                        return Result.fail("Task with ID " + id + " not found.");
                    }

                    List<Task> nextTasks = tasks.stream()
                            .filter(target.negate())
                            .toList();

                    return Result.ok(new TaskRepository.Mutation<>(
                            nextTasks,
                            new Outcome.MessageOnly("Task " + id + " deleted successfully.")
                    ));
                }
        );
    }

    private Result<Outcome> updateTaskDescription(int id, String newDescription) {
        return transformSingleTask(
                id,
                task -> task.withDescription(newDescription),
                "Task " + id + " updated successfully."
        );
    }

    private Result<Outcome> transformSingleTask(
            int id,
            UnaryOperator<Task> mapper,
            String successMessage
    ) {

        return repository.updateAtomically(tasks -> {
            boolean exists = tasks.stream().anyMatch(TaskPredicates.hasId(id));
            if (!exists){
                return Result.fail("Task with ID " + id + " not found.");
            }

            List<Task> nextTasks = tasks.stream()
                    .map(task -> task.id() == id ? mapper.apply(task) : task)
                    .toList();

            return Result.ok(new TaskRepository.Mutation<>(
                    nextTasks,
                    new Outcome.MessageOnly(successMessage)
            ));
        });
    }

    private Result<Outcome> addTask(String description) {
        return repository.updateAtomically(tasks -> {
            int nextId = tasks.stream()
                    .mapToInt(Task::id)
                    .max()
                    .orElse(0) + 1;

            Task created = Task.create(nextId, description);
            List<Task> nextTasks = Stream.concat(tasks.stream(), Stream.of(created))
                    .toList();

            Outcome outcome = new Outcome.MessageOnly(
                    "Task added successfully (ID: " + created.id() + ")"
            );
            return Result.ok(new TaskRepository.Mutation<>(nextTasks, outcome));
        });
    }
}
