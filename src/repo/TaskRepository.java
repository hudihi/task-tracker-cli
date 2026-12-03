package repo;

import fp.Result;
import model.Task;

import java.util.List;
import java.util.function.Function;

public interface TaskRepository {

    Result<List<Task>> loadAll();

    <R> Result<R> updateAtomically(Function<List<Task>, Result<Mutation<R>>> transformer);

    record Mutation<R>(List<Task> updatedTasks, R output){}
}
