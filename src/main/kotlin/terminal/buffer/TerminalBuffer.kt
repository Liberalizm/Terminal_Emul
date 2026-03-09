package terminal.buffer

import terminal.config.Colors

data class TerminalColor(val color: Int, val isDefault: Boolean = false)

enum class StyleFlag {
    BOLD, ITALIC, UNDERLINE
}

class TerminalCharacter(
    var content: String = " ",
    var foreground: TerminalColor = TerminalColor(Colors.White, isDefault = true),
    var background: TerminalColor = TerminalColor(Colors.Black, isDefault = true),
    var styles: Set<StyleFlag> = emptySet(),
    var isContinuation: Boolean = false
) {
    fun copy(): TerminalCharacter {
        return TerminalCharacter(content, foreground, background, styles, isContinuation)
    }
}

class TerminalBuffer(
    var width: Int,
    var height: Int,
    val maxScrollback: Int
) {
    private var cursorX = 0
    private var cursorY = 0

    private var terminalEndX = 0
    private var terminalEndY = 0

    private var currentForeground = TerminalColor(Colors.White, isDefault = true)
    private var currentBackground = TerminalColor(Colors.Black, isDefault = true)
    private var currentStyles = emptySet<StyleFlag>()

    private val scrollback = mutableListOf<Array<TerminalCharacter>>()
    private var screen = Array(height) { Array(width) { TerminalCharacter() } }

    fun setForeground(color: Int, isDefault: Boolean = false) {
        currentForeground = TerminalColor(color, isDefault)
    }

    fun setBackground(color: Int, isDefault: Boolean = false) {
        currentBackground = TerminalColor(color, isDefault)
    }

    fun setStyle(style: StyleFlag, active: Boolean) {
        currentStyles = if (active) currentStyles + style else currentStyles - style
    }

    fun getCursorPosition(): Pair<Int, Int> = cursorX to cursorY

    fun getAbsoluteCursorPosition(): Pair<Int, Int> = cursorX to (scrollback.size + cursorY)

    fun getTerminalEnd(): Pair<Int, Int> = terminalEndX to terminalEndY

    fun getAbsoluteTerminalEnd(): Pair<Int, Int> = terminalEndX to (scrollback.size + terminalEndY)

    private fun getAnsiColor(code: Int, bright: Boolean): Int {
        return if (bright) {
            when (code) {
                0 -> Colors.BrightBlack
                1 -> Colors.BrightRed
                2 -> Colors.BrightGreen
                3 -> Colors.BrightYellow
                4 -> Colors.BrightBlue
                5 -> Colors.BrightMagenta
                6 -> Colors.BrightCyan
                7 -> Colors.BrightWhite
                else -> Colors.BrightWhite
            }
        } else {
            when (code) {
                0 -> Colors.Black
                1 -> Colors.Red
                2 -> Colors.Green
                3 -> Colors.Yellow
                4 -> Colors.Blue
                5 -> Colors.Magenta
                6 -> Colors.Cyan
                7 -> Colors.White
                else -> Colors.White
            }
        }
    }

    private fun parseSgr(paramsStr: String) {
        val params = paramsStr.split(';').mapNotNull { it.toIntOrNull() }.ifEmpty { listOf(0) }
        var k = 0
        while (k < params.size) {
            val code = params[k]
            when (code) {
                0 -> {
                    currentForeground = TerminalColor(Colors.White, isDefault = true)
                    currentBackground = TerminalColor(Colors.Black, isDefault = true)
                    currentStyles = emptySet()
                }
                1 -> setStyle(StyleFlag.BOLD, true)
                3 -> setStyle(StyleFlag.ITALIC, true)
                4 -> setStyle(StyleFlag.UNDERLINE, true)
                22 -> setStyle(StyleFlag.BOLD, false)
                23 -> setStyle(StyleFlag.ITALIC, false)
                24 -> setStyle(StyleFlag.UNDERLINE, false)
                in 30..37 -> setForeground(getAnsiColor(code - 30, false))
                38 -> {
                    if (k + 1 < params.size) {
                        when (params[k + 1]) {
                            2 -> {
                                if (k + 4 < params.size) {
                                    val r = params[k + 2].coerceIn(0, 255)
                                    val g = params[k + 3].coerceIn(0, 255)
                                    val b = params[k + 4].coerceIn(0, 255)
                                    setForeground((r shl 16) or (g shl 8) or b)
                                    k += 4
                                }
                            }
                            5 -> k += 2
                        }
                    }
                }
                39 -> setForeground(Colors.White, isDefault = true)
                in 40..47 -> setBackground(getAnsiColor(code - 40, false))
                48 -> {
                    if (k + 1 < params.size) {
                        when (params[k + 1]) {
                            2 -> {
                                if (k + 4 < params.size) {
                                    val r = params[k + 2].coerceIn(0, 255)
                                    val g = params[k + 3].coerceIn(0, 255)
                                    val b = params[k + 4].coerceIn(0, 255)
                                    setBackground((r shl 16) or (g shl 8) or b)
                                    k += 4
                                }
                            }
                            5 -> k += 2
                        }
                    }
                }
                49 -> setBackground(Colors.Black, isDefault = true)
                in 90..97 -> setForeground(getAnsiColor(code - 90, true))
                in 100..107 -> setBackground(getAnsiColor(code - 100, true))
            }
            k++
        }
    }

    private fun updateTerminalEnd() {
        if (cursorY > terminalEndY || (cursorY == terminalEndY && cursorX > terminalEndX)) {
            terminalEndX = cursorX
            terminalEndY = cursorY
        }
    }

    fun setCursorPosition(col: Int, row: Int) {
        cursorX = col.coerceIn(0, width - 1)
        cursorY = row.coerceIn(0, height - 1)
    }

    fun moveCursor(dCol: Int, dRow: Int) {
        setCursorPosition(cursorX + dCol, cursorY + dRow)
    }

    // Editing
    fun write(text: String) {
        var i = 0
        while (i < text.length) {
            val char = text[i]
            if (char == '\n') {
                newLine()
                i++
            } else if (char == '\u001B' && i + 1 < text.length && text[i + 1] == '[') {
                val mIndex = text.indexOf('m', i + 2)
                if (mIndex != -1) {
                    parseSgr(text.substring(i + 2, mIndex))
                    i = mIndex + 1
                } else i++
            } else {
                val s = if (char.isHighSurrogate() && i + 1 < text.length) text.substring(i, i + 2) else char.toString()
                
                val isWide = isWideChar(s)
                if (cursorX >= width || (isWide && cursorX == width - 1)) newLine()
                
                screen[cursorY][cursorX] = TerminalCharacter(s, currentForeground, currentBackground, currentStyles)
                if (isWide) {
                    if (cursorX + 1 < width) {
                        screen[cursorY][cursorX + 1] = TerminalCharacter(" ", currentForeground, currentBackground, currentStyles, isContinuation = true)
                        cursorX += 2
                    } else cursorX++
                } else cursorX++
                i += s.length
            }
        }
        updateTerminalEnd()
    }

    fun insert(text: String) {
        var i = 0
        while (i < text.length) {
            val char = text[i]
            if (char == '\n') {
                newLine()
                i++
            } else {
                val s = if (char.isHighSurrogate() && i + 1 < text.length) text.substring(i, i + 2) else char.toString()
                
                val isWide = isWideChar(s)
                if (cursorX >= width || (isWide && cursorX == width - 1)) newLine()

                val shiftCount = if (isWide) 2 else 1
                for (x in width - 1 downTo cursorX + shiftCount) {
                    screen[cursorY][x] = screen[cursorY][x - shiftCount].copy()
                }
                
                screen[cursorY][cursorX] = TerminalCharacter(s, currentForeground, currentBackground, currentStyles)
                if (isWide) {
                    if (cursorX + 1 < width) {
                        screen[cursorY][cursorX + 1] = TerminalCharacter(" ", currentForeground, currentBackground, currentStyles, isContinuation = true)
                        cursorX += 2
                    } else cursorX++
                } else cursorX++
                i += s.length
            }
        }
        updateTerminalEnd()
    }

    fun fillLine(char: Char) {
        val s = char.toString()
        for (x in 0 until width) {
            screen[cursorY][x] = TerminalCharacter(s, currentForeground, currentBackground, currentStyles)
        }
    }

    private fun newLine() {
        cursorX = 0
        if (cursorY < height - 1) {
            cursorY++
        } else {
            scrollDown()
        }
        updateTerminalEnd()
    }

    private fun scrollDown() {
        val scrolledLine = screen[0]
        scrollback.add(scrolledLine)
        if (scrollback.size > maxScrollback) {
            scrollback.removeAt(0)
        }
        for (y in 0 until height - 1) {
            screen[y] = screen[y + 1]
        }
        screen[height - 1] = Array(width) { TerminalCharacter() }
        terminalEndY = (terminalEndY - 1).coerceAtLeast(0)
    }

    fun insertEmptyLineAtBottom() {
        scrollDown()
    }

    fun clearScreen() {
        for (y in 0 until height) {
            screen[y] = Array(width) { TerminalCharacter() }
        }
        cursorX = 0
        cursorY = 0
        terminalEndX = 0
        terminalEndY = 0
    }

    fun clearAll() {
        scrollback.clear()
        clearScreen()
    }

    // Content Access
    fun getCharAt(col: Int, row: Int): Char {
        val content = getCellAt(col, row).content
        return if (content.isEmpty()) ' ' else content[0]
    }

    fun getAttributesAt(col: Int, row: Int): Triple<TerminalColor, TerminalColor, Set<StyleFlag>> {
        val cell = getCellAt(col, row)
        return Triple(cell.foreground, cell.background, cell.styles)
    }

    private fun isWideChar(s: String): Boolean {
        if (s.isEmpty()) return false
        val cp = s.codePointAt(0)
        return (cp in 0x4E00..0x9FFF) || (cp >= 0x1F300)
    }

    private fun getCellAt(col: Int, row: Int): TerminalCharacter {
        return if (row < scrollback.size) {
            scrollback[row][col]
        } else {
            val screenRow = row - scrollback.size
            if (screenRow < height) {
                screen[screenRow][col]
            } else {
                throw IndexOutOfBoundsException("Row $row is out of bounds")
            }
        }
    }

    fun getLine(row: Int): String {
        val line = getLineCharacters(row)
        return line.filter { !it.isContinuation }.joinToString("") { it.content }
    }

    fun getLineCharacters(row: Int): Array<TerminalCharacter> {
        return if (row < scrollback.size) {
            scrollback[row]
        } else {
            val screenRow = row - scrollback.size
            if (screenRow < height) {
                screen[screenRow]
            } else {
                throw IndexOutOfBoundsException("Row $row is out of bounds")
            }
        }
    }

    fun getScreenContent(): String {
        return (0 until height).joinToString("\n") { y ->
            screen[y].filter { !it.isContinuation }.joinToString("") { it.content }
        }
    }

    fun getAllContent(): String {
        val sb = StringBuilder()
        for (line in scrollback) {
            sb.append(line.filter { !it.isContinuation }.joinToString("") { it.content }).append("\n")
        }
        sb.append(getScreenContent())
        return sb.toString()
    }

    fun getLineCount(): Int = scrollback.size + height

    fun deleteLastChar() {
        if (cursorX > 0) {
            cursorX--
            if (screen[cursorY][cursorX].isContinuation) {
                screen[cursorY][cursorX] = TerminalCharacter()
                if (cursorX > 0) {
                    cursorX--
                    screen[cursorY][cursorX] = TerminalCharacter()
                }
            } else screen[cursorY][cursorX] = TerminalCharacter()
        } else if (cursorY > 0) {
            cursorY--
            cursorX = width - 1
            if (screen[cursorY][cursorX].isContinuation) {
                screen[cursorY][cursorX] = TerminalCharacter()
                if (cursorX > 0) {
                    cursorX--
                    screen[cursorY][cursorX] = TerminalCharacter()
                }
            } else screen[cursorY][cursorX] = TerminalCharacter()
        }
        if (cursorY < terminalEndY || (cursorY == terminalEndY && cursorX < terminalEndX)) {
            terminalEndX = cursorX
            terminalEndY = cursorY
        }
    }

    fun deleteCharAt(col: Int, row: Int) {
        if (row < 0 || row >= height || col < 0 || col >= width) return
        
        for (x in col until width - 1) {
            screen[row][x] = screen[row][x + 1].copy()
        }
        screen[row][width - 1] = TerminalCharacter()
        
        if (row == terminalEndY && terminalEndX > col) terminalEndX--
    }

    fun resize(newWidth: Int, newHeight: Int) {
        val newScreen = Array(newHeight) { Array(newWidth) { TerminalCharacter() } }
        
        for (y in 0 until minOf(height, newHeight)) {
            for (x in 0 until minOf(width, newWidth)) {
                newScreen[y][x] = screen[y][x]
            }
        }
        
        for (i in scrollback.indices) {
            val oldLine = scrollback[i]
            val newLine = Array(newWidth) { x ->
                if (x < oldLine.size) oldLine[x] else TerminalCharacter()
            }
            scrollback[i] = newLine
        }

        screen = newScreen
        width = newWidth
        height = newHeight
        cursorX = cursorX.coerceIn(0, width - 1)
        cursorY = cursorY.coerceIn(0, height - 1)
    }
}
