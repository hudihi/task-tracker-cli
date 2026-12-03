package cli;

import model.Status;

import java.util.Optional;

public sealed interface Command permits
        Command.Add,
        Command.Update,
        Command.Delete,
        Command.MarkStatus,
        Command.ListTasks,
        Command.Search,
        Command.Stats,
        Command.Watch,
        Command.Help {

    record Add(String description) implements Command {}
    record Update(int id, String description) implements Command {}
    record Delete(int id) implements Command {}
    record MarkStatus(int id, Status status) implements Command {}
    record ListTasks(Optional<Status> filter) implements Command {}
    record Search(String keyword) implements Command {}
    record Stats() implements Command {}
    record Watch() implements Command {}
    record Help() implements Command {}
}
