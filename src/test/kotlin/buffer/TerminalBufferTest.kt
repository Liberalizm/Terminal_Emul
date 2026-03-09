package terminal.buffer

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import terminal.config.Colors

class TerminalBufferTest {

    @Test
    fun `test initial state`() {
        val buffer = TerminalBuffer(80, 24, 100)
        assertEquals(0, buffer.getCursorPosition().first)
        assertEquals(0, buffer.getCursorPosition().second)
        assertEquals(24, buffer.getLineCount())
        assertEquals(' ', buffer.getCharAt(0, 0))
    }

    @Test
    fun `test cursor movement`() {
        val buffer = TerminalBuffer(80, 24, 100)
        buffer.setCursorPosition(10, 5)
        assertEquals(Pair(10, 5), buffer.getCursorPosition())

        buffer.moveCursor(5, -2)
        assertEquals(Pair(15, 3), buffer.getCursorPosition())

        buffer.moveCursor(-20, -10)
        assertEquals(Pair(0, 0), buffer.getCursorPosition())

        buffer.moveCursor(100, 100)
        assertEquals(Pair(79, 23), buffer.getCursorPosition())
    }

    @Test
    fun `test write text`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("Hello")
        assertEquals(Pair(5, 0), buffer.getCursorPosition())
        assertEquals("Hello     ", buffer.getLine(0))

