package fp;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public sealed interface Result<T> permits Result.Success, Result.Failure {
    record Success<T>(T value, String message) implements Result<T> {
        public Success {
            Objects.requireNonNull(message, "Success message cannot be null");
        }
    }

    record Failure<T>(String error) implements Result<T>{
        public Failure {
            if (error == null || error.isBlank()){
                throw new IllegalArgumentException("Failure error message cannot be blank");
            }
        }
    }

    static <T> Result<T> ok(T value, String message){
        return new Success<>(value, message);
    }

    static <T> Result<T> ok(T value){
        return new Success<>(value, "");
    }

    static <T> Result<T> fail(String error){
        return new Failure<>(error);
    }

    static <T> Result<T> fromOptional(Optional<T> optional, Supplier<String> errorSupplier){
        return optional
                .map(Result::ok)
                .orElseGet(() -> Result.fail(errorSupplier.get()));
    }

    default <U> Result<U> map(Function<? super T, ? extends U> mapper){
        Objects.requireNonNull(mapper);
        return switch (this){
            case Success<T>(var value, var message) -> new Success<>(mapper.apply(value), message);
            case Failure<T>(var error) -> new Failure<>(error);
        };
    }

    default <U> Result<U> flatMap(Function<? super T,Result<U>> binder){
        Objects.requireNonNull(binder);
        return switch (this){
            case Success<T>(var value, _) -> binder.apply(value);
            case Failure<T>(var error) -> new Failure<>(error);
        };
    }

    default Result<T> peek(Consumer<? super T> action){
        if (this instanceof Success<T>(var value, _)){
            action.accept(value);
        }
        return this;
    }

    default T orElseThrow(Function<String, ? extends RuntimeException> exceptionMapper){
        return switch (this){
            case Success<T>(var value, _) -> value;
            case Failure<T>(var error) -> throw exceptionMapper.apply(error);
        };
    }
}
