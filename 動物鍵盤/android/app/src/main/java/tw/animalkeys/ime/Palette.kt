package tw.animalkeys.ime

/** 鍵盤配色。[fn] 是功能鍵，[action] 是確認鍵，[accent] 是強調色（首選字、游標、漣漪）。 */
class Palette(
    val bg: Int, val key: Int, val fn: Int, val pressed: Int, val shadow: Int,
    val text: Int, val hint: Int, val accent: Int, val onAccent: Int, val action: Int, val onAction: Int, val dark: Boolean,
) {
    companion object {
        /** 簡約灰藍：接近一般手機鍵盤的樣子 */
        val plainDark = Palette(
            bg = c(0x2A2A2C), key = c(0x47464A), fn = c(0x3E4760), pressed = c(0x66708F), shadow = 0,
            text = c(0xE6E4E9), hint = c(0xC4C2C9), accent = c(0xADC3FA), onAccent = c(0x14213F),
            action = c(0x3E4760), onAction = c(0xE3E8F8), dark = true,
        )
        val plainLight = Palette(
            bg = c(0xEDEEF4), key = c(0xFFFFFF), fn = c(0xD2DAEE), pressed = c(0xB7C6EA), shadow = 0x1A000000,
            text = c(0x1C1D22), hint = c(0x5C5F69), accent = c(0x35549E), onAccent = c(0xFFFFFF),
            action = c(0xBACAF0), onAction = c(0x14213F), dark = false,
        )
        /** 貓咪暖色：主色取自橘貓 */
        val light = Palette(
            bg = c(0xF3E9DD), key = c(0xFFFFFF), fn = c(0xE0D1BF), pressed = c(0xF8D3A2), shadow = 0x33000000,
            text = c(0x33261C), hint = c(0x7E6B5A), accent = c(0xC2571A), onAccent = c(0xFFFFFF),
            action = c(0xC2571A), onAction = c(0xFFFFFF), dark = false,
        )
        val dark = Palette(
            bg = c(0x1F1B18), key = c(0x3B342E), fn = c(0x2C2622), pressed = c(0x7A4E22), shadow = 0x66000000,
            text = c(0xF6ECE2), hint = c(0xB9A797), accent = c(0xF0A050), onAccent = c(0x2A1A0C),
            action = c(0xF0A050), onAction = c(0x2A1A0C), dark = true,
        )

        private fun c(rgb: Int) = rgb or (0xFF shl 24)
        fun of(warm: Boolean, night: Boolean) = if (warm) (if (night) dark else light) else if (night) plainDark else plainLight
    }
}
