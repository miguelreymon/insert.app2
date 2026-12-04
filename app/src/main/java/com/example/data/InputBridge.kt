package com.example.data

import android.view.KeyEvent
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LibretroDroid

data class SystemPadSpec(
    val id: String,
    val assetFile: String,
    val buttonMap: Map<String, Int>
)

object InputBridge {

    /**
     * Tabla de asignación para NES.
     * Correspondencia física del RetroPad:
     * - 'B' (izquierda en NES) -> KEYCODE_BUTTON_A (cara sur)
     * - 'A' (derecha en NES) -> KEYCODE_BUTTON_B (cara este)
     * NOTA: Si en algún juego/núcleo A y B salen invertidos, intercambia aquí BUTTON_A <-> BUTTON_B.
     */
    val NES_MAP = mapOf(
        "UP" to KeyEvent.KEYCODE_DPAD_UP,
        "DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
        "LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
        "RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "B" to KeyEvent.KEYCODE_BUTTON_A,
        "A" to KeyEvent.KEYCODE_BUTTON_B,
        "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
        "START" to KeyEvent.KEYCODE_BUTTON_START
    )

    /**
     * Tabla de asignación para Super Nintendo (SNES).
     * Correspondencia física del RetroPad:
     * - 'B' (abajo/sur) -> KEYCODE_BUTTON_A
     * - 'A' (derecha/este) -> KEYCODE_BUTTON_B
     * - 'Y' (izquierda/oeste) -> KEYCODE_BUTTON_X
     * - 'X' (arriba/norte) -> KEYCODE_BUTTON_Y
     * NOTA: Si algún núcleo lee A/B o X/Y distinto, ajusta solo estos 4 valores en SNES_MAP.
     */
    val SNES_MAP = mapOf(
        "UP" to KeyEvent.KEYCODE_DPAD_UP,
        "DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
        "LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
        "RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "B" to KeyEvent.KEYCODE_BUTTON_A,
        "A" to KeyEvent.KEYCODE_BUTTON_B,
        "Y" to KeyEvent.KEYCODE_BUTTON_X,
        "X" to KeyEvent.KEYCODE_BUTTON_Y,
        "L" to KeyEvent.KEYCODE_BUTTON_L1,
        "R" to KeyEvent.KEYCODE_BUTTON_R1,
        "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
        "START" to KeyEvent.KEYCODE_BUTTON_START
    )

    /**
     * Tabla de asignación para PlayStation 1 (DualShock).
     * Correspondencia física del RetroPad:
     * - 'CROSS' (abajo/sur) -> KEYCODE_BUTTON_A
     * - 'CIRCLE' (derecha/este) -> KEYCODE_BUTTON_B
     * - 'SQUARE' (izquierda/oeste) -> KEYCODE_BUTTON_X
     * - 'TRIANGLE' (arriba/norte) -> KEYCODE_BUTTON_Y
     * NOTA: En juegos japoneses (o si prefieres invertir confirmar/cancelar), intercambia aquí
     * CROSS <-> CIRCLE (KEYCODE_BUTTON_A <-> KEYCODE_BUTTON_B).
     */
    val PS1_MAP = mapOf(
        "UP" to KeyEvent.KEYCODE_DPAD_UP,
        "DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
        "LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
        "RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "CROSS" to KeyEvent.KEYCODE_BUTTON_A,
        "CIRCLE" to KeyEvent.KEYCODE_BUTTON_B,
        "SQUARE" to KeyEvent.KEYCODE_BUTTON_X,
        "TRIANGLE" to KeyEvent.KEYCODE_BUTTON_Y,
        "L1" to KeyEvent.KEYCODE_BUTTON_L1,
        "R1" to KeyEvent.KEYCODE_BUTTON_R1,
        "L2" to KeyEvent.KEYCODE_BUTTON_L2,
        "R2" to KeyEvent.KEYCODE_BUTTON_R2,
        "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
        "START" to KeyEvent.KEYCODE_BUTTON_START
    )

    /**
     * Respaldo universal por posición física del RetroPad cuando el usuario elige
     * manualmente otra skin de mando distinta al sistema en ejecución.
     */
    private val FALLBACK_BUTTON_MAP = mapOf(
        "UP" to KeyEvent.KEYCODE_DPAD_UP,
        "DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
        "LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
        "RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "B" to KeyEvent.KEYCODE_BUTTON_A,
        "A" to KeyEvent.KEYCODE_BUTTON_B,
        "Y" to KeyEvent.KEYCODE_BUTTON_X,
        "X" to KeyEvent.KEYCODE_BUTTON_Y,
        "CROSS" to KeyEvent.KEYCODE_BUTTON_A,
        "CIRCLE" to KeyEvent.KEYCODE_BUTTON_B,
        "SQUARE" to KeyEvent.KEYCODE_BUTTON_X,
        "TRIANGLE" to KeyEvent.KEYCODE_BUTTON_Y,
        "L" to KeyEvent.KEYCODE_BUTTON_L1,
        "R" to KeyEvent.KEYCODE_BUTTON_R1,
        "L1" to KeyEvent.KEYCODE_BUTTON_L1,
        "R1" to KeyEvent.KEYCODE_BUTTON_R1,
        "L2" to KeyEvent.KEYCODE_BUTTON_L2,
        "R2" to KeyEvent.KEYCODE_BUTTON_R2,
        "SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
        "START" to KeyEvent.KEYCODE_BUTTON_START
    )

    /**
     * Tabla única de sistemas: id normalizado -> archivo de skin HTML y mapa de botones.
     * Para añadir nuevos sistemas (p. ej. Mega Drive) basta con agregar una entrada aquí.
     */
    val SYSTEM_TABLE: Map<String, SystemPadSpec> = mapOf(
        "nes" to SystemPadSpec(
            id = "nes",
            assetFile = "pad/pad-nes.html",
            buttonMap = NES_MAP
        ),
        "snes" to SystemPadSpec(
            id = "snes",
            assetFile = "pad/pad-snes.html",
            buttonMap = SNES_MAP
        ),
        "ps1" to SystemPadSpec(
            id = "ps1",
            assetFile = "pad/pad-ps1.html",
            buttonMap = PS1_MAP
        )
    )

    /**
     * Normaliza el nombre del emulador/sistema/core a una clave de SYSTEM_TABLE ("nes", "snes", "ps1").
     */
    fun resolveSystemId(systemOrCore: String?): String {
        val raw = systemOrCore?.trim()?.lowercase().orEmpty()
        if (raw.isEmpty()) return "nes"
        return when {
            raw.contains("snes") ||
                raw.contains("super") ||
                raw.contains("sfc") ||
                raw.contains("snes9x") ||
                raw.contains("arcade") ||
                raw.contains("fbneo") ||
                raw.contains("mame") -> "snes"
            raw.contains("psp") ||
                raw.contains("portable") ||
                raw.contains("ppsspp") ||
                raw.contains("dreamcast") ||
                raw.contains("flycast") ||
                raw == "dc" ||
                raw.contains("ps1") ||
                raw.contains("psx") ||
                raw.contains("playstation") ||
                raw.contains("pcsx") ||
                raw.contains("64") ||
                raw.contains("n64") ||
                raw.contains("mupen64") ||
                raw.contains("parallel_n64") ||
                raw == "ps" -> "ps1"
            raw.contains("nes") ||
                raw.contains("famicom") ||
                raw.contains("fceumm") ||
                raw.contains("ngp") ||
                raw.contains("neogeo pocket") ||
                raw.contains("mednafen_ngp") ||
                raw == "fc" -> "nes"
            else -> if (SYSTEM_TABLE.containsKey(raw)) raw else "nes"
        }
    }

    fun getSystemSpec(system: String?): SystemPadSpec {
        val id = resolveSystemId(system)
        return SYSTEM_TABLE[id] ?: SYSTEM_TABLE.getValue("nes")
    }

    fun getPadAssetPath(system: String?): String = getSystemSpec(system).assetFile

    fun getButtonMap(system: String?): Map<String, Int> = getSystemSpec(system).buttonMap

    /**
     * Mapeo de botones del mando móvil a teclas de navegación en la interfaz de Android TV (menús/biblioteca).
     */
    fun getMenuKeyCode(button: String): Int? {
        return when (button.uppercase()) {
            "UP" -> KeyEvent.KEYCODE_DPAD_UP
            "DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
            "LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
            "RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
            "A", "CROSS" -> KeyEvent.KEYCODE_DPAD_CENTER
            "B", "CIRCLE" -> KeyEvent.KEYCODE_BACK
            "START" -> KeyEvent.KEYCODE_ENTER
            "SELECT", "TRIANGLE" -> KeyEvent.KEYCODE_MENU
            else -> null
        }
    }

    /**
     * Convierte los KeyEvent de Android (estándar Xbox/RetroPad usados en NES_MAP, SNES_MAP y PS1_MAP)
     * al formato interno que espera GLRetroView.sendKeyEvent (A<->B y X<->Y intercambiados, igual que
     * GamepadsManager.getGamepadKeyEvent en LibretroDroid).
     */
    private fun toLibretroPadKeyCode(keyCode: Int): Int {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
            KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
            else -> keyCode
        }
    }

    /**
     * Envía la entrada de botón del mando web al emulador nativo LibretroDroid.
     * Traduce el botón según el sistema activo (NES, SNES o PS1) al RetroPad de LibretroDroid.
     */
    fun sendPad(
        retroView: GLRetroView?,
        player: Int,
        button: String,
        down: Boolean,
        system: String = "nes"
    ) {
        if (retroView == null) return
        val buttonMap = getButtonMap(system)
        val normalizedBtn = button.uppercase()
        val code = buttonMap[normalizedBtn] ?: FALLBACK_BUTTON_MAP[normalizedBtn] ?: return
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP // 0 = DOWN, 1 = UP
        val retroKey = toLibretroPadKeyCode(code)
        retroView.sendKeyEvent(action, retroKey, player)
    }

    /**
     * Envía el movimiento de las palancas analógicas (L / R) al núcleo de LibretroDroid
     * usando GLRetroView.sendMotionEvent con MOTION_SOURCE_ANALOG_LEFT / MOTION_SOURCE_ANALOG_RIGHT.
     */
    fun sendAxis(
        retroView: GLRetroView?,
        player: Int,
        stick: String,
        x: Float,
        y: Float
    ) {
        if (retroView == null) return
        val source = when (stick.uppercase()) {
            "L" -> LibretroDroid.MOTION_SOURCE_ANALOG_LEFT
            "R" -> LibretroDroid.MOTION_SOURCE_ANALOG_RIGHT
            else -> return
        }
        retroView.sendMotionEvent(
            source,
            x.coerceIn(-1f, 1f),
            y.coerceIn(-1f, 1f),
            player
        )
    }
}
