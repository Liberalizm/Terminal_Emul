package terminal.processor

import terminal.buffer.TerminalBuffer
import terminal.buffer.StyleFlag
import terminal.config.Colors

class CommandProcessor(private val buffer: TerminalBuffer) {

    init {
        printPrompt()
    }

    fun printPrompt() {
        buffer.setForeground(Colors.BrightGreen)
        buffer.write("fake_terminal@mashine")
        buffer.setForeground(Colors.White)
        buffer.write(" $ ")
    }

    fun processCommand(commandLine: String) {
        val trimmedCommand = commandLine.trim()
        if (trimmedCommand.isEmpty()) {
            printPrompt()
            return
        }

        val parts = trimmedCommand.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0]
        val args = parts.getOrNull(1) ?: ""

        when (cmd) {
            "ls" -> {
                buffer.setForeground(Colors.BrightBlue)
                buffer.setStyle(StyleFlag.BOLD, true)
                buffer.write("Documents  Downloads  Music  Pictures  Videos\n")
                buffer.setStyle(StyleFlag.BOLD, false)
                buffer.setForeground(Colors.White)
            }
            "echo" -> {
                val output = if (args.startsWith("-e ")) {
                    args.substring(3)
                        .replace("\\e", "\u001B")
                        .replace("\\033", "\u001B")
                        .replace("\\x1B", "\u001B")
                } else args
                buffer.write(output + "\n")
            }
            "help" -> {
                buffer.setForeground(Colors.BrightYellow)
                buffer.write("Available commands: ls, echo, help, clear, pwd, whoami, date, exit\n")
                buffer.setForeground(Colors.White)
            }
            "clear" -> {
                buffer.clearAll()
            }
            "exit" -> {
                buffer.write("Goodbye! Closing terminal...\n")
            }
            "pwd" -> {
                buffer.write("/home/fake_terminal\n")
            }
            "whoami" -> {
                buffer.write("fake_terminal\n")
            }
            "date" -> {
                buffer.write(java.util.Date().toString() + "\n")
            }
            else -> {
                buffer.setForeground(Colors.BrightRed)
                buffer.write("Command not found: $cmd\n")
                buffer.setForeground(Colors.White)
            }
        }
        printPrompt()
    }
}
