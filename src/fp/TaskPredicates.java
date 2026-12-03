package fp;

import model.Status;
import model.Task;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

public final class TaskPredicates {

    private TaskPredicates(){}

    public static Predicate<Task> all(){
        return _ -> true;
    }

    public static Predicate<Task> hasId(int id){
        return task -> task.id() == id;
    }

    public static Predicate<Task> hasStatus(Status status){
        Objects.requireNonNull(status);
        return task -> task.status() == status;
    }

    public static Predicate<Task> hasOptionalStatus(Optional<Status> statusFilter){
        return statusFilter
                .map(TaskPredicates::hasStatus)
                .orElseGet(TaskPredicates::all);
    }

    public static Predicate<Task> descriptionContains(String keyword){
        if (keyword == null || keyword.isBlank()){
            return all();
        }
        String needle = keyword.trim().toLowerCase();
        return task -> task.description().toLowerCase().contains(needle);
    }

    public static Predicate<Task> updatedAfter(LocalDateTime cutoff){
        Objects.requireNonNull(cutoff);
        return task -> task.updatedAt().isAfter(cutoff);
    }

    public static Predicate<Task> isPending(){
        return hasStatus(Status.DONE).negate();
    }

    //Generic combinator: builds a single AND-combined predicate from any collection of predicates
    public static <T> Predicate<T> allOf(Collection<Predicate<T>> predicates){
        return predicates.stream()
                .reduce(_ -> true, Predicate::and);
    }

    //Generic combinator: lifts a property extractor + value predicate into an object predicate
    public static <T, P> Predicate<T> where(
            Function<? super T, ? extends P> extractor,
            Predicate<? super P> condition
    ){
        Objects.requireNonNull(extractor);
        Objects.requireNonNull(condition);
        return item -> condition.test(extractor.apply(item));
    }
}
