# Terminal Emulator Task

This is a terminal emulator in Kotlin using Swing. It supports standard CLI commands and has a scrollable buffer.

### Requirements

* **JDK 11** or higher
* **Gradle** (use the wrapper)

### Setup

1. **Build**
   ```bash
   ./gradlew build
   ```

2. **Run**
   ```bash
   ./gradlew run
   ```

### Commands

* `ls` – List (simulated) files
* `echo [text]` – Print text
* `pwd` – Print directory
* `whoami` – Current user
* `date` – Current date/time
* `clear` – Clear screen
* `help` – Show commands
* `exit` – Close emulator

### Navigation

* **Enter**: Execute command
* **Backspace**: Delete
* **Arrows**: Move cursor
* **Home/End**: Jump to start/end
* **Scrolling**: Use scrollbars

### Implementation

* **Language**: Kotlin
* **UI**: Swing (`JFrame`, `JTextPane`)
* **Logic**:
    * `TerminalBuffer`: Manages the grid, colors, and scrollback.
    * `CommandProcessor`: Executes input.
    * `TerminalWindow`: Rendering and events.
