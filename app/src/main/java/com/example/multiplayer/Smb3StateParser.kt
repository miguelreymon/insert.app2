package com.example.multiplayer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class Smb3RamSnapshot(
    val currentPlayer: Int, // 0 = Mario (P1), 1 = Luigi (P2)
    val world: Int,         // 1..8
    val marioLives: Int,    // 0..99
    val luigiLives: Int,    // 0..99
    val levelTimer: Int = 0,// 0..999 (from $05EE-$05F0 while inside level)
    val score: Int = 0      // 24-bit score * 10 (from $0715-$0717)
)

/**
 * Parses FCEUmm libretro save states (`serializeState()`) to inspect the exact
 * NES 2KB internal RAM ($0000-$07FF) for Super Mario Bros. 3 (NES):
 * - $05EE..$05F0: Level timer digits (hundreds, tens, ones)
 * - $0715..$0717: Score (24-bit big-endian * 10)
 * - $0726: Current player (0x00 = Mario, 0x01 = Luigi)
 * - $0727: Current world index (0x00..0x07 -> World 1..8)
 * - $0736: Mario remaining lives (0xFF = Game Over / 0)
 * - $0737: Luigi remaining lives (0xFF = Game Over / 0)
 */
object Smb3StateParser {
    private const val NES_RAM_SIZE = 2048
    private const val ADDR_TIMER_HUNDREDS = 0x05EE
    private const val ADDR_TIMER_TENS = 0x05EF
    private const val ADDR_TIMER_ONES = 0x05F0
    private const val ADDR_SCORE_HIGH = 0x0715
    private const val ADDR_SCORE_MID = 0x0716
    private const val ADDR_SCORE_LOW = 0x0717
    private const val ADDR_CURRENT_PLAYER = 0x0726
    private const val ADDR_WORLD = 0x0727
    private const val ADDR_MARIO_LIVES = 0x0736
    private const val ADDR_LUIGI_LIVES = 0x0737

    private fun readIntLE(buf: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 4 > buf.size) return -1
        return (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)
    }

    fun extractNesRamFromFceummState(stateBytes: ByteArray): ByteArray? {
        if (stateBytes.size < 32 + NES_RAM_SIZE) return null

        // 1. Primary path: walk FCEUmm FCS section -> subsection tree
        if (stateBytes[0] == 'F'.code.toByte() &&
            stateBytes[1] == 'C'.code.toByte() &&
            stateBytes[2] == 'S'.code.toByte()
        ) {
            var pos = 16
            while (pos + 5 <= stateBytes.size) {
                val sectionId = stateBytes[pos].toInt() and 0xFF
                if (sectionId == 0 || sectionId == 0xFF) break
                val sectionSize = readIntLE(stateBytes, pos + 1)
                if (sectionSize <= 0 || pos + 5 + sectionSize > stateBytes.size) break
                val sectionEnd = pos + 5 + sectionSize

                var sub = pos + 5
                while (sub + 8 <= sectionEnd) {
                    val t0 = stateBytes[sub].toInt() and 0xFF
                    val t1 = stateBytes[sub + 1].toInt() and 0xFF
                    val t2 = stateBytes[sub + 2].toInt() and 0xFF
                    val t3 = stateBytes[sub + 3].toInt() and 0xFF
                    if (t0 == 0 && t1 == 0 && t2 == 0 && t3 == 0) break

                    val subSize = readIntLE(stateBytes, sub + 4)
                    if (subSize < 0 || sub + 8 + subSize > sectionEnd) break

                    if (t0 == 'R'.code && t1 == 'A'.code && t2 == 'M'.code && t3 == 0 && subSize == NES_RAM_SIZE) {
                        return stateBytes.copyOfRange(sub + 8, sub + 8 + NES_RAM_SIZE)
                    }
                    sub += 8 + subSize
                }
                pos = sectionEnd
            }
        }

        // 2. Fallback scan: locate exact "RAM\0" tag followed by 2048 LE length
        for (i in 16..(stateBytes.size - 8 - NES_RAM_SIZE)) {
            if (stateBytes[i] == 'R'.code.toByte() &&
                stateBytes[i + 1] == 'A'.code.toByte() &&
                stateBytes[i + 2] == 'M'.code.toByte() &&
                stateBytes[i + 3] == 0.toByte()
            ) {
                val prev = stateBytes[i - 1].toInt() and 0xFF
                val isUpperPrefix = prev in 'A'.code..'Z'.code
                val chunkSize = readIntLE(stateBytes, i + 4)
                if (!isUpperPrefix && chunkSize == NES_RAM_SIZE) {
                    return stateBytes.copyOfRange(i + 8, i + 8 + NES_RAM_SIZE)
                }
            }
        }
        return null
    }

    fun parseSmb3Snapshot(stateBytes: ByteArray): Smb3RamSnapshot? {
        val ram = extractNesRamFromFceummState(stateBytes) ?: return null
        val rawPlayer = ram[ADDR_CURRENT_PLAYER].toInt() and 0xFF
        val currentPlayer = if (rawPlayer == 1) 1 else 0
        val rawWorld = ram[ADDR_WORLD].toInt() and 0xFF
        val world = (rawWorld + 1).coerceIn(1, 8)
        val rawMario = ram[ADDR_MARIO_LIVES].toInt() and 0xFF
        val rawLuigi = ram[ADDR_LUIGI_LIVES].toInt() and 0xFF
        val marioLives = if (rawMario == 0xFF) 0 else rawMario.coerceIn(0, 99)
        val luigiLives = if (rawLuigi == 0xFF) 0 else rawLuigi.coerceIn(0, 99)

        val dH = ram[ADDR_TIMER_HUNDREDS].toInt() and 0xFF
        val dT = ram[ADDR_TIMER_TENS].toInt() and 0xFF
        val dO = ram[ADDR_TIMER_ONES].toInt() and 0xFF
        val levelTimer = if (dH in 0..9 && dT in 0..9 && dO in 0..9) {
            dH * 100 + dT * 10 + dO
        } else 0

        val sH = ram[ADDR_SCORE_HIGH].toInt() and 0xFF
        val sM = ram[ADDR_SCORE_MID].toInt() and 0xFF
        val sL = ram[ADDR_SCORE_LOW].toInt() and 0xFF
        val rawScore = ((sH shl 16) or (sM shl 8) or sL) * 10
        val score = if (rawScore in 0..9_999_990) rawScore else 0

        return Smb3RamSnapshot(
            currentPlayer = currentPlayer,
            world = world,
            marioLives = marioLives,
            luigiLives = luigiLives,
            levelTimer = levelTimer,
            score = score
        )
    }

    fun gzipCompress(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream(data.size / 2)
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    fun gzipDecompress(compressed: ByteArray): ByteArray? {
        return runCatching {
            GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
        }.getOrNull()
    }
}
