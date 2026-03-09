package terminal

import terminal.render.TerminalWindow
import terminal.buffer.TerminalBuffer
import terminal.config.Config
import terminal.processor.CommandProcessor

fun main() {
    val buffer = TerminalBuffer(Config.TerminalWidth, Config.TerminalHeight, Config.BufferSize)
    val processor = CommandProcessor(buffer)
    val window = TerminalWindow(buffer) { command ->
        processor.processCommand(command)
    }
}