package terminal.processor

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import terminal.buffer.TerminalBuffer
import terminal.buffer.StyleFlag
import terminal.config.Colors

class CommandProcessorTest {

    @Test
    fun `test initial prompt`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        val line = buffer.getLine(0).trim()
        assertEquals("fake_terminal@mashine $", line)
    }

    @Test
    fun `test initial prompt coloring`() {
        val buffer = TerminalBuffer(80, 24, 100)
        CommandProcessor(buffer)
        
        // "fake_terminal@mashine" should be BrightGreen
        val attrs = buffer.getAttributesAt(0, 0)
        assertEquals(Colors.BrightGreen, attrs.first.color)
        
        // " $ " should be White
        val attrsSpace = buffer.getAttributesAt(21, 0)
        assertEquals(Colors.White, attrsSpace.first.color)
    }

    @Test
    fun `test ls coloring`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        buffer.write("ls\n")
        processor.processCommand("ls")
        
        // "Documents" on line 1 should be BrightBlue and BOLD
        val attrs = buffer.getAttributesAt(0, 1)
        assertEquals(Colors.BrightBlue, attrs.first.color)
        assertTrue(attrs.third.contains(StyleFlag.BOLD))
    }

    @Test
    fun `test error coloring`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        buffer.write("unknown_cmd\n")
        processor.processCommand("unknown_cmd")
        
        // Error message should be BrightRed
        val attrs = buffer.getAttributesAt(0, 1)
        assertEquals(Colors.BrightRed, attrs.first.color)
    }

    @Test
    fun `test echo command`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer) // Writes prompt at (0,0)
        
        val command = "echo Hello World"
        // Simulate what TerminalWindow does:
        // 1. User types
        buffer.write(command)
        // 2. User presses Enter
        buffer.write("\n")
        // 3. Command is processed
        processor.processCommand(command)
        
        assertEquals("fake_terminal@mashine $ echo Hello World", buffer.getLine(0).trim())
        assertEquals("Hello World", buffer.getLine(1).trim())
        assertEquals("fake_terminal@mashine $", buffer.getLine(2).trim())
    }

    @Test
    fun `test echo with escape sequences`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        val command = "echo -e \\e[31mRed Text\\e[0m"
        buffer.write(command)
        buffer.write("\n")
        processor.processCommand(command)
        
        // "Red Text" on line 1 should be Red
        val attrs = buffer.getAttributesAt(0, 1)
        assertEquals(Colors.Red, attrs.first.color)
    }

    @Test
    fun `test ls command`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        val command = "ls"
        buffer.write(command)
        buffer.write("\n")
        processor.processCommand(command)
        
        assertEquals("Documents  Downloads  Music  Pictures  Videos", buffer.getLine(1).trim())
        assertEquals("fake_terminal@mashine $", buffer.getLine(2).trim())
    }

    @Test
    fun `test help command`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        val command = "help"
        buffer.write(command)
        buffer.write("\n")
        processor.processCommand(command)
        
        assertTrue(buffer.getLine(1).contains("Available commands"))
        assertEquals("fake_terminal@mashine $", buffer.getLine(2).trim())
    }

    @Test
    fun `test unknown command`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        val command = "unknown"
        buffer.write(command)
        buffer.write("\n")
        processor.processCommand(command)
        
        assertEquals("Command not found: unknown", buffer.getLine(1).trim())
    }

    @Test
    fun `test clear command`() {
        val buffer = TerminalBuffer(80, 24, 100)
        val processor = CommandProcessor(buffer)
        
        buffer.write("echo text\n")
        processor.processCommand("echo text")
        
        processor.processCommand("clear")
        
        // After clear, only the prompt should remain on the first line
        assertEquals("fake_terminal@mashine $", buffer.getLine(0).trim())
        assertEquals("", buffer.getLine(1).trim())
    }
}
