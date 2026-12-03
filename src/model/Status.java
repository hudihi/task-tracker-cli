package model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum Status {
    TODO("todo"),
    IN_PROGRESS("in-progress"),
    DONE("done");

    private final String label;


    Status(String label){
        this.label = label;
    }

    public String label(){
        return label;
    }

    public static Optional<Status> parse(String raw) {
        if (raw == null || raw.isBlank()){
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase();

        return Arrays.stream(values())
                .filter(status -> status.label.equals(normalized)
                || status.name().equalsIgnoreCase(normalized))
                .findFirst();
    }

}