        buffer.write(" World")
        // "Hello Worl" should be on line 0, 'd' should wrap to line 1
        assertEquals("Hello Worl", buffer.getLine(0))
        assertEquals("d         ", buffer.getLine(1))
        assertEquals(Pair(1, 1), buffer.getCursorPosition())
    }

    @Test
    fun `test insert text`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("Hello")
        buffer.setCursorPosition(2, 0)
        buffer.insert("XY")
        // "HeXYllo   "
        assertEquals("HeXYllo   ", buffer.getLine(0))
        assertEquals(Pair(4, 0), buffer.getCursorPosition())
    }

    @Test
    fun `test scrollback`() {
        val buffer = TerminalBuffer(10, 3, 2)
        buffer.write("Line 1\n")
        buffer.write("Line 2\n")
        buffer.write("Line 3\n")
        // Screen should have "Line 3", " ", " " (Wait, write("Line 1\n") moves to Line 2)
        // write("Line 1\n"): Line 0 gets "Line 1", cursor at (0,1)
        // write("Line 2\n"): Line 1 gets "Line 2", cursor at (0,2)
        // write("Line 3\n"): Line 2 gets "Line 3", cursor at (0,2) and scrolls!
        // After "Line 1\n": Screen: ["Line 1", "", ""], Cursor: (0,1)
        // After "Line 2\n": Screen: ["Line 1", "Line 2", ""], Cursor: (0,2)
        // After "Line 3\n": 
        //   'L' written at (0,2)
        //   'i' written at (1,2)
        //   ...
        //   '\n' triggered:
        //     scrollDown(): Line 0 moves to scrollback, Line 1 becomes Line 0, Line 2 becomes Line 1, Line 2 is new empty.
        //     cursor moves to (0,2)
        
        assertEquals(4, buffer.getLineCount()) // 1 in scrollback, 3 on screen
        assertEquals("Line 1    ", buffer.getLine(0))
        assertEquals("Line 2    ", buffer.getLine(1))
        assertEquals("Line 3    ", buffer.getLine(2))
        assertEquals("          ", buffer.getLine(3))
    }

    @Test
    fun `test attributes`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.setForeground(Colors.Red)
        buffer.setStyle(StyleFlag.BOLD, true)
        buffer.write("A")
        
        val attrs = buffer.getAttributesAt(0, 0)
        assertEquals(Colors.Red, attrs.first.color)
        assertFalse(attrs.first.isDefault)
        assertTrue(attrs.third.contains(StyleFlag.BOLD))
        
        buffer.setStyle(StyleFlag.BOLD, false)
        buffer.write("B")
        val attrsB = buffer.getAttributesAt(1, 0)
        assertFalse(attrsB.third.contains(StyleFlag.BOLD))
    }

    @Test
    fun `test clear screen`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("Some text")
        buffer.clearScreen()
        assertEquals("          ", buffer.getLine(0))
        assertEquals(Pair(0, 0), buffer.getCursorPosition())
    }

    @Test
    fun `test wide characters`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("A😊B")
        // 'A' at 0, '😊' at 1 and 2, 'B' at 3. Cursor at 4.
        assertEquals(Pair(4, 0), buffer.getCursorPosition())
        assertEquals("A😊B      ", buffer.getLine(0))
        
        buffer.setCursorPosition(9, 0)
        buffer.write("😊")
        // 😊 should wrap to next line because it needs 2 cells and only 1 is available.
        // On new line, it takes (0,1) and (1,1), cursor ends up at (2,1).
        assertEquals(Pair(2, 1), buffer.getCursorPosition())
    }

    @Test
    fun `test ansi escape sequences`() {
        val buffer = TerminalBuffer(10, 5, 10)
        // Red Foreground: \u001B[31m
        buffer.write("\u001B[31mRed")
        val attrs = buffer.getAttributesAt(0, 0)
        assertEquals(Colors.Red, attrs.first.color)
        
        // Reset: \u001B[0m
        buffer.write("\u001B[0mWhite")
        val attrs2 = buffer.getAttributesAt(3, 0)
        assertEquals(Colors.White, attrs2.first.color)
        
        // Bold: \u001B[1m
        buffer.write("\u001B[1mBold")
        val attrs3 = buffer.getAttributesAt(8, 0) 
        assertTrue(attrs3.third.contains(StyleFlag.BOLD))
        
        // TrueColor: \u001B[38;2;255;100;50m
        buffer.write("\u001B[38;2;255;100;50mTrue")
        // "RedWhiteBo" is 10 chars, so "ld" starts at (0,1)
        // "True" starts at (2,1)
        val attrs4 = buffer.getAttributesAt(2, 1) 
        assertEquals(0xFF6432, attrs4.first.color)
    }

    @Test
    fun `test resize`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("Hello")
        buffer.resize(20, 10)
        assertEquals(20, buffer.width)
        assertEquals(10, buffer.height)
        assertEquals("Hello               ", buffer.getLine(0))
        
        buffer.resize(5, 5)
        assertEquals("Hello", buffer.getLine(0))
    }

    @Test
    fun `test terminal end`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("Hello")
        assertEquals(Pair(5, 0), buffer.getTerminalEnd())
        
        buffer.write("\nWorld")
        assertEquals(Pair(5, 1), buffer.getTerminalEnd())
        
        buffer.setCursorPosition(2, 0)
        buffer.write("XY")
        // Terminal end should still be at (5, 1) because we overwrote in the middle
        assertEquals(Pair(5, 1), buffer.getTerminalEnd())
        
        buffer.setCursorPosition(5, 1)
        buffer.write("!!!")
        assertEquals(Pair(8, 1), buffer.getTerminalEnd())
    }

    @Test
    fun `test delete char at`() {
        val buffer = TerminalBuffer(10, 5, 10)
        buffer.write("Hello")
        buffer.deleteCharAt(1, 0)
        // "Hllo "
        assertEquals("Hllo      ", buffer.getLine(0))
        assertEquals(Pair(4, 0), buffer.getTerminalEnd())
    }

    @Test
    fun `test absolute coordinates`() {
        val buffer = TerminalBuffer(10, 3, 5)
        buffer.write("L1\nL2\nL3\nL4")
        // After L3\n: L1 and L2 are in scrollback. L3 is on line 0 of screen.
        // Wait, L1\n -> Cursor at (0,1). L2\n -> Cursor at (0,2). L3\n -> scrolls. L1 in scrollback.
        // L1\n: L0="L1", Cursor=(0,1)
        // L2\n: L1="L2", Cursor=(0,2)
        // L3\n: L2="L3", Cursor=(0,2), scrolls. L0 goes to scrollback.
        // Screen: [L1, L2, L3], Cursor=(0,2)? No, newLine() calls scrollDown() then moves to (0,2).
        
        // Let's check getAbsoluteCursorPosition
        buffer.clearAll()
        buffer.write("A") // (1,0) abs (1,0)
        assertEquals(Pair(1, 0), buffer.getAbsoluteCursorPosition())
        
        buffer.write("\nB") // (1,1) abs (1,1)
        assertEquals(Pair(1, 1), buffer.getAbsoluteCursorPosition())
        
        buffer.write("\nC") // (1,2) abs (1,2)
        assertEquals(Pair(1, 2), buffer.getAbsoluteCursorPosition())
        
        buffer.write("\nD") // scrolls. Screen has ["B", "C", "D"]. Cursor at (1,2). Scrollback has ["A"].
        // abs row = scrollback.size (1) + cursorY (2) = 3.
        assertEquals(Pair(1, 3), buffer.getAbsoluteCursorPosition())
    }
}
