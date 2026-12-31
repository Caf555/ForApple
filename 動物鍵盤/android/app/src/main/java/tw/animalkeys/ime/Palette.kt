package tw.animalkeys.ime

/** 鍵盤配色，主色取自角色。 */
class Palette(
    val bg: Int, val key: Int, val fn: Int, val pressed: Int, val shadow: Int,
    val text: Int, val hint: Int, val accent: Int, val onAccent: Int, val dark: Boolean,
) {
    companion object {
        val light = Palette(
            bg = 0xFFF3E9DD.toInt(), key = 0xFFFFFFFF.toInt(), fn = 0xFFE0D1BF.toInt(), pressed = 0xFFF8D3A2.toInt(),
            shadow = 0x33000000, text = 0xFF33261C.toInt(), hint = 0xFF7E6B5A.toInt(),
            accent = 0xFFC2571A.toInt(), onAccent = 0xFFFFFFFF.toInt(), dark = false,
        )
        val dark = Palette(
            bg = 0xFF1F1B18.toInt(), key = 0xFF3B342E.toInt(), fn = 0xFF2C2622.toInt(), pressed = 0xFF7A4E22.toInt(),
            shadow = 0x66000000, text = 0xFFF6ECE2.toInt(), hint = 0xFFB9A797.toInt(),
            accent = 0xFFF0A050.toInt(), onAccent = 0xFF2A1A0C.toInt(), dark = true,
        )
    }
}
