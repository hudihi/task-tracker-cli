package json;

import fp.Result;
import model.Status;
import model.Task;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class JsonCodec {
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private JsonCodec() {
    }

    // --- Serialization ---

    public static String serializeTasks(List<Task> tasks) {
        if (tasks.isEmpty()) {
            return "[]";
        }
        return tasks.stream()
                .map(JsonCodec::serializeTask)
                .collect(Collectors.joining(",\n", "[\n", "\n]"));
    }

    private static String serializeTask(Task task) {
        return """
                {
                  "id": %d,
                  "description": "%s",
                  "status": "%s",
                  "createdAt": "%s",
                  "updatedAt": "%s"
                }""".formatted(
                task.id(),
                escape(task.description()),
                task.status().label(),
                task.createdAt().format(ISO),
                task.updatedAt().format(ISO)
        );
    }

    private static String escape(String raw) {
        StringBuilder sb = new StringBuilder(raw.length() + 8);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    // --- Deserialization (Recursive-Descent Parser) ---

    public static Result<List<Task>> parseTasks(String json) {
        if (json == null || json.isBlank()) {
            return Result.ok(List.of());
        }
        try {
            Parser parser = new Parser(json);
            List<Task> tasks = parser.parseTaskArray();
            return Result.ok(List.copyOf(tasks));
        } catch (IllegalArgumentException e) {
            return Result.fail("Corrupted tasks.json: " + e.getMessage());
        }
    }

    private static final class Parser {
        private final String src;
        private int pos;

        Parser(String src) {
            this.src = src;
            this.pos = 0;
        }

        List<Task> parseTaskArray() {
            skipWhitespace();
            expect('[');
            skipWhitespace();

            List<Task> list = new ArrayList<>();
            if (peek() == ']') {
                pos++;
                skipWhitespace();
                ensureEnd();
                return list;
            }

            while (true) {
                skipWhitespace();
                list.add(parseTaskObject());
                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == ']') {
                    pos++;
                    break;
                } else {
                    throw error("Expected ',' or ']' in task array");
                }
            }

            skipWhitespace();
            ensureEnd();
            return list;
        }

        private Task parseTaskObject() {
            expect('{');
            skipWhitespace();

            Map<String, Object> fields = new HashMap<>();
            if (peek() != '}') {
                while (true) {
                    skipWhitespace();
                    String key = parseString();
                    skipWhitespace();
                    expect(':');
                    skipWhitespace();
                    Object value = parseValue();
                    fields.put(key, value);

                    skipWhitespace();
                    char next = peek();
                    if (next == ',') {
                        pos++;
                    } else if (next == '}') {
                        pos++;
                        break;
                    } else {
                        throw error("Expected ',' or '}' in task object");
                    }
                }
            } else {
                pos++;
            }

            return mapToTask(fields);
        }

        private Object parseValue() {
            char c = peek();
            if (c == '"') {
                return parseString();
            } else if (c == '-' || Character.isDigit(c)) {
                return parseInt();
            }
            throw error("Unexpected value token '" + c + "'");
        }

        private int parseInt() {
            int start = pos;
            if (peek() == '-') {
                pos++;
            }
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
            try {
                return Integer.parseInt(src.substring(start, pos));
            } catch (NumberFormatException e) {
                throw error("Invalid integer");
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw error("Unterminated escape sequence");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > src.length()) {
                                throw error("Invalid unicode escape");
                            }
                            String hex = src.substring(pos, pos + 4);
                            pos += 4;
                            sb.append((char) Integer.parseInt(hex, 16));
                        }
                        default -> throw error("Unknown escape '\\" + esc + "'");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw error("Unterminated string literal");
        }

        private Task mapToTask(Map<String, Object> fields) {
            if (!(fields.get("id") instanceof Integer id)) {
                throw new IllegalArgumentException("Missing or invalid 'id'");
            }
            if (!(fields.get("description") instanceof String desc)) {
                throw new IllegalArgumentException("Missing or invalid 'description'");
            }
            if (!(fields.get("status") instanceof String statusStr)) {
                throw new IllegalArgumentException("Missing or invalid 'status'");
            }
            if (!(fields.get("createdAt") instanceof String createdStr)) {
                throw new IllegalArgumentException("Missing or invalid 'createdAt'");
            }
            if (!(fields.get("updatedAt") instanceof String updatedStr)) {
                throw new IllegalArgumentException("Missing or invalid 'updatedAt'");
            }

            Status status = Status.parse(statusStr)
                    .orElseThrow(() -> new IllegalArgumentException("Invalid status: " + statusStr));

            try {
                LocalDateTime createdAt = LocalDateTime.parse(createdStr, ISO);
                LocalDateTime updatedAt = LocalDateTime.parse(updatedStr, ISO);
                return new Task(id, desc, status, createdAt, updatedAt);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Invalid ISO timestamp: " + e.getMessage());
            }
        }

        private void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        private char peek() {
            if (pos >= src.length()) {
                throw error("Unexpected end of JSON input");
            }
            return src.charAt(pos);
        }

        private void expect(char expected) {
            char actual = peek();
            if (actual != expected) {
                throw error("Expected '" + expected + "' but found '" + actual + "'");
            }
            pos++;
        }

        private void ensureEnd() {
            if (pos != src.length()) {
                throw error("Trailing characters after JSON root");
            }
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at index " + pos);
        }
    }
}