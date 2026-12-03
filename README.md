# Task Tracker CLI (Pure Java 21+ / 25+)

A zero-dependency command-line and interactive task management tool built in pure Java without external frameworks or third-party JSON libraries. Inspired by the [roadmap.sh Task Tracker](https://roadmap.sh/projects/task-tracker) specification, engineered with **Data-Oriented Programming**, **Functional Combinators**, **Project Loom (Virtual Threads & Structured Concurrency)**, and **crash-safe atomic JSON persistence**.

---

## Key Features & Architecture

* **Zero External Dependencies:** Uses only the Java Standard Library (`java.base`)—including a custom recursive-descent JSON parser and serializer (`JsonCodec`) with full string-escape handling.
* **Data-Oriented & Functional Design:**
    * Immutable domain entities modeled with Java `record`s (`Task`) and compact validation constructors.
    * Exhaustive algebraic data types (ADTs) using `sealed` interfaces (`Command`, `Result<T>`, `TaskService.Outcome`) with Java 21+ pattern matching.
    * Railway-oriented error handling (`Result.map`, `Result.flatMap`) and composable `Predicate<Task>` combinators (`TaskPredicates`).
* **Modern Concurrency (Virtual Threads & Structured Concurrency):**
    * `WatcherService` pairs `java.nio.file.WatchService` with `StructuredTaskScope` to monitor `tasks.json` for external edits while concurrently listening for user quit input on lightweight Virtual Threads.
    * `TaskStore` uses `ReentrantLock` (carrier-thread friendly) and temporary-file `ATOMIC_MOVE` writes to prevent JSON corruption on crashes.
* **Dual Execution Modes:**
    * **One-Shot CLI Mode:** Standard positional commands (`add`, `update`, `delete`, `mark-in-progress`, `mark-done`, `list`, `search`, `stats`, `watch`).
    * **Interactive REPL Mode:** Invoking with no arguments launches a quote-aware `task-cli>` interactive shell.

---

## Project Structure

```text
task-tracker-cli/
├── src/
│   ├── Main.java                      # Entry point (CLI router + interactive REPL shell)
│   ├── model/
│   │   ├── Status.java                # Task lifecycle enum (todo, in-progress, done)
│   │   └── Task.java                  # Immutable Task record with wither methods
│   ├── fp/
│   │   ├── Result.java                # Sealed Result<T> monad (Success / Failure)
│   │   └── TaskPredicates.java        # Higher-order Predicate combinators
│   ├── json/
│   │   └── JsonCodec.java             # Hand-rolled JSON serializer & recursive-descent parser
│   ├── storage/
│   │   └── TaskStore.java             # Atomic file persistence with ReentrantLock
│   ├── cli/
│   │   ├── Command.java               # Sealed Command ADT
│   │   ├── CommandParser.java         # Positional argument validator & parser
│   │   └── ConsoleRenderer.java       # ANSI table, progress bar, and status badge renderer
│   └── service/
│       ├── TaskRepository.java        # Atomic state-transformation contract
│       ├── TaskService.java           # Pure stream-based domain operations
│       └── WatcherService.java        # Live WatchService + StructuredTaskScope dashboard
└── out/
```

---

## Prerequisites

* **JDK 25** (or JDK 21+ with `--enable-preview` for preview `StructuredTaskScope` APIs).
* Verify your Java version:
  ```bash
  java -version
  ```

---

## Getting Started: Compile & Run

### 1. Compile the Project

**On Windows (PowerShell):**
```powershell
mkdir -Force out
Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName } > sources.txt
javac --enable-preview --release 25 -d out "@sources.txt"
Remove-Item sources.txt
```

**On Linux / macOS:**
```bash
mkdir -p out
javac --enable-preview --release 25 -d out $(find src -name "*.java")
```

### 2. Run in Interactive Shell Mode
Launch with no arguments to enter the interactive `task-cli>` prompt:
```bash
java --enable-preview -cp out Main
```

### 3. Run in One-Shot CLI Mode
Pass positional arguments directly:
```bash
java --enable-preview -cp out Main add "Implement custom JSON parser"
java --enable-preview -cp out Main list
```

*(Optional)* Point to a custom storage file using the `-Dtask.storage` system property (defaults to `./tasks.json`):
```bash
java --enable-preview -Dtask.storage=/path/to/custom-tasks.json -cp out Main list
```

---

## Usage & Commands

| Command | Description | Example |
| :--- | :--- | :--- |
| `add "<description>"` | Add a new task (starts as `todo`) | `add "Write unit tests"` |
| `update <id> "<description>"` | Update an existing task's description | `update 1 "Write integration tests"` |
| `delete <id>` | Delete a task by ID | `delete 1` |
| `mark-in-progress <id>` | Set a task's status to `in-progress` | `mark-in-progress 2` |
| `mark-done <id>` | Set a task's status to `done` | `mark-done 2` |
| `list` | List all tasks in an aligned table | `list` |
| `list <status>` | Filter tasks (`todo`, `in-progress`, `done`) | `list done` |
| `search "<keyword>"` | Case-insensitive search across descriptions | `search "JSON"` |
| `stats` | Display completion percentage & progress bar | `stats` |
| `watch` | Open live auto-refreshing terminal dashboard | `watch` |
| `help` | Display command reference | `help` |

### Example Workflow

```text
task-cli> add "Design domain records and sealed interfaces"
✓ Task added successfully (ID: 1)

task-cli> add "Build recursive-descent JSON parser"
✓ Task added successfully (ID: 2)

task-cli> mark-in-progress 2
✓ Task 2 marked as in-progress.

task-cli> list
All Tasks
  ID   | STATUS        | DESCRIPTION                                 | UPDATED
  ---------------------------------------------------------------------------------------
  1    | [todo]        | Design domain records and sealed interfaces | 2026-12-03 15:20
  2    | [in-progress] | Build recursive-descent JSON parser         | 2026-12-03 15:21

task-cli> stats
Task Progress
  [██████████░░░░░░░░░░] 50% (1/2 done)
  Todo: 1 | In Progress: 0 | Done: 1
```

---

## Optional: Create a `task-cli` Shortcut Command

To run `task-cli` directly instead of typing `java --enable-preview -cp out Main`:

**Windows (`task-cli.bat`):**
```bat
@echo off
java --enable-preview -cp "%~dp0out" Main %*
```

**Linux / macOS (`task-cli`):**
```bash
#!/usr/bin/env bash
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec java --enable-preview -cp "$DIR/out" Main "$@"
```

Make it executable with `chmod +x task-cli`, then run `./task-cli add "Ship release"`.

---

## Contributing

Contributions are welcome! To keep the project aligned with its core engineering goals, please follow these guidelines:

1. **Zero External Dependencies:** Do not add Maven/Gradle plugins or third-party libraries (such as Jackson, Gson, or Picocli). All features must use standard JDK (`java.base`) APIs.
2. **Favor Immutability & Functional Pipelines:** Model new commands and outcomes as `record` variants inside `sealed` interfaces, propagate expected errors via `Result<T>`, and keep state transformations pure.
3. **Workflow:**
  * Fork the repository and create a feature branch (`git checkout -b feat/your-feature`).
  * Ensure the project compiles cleanly with zero warnings under `javac --enable-preview --release 25`.
  * Verify both CLI positional arguments and interactive shell behavior before opening a pull request.
