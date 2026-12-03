package model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public record Task(
        int id,
        String description,
        Status status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public Task {
        if (id <= 0){
            throw new IllegalArgumentException("Task ID must be positive: " + id);
        }
        if (description == null || description.isBlank()){
            throw new IllegalArgumentException("Task description cannot be blank");
        }

        description = description.trim();
        Objects.requireNonNull(status, "Status cannot be null");
        Objects.requireNonNull(createdAt, "createdAt cannot be null");
        Objects.requireNonNull(updatedAt, "updatedAt cannot be null");
    }

    public static Task create(int id, String description){
        LocalDateTime now = LocalDateTime.now();
        return new Task(id, description, Status.TODO, now, now);
    }

    public Task withDescription(String newDesc){
        return new Task(id, newDesc, status, createdAt, LocalDateTime.now());
    }

    public Task withStatus(Status newStatus){
        return new Task(id, description, newStatus, createdAt, LocalDateTime.now());
    }
}
