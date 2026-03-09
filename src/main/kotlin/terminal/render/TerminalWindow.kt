package terminal.render

import terminal.buffer.StyleFlag
import terminal.buffer.TerminalBuffer
import terminal.config.Config
import javax.swing.*
import javax.swing.text.StyleConstants
import java.awt.Font
import java.awt.Color
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent

class TerminalWindow(private val buffer: TerminalBuffer, private val onCommand: (String) -> Unit = {}) {
    private val frame = JFrame("Terminal Emulator")
    private val textPane = JTextPane()
    private val scrollPane = JScrollPane(textPane)
    private val currentCommand = StringBuilder()
    private var commandStartCol = 0
    private var commandStartAbsRow = 0

    init {
        frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE

        textPane.isEditable = false
        textPane.font = Font("Monospaced", Font.PLAIN, 14)
        textPane.background = Color(Config.DefaultBackgroundColor)
        textPane.foreground = Color(Config.DefaultForegroundColor)
        textPane.caretColor = Color.WHITE

        scrollPane.horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS
        scrollPane.verticalScrollBarPolicy = JScrollPane.VERTICAL_SCROLLBAR_ALWAYS

        textPane.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                val keyCode = e.keyCode
                val isShiftPressed = e.isShiftDown

                when (keyCode) {
                    KeyEvent.VK_ENTER -> {
                        val cmd = currentCommand.toString()
                        currentCommand.clear()
                        buffer.setCursorPosition(buffer.getTerminalEnd().first, buffer.getTerminalEnd().second)
                        buffer.write("\n")
                        onCommand(cmd)
                        val (curX, curAbsY) = buffer.getAbsoluteCursorPosition()
                        commandStartCol = curX
                        commandStartAbsRow = curAbsY
                        updateView()
                        e.consume()
                    }
                    KeyEvent.VK_BACK_SPACE -> {
                        val (curX, curAbsY) = buffer.getAbsoluteCursorPosition()
                        if (curAbsY > commandStartAbsRow || (curAbsY == commandStartAbsRow && curX > commandStartCol)) {
                            val posInCmd = (curAbsY - commandStartAbsRow) * buffer.width + (curX - commandStartCol)
                            if (posInCmd > 0 && posInCmd <= currentCommand.length) {
                                currentCommand.deleteCharAt(posInCmd - 1)
                                buffer.moveCursor(-1, 0)
                                val (newX, newY) = buffer.getCursorPosition()
                                buffer.deleteCharAt(newX, newY)
                                updateView()
                            }
                        }
                        e.consume()
                    }
                    KeyEvent.VK_LEFT -> {
                        val (curX, curAbsY) = buffer.getAbsoluteCursorPosition()
                        if (curAbsY > commandStartAbsRow || (curAbsY == commandStartAbsRow && curX > commandStartCol)) {
                            buffer.moveCursor(-1, 0)
                            updateView()
                        }
                        e.consume()
                    }
                    KeyEvent.VK_RIGHT -> {
                        val (curX, curAbsY) = buffer.getAbsoluteCursorPosition()
                        val (endX, endAbsY) = buffer.getAbsoluteTerminalEnd()
                        if (curAbsY < endAbsY || (curAbsY == endAbsY && curX < endX)) {
                            buffer.moveCursor(1, 0)
                            updateView()
                        }
                        e.consume()
                    }
                    KeyEvent.VK_HOME -> {
                        val scrollbackSize = buffer.getLineCount() - buffer.height
                        buffer.setCursorPosition(commandStartCol, (commandStartAbsRow - scrollbackSize).coerceAtLeast(0))
                        updateView()
                        e.consume()
                    }
                    KeyEvent.VK_END -> {
                        val (endX, endY) = buffer.getTerminalEnd()
                        buffer.setCursorPosition(endX, endY)
                        updateView()
                        e.consume()
                    }
                }
            }

            override fun keyTyped(e: KeyEvent) {
                val char = e.keyChar
                if (char.code != KeyEvent.VK_ENTER && 
                    char.code != KeyEvent.VK_BACK_SPACE &&
                    char.code != KeyEvent.VK_ESCAPE &&
                    char.code != 65535) {
                    
                    val (curX, curAbsY) = buffer.getAbsoluteCursorPosition()
                    val posInCmd = (curAbsY - commandStartAbsRow) * buffer.width + (curX - commandStartCol)
                    
                    if (posInCmd >= 0 && posInCmd <= currentCommand.length) {
                        currentCommand.insert(posInCmd, char)
                        buffer.insert(char.toString())
                        updateView()
                    }
                }
                e.consume()
            }
        })

        frame.add(scrollPane)
        frame.pack()
        frame.isVisible = true

        updateView()

        val (curX, curAbsY) = buffer.getAbsoluteCursorPosition()
        commandStartCol = curX
        commandStartAbsRow = curAbsY

        textPane.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                val pos = textPane.viewToModel(e.point)
                val width = buffer.width
                val col = pos % (width + 1)
                val row = pos / (width + 1)

                val scrollbackSize = buffer.getLineCount() - buffer.height
                val absRow = scrollbackSize + row
                val (endX, endAbsY) = buffer.getAbsoluteTerminalEnd()

                if (absRow > endAbsY || (absRow == endAbsY && col > endX)) {
                    val (endX_screen, endY_screen) = buffer.getTerminalEnd()
                    buffer.setCursorPosition(endX_screen, endY_screen)
                } else if (absRow < commandStartAbsRow || (absRow == commandStartAbsRow && col < commandStartCol)) {
                    val screenRow = (commandStartAbsRow - scrollbackSize).coerceAtLeast(0)
                    buffer.setCursorPosition(commandStartCol, screenRow)
                } else {
                    buffer.setCursorPosition(col.coerceAtMost(width - 1), row)
                }
                updateView()
            }
        })
    }

    private fun updateView() {
        SwingUtilities.invokeLater {
            val doc = textPane.styledDocument
            doc.remove(0, doc.length)
            
            val totalLines = buffer.getLineCount()
            val startLine = totalLines - buffer.height
            
            for (y in 0 until buffer.height) {
                val lineChars = buffer.getLineCharacters(startLine + y)
                var currentText = ""
                var lastAttrs: Triple<Int, Int, Set<StyleFlag>>? = null

                fun flush() {
                    if (currentText.isNotEmpty()) {
                        val style = textPane.addStyle(null, null)
                        StyleConstants.setForeground(style, Color(lastAttrs!!.first))
                        StyleConstants.setBackground(style, Color(lastAttrs!!.second))
                        StyleConstants.setBold(style, lastAttrs!!.third.contains(StyleFlag.BOLD))
                        StyleConstants.setItalic(style, lastAttrs!!.third.contains(StyleFlag.ITALIC))
                        StyleConstants.setUnderline(style, lastAttrs!!.third.contains(StyleFlag.UNDERLINE))
                        doc.insertString(doc.length, currentText, style)
                        currentText = ""
                    }
                }

                for (cell in lineChars) {
                    if (cell.isContinuation) continue
                    val attrs = Triple(cell.foreground.color, cell.background.color, cell.styles)
                    if (attrs != lastAttrs) {
                        flush()
                        lastAttrs = attrs
                    }
                    currentText += cell.content
                }
                flush()
                
                if (y < buffer.height - 1) {
                    doc.insertString(doc.length, "\n", null)
                }
            }
            
            val (curX, curY) = buffer.getCursorPosition()
            val caretPos = curY * (buffer.width + 1) + curX
            textPane.caretPosition = caretPos.coerceIn(0, doc.length)
        }
    }

    fun write(text: String) {
        buffer.write(text)
        updateView()
    }
}