package terminal.config

object Colors {
    val Black = 0x000000
    val Red = 0x800000
    val Green = 0x008000
    val Yellow = 0x808000
    val Blue = 0x000080
    val Magenta = 0x800080
    val Cyan = 0x008080
    val White = 0xC0C0C0

    val BrightBlack = 0x808080
    val BrightRed = 0xFF0000
    val BrightGreen = 0x00FF00
    val BrightYellow = 0xFFFF00
    val BrightBlue = 0x0000FF
    val BrightMagenta = 0xFF00FF
    val BrightCyan = 0x00FFFF
    val BrightWhite = 0xFFFFFF

    fun toAnsi(hex: Int, isBackground: Boolean = false): String {
        val r = (hex shr 16) and 0xFF
        val g = (hex shr 8) and 0xFF
        val b = hex and 0xFF
        val code = if (isBackground) 48 else 38
        return "\u001B[$code;2;$r;$g;${b}m"
    }

    val Reset = "\u001B[0m"
}