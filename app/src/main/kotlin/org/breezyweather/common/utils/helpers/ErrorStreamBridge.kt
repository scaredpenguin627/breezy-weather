/*
 * This file is part of Breezy Weather.
 *
 * Breezy Weather is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, version 3 of the License.
 *
 * Breezy Weather is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Breezy Weather. If not, see <https://www.gnu.org/licenses/>.
 */

package org.breezyweather.common.utils.helpers

import java.io.OutputStream
import java.io.PrintStream

/**
 * Mirrors `System.err` into the [LogHelper] ring.
 *
 * The weather sources report their failures by printing a stack trace, which ends up on
 * `System.err` and, from Android 10 on, in a log an app is not allowed to read back. Tapping a
 * stack trace at the moment it is printed keeps the "dump logs" export useful.
 */
object ErrorStreamBridge {
    private const val MAX_LINE_LENGTH = 4000

    fun install() {
        val standardError = System.err ?: return
        System.setErr(PrintStream(TeeOutputStream(standardError), true, Charsets.UTF_8.name()))
    }

    private class TeeOutputStream(
        private val standardError: OutputStream,
    ) : OutputStream() {
        private val line = StringBuilder()

        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            try {
                standardError.write(b, off, len)
            } catch (_: Throwable) {
                // Never break the app because the console is gone.
            }
            for (i in off until off + len) {
                val c = b[i].toInt().toChar()
                if (c == '\n') {
                    recordLine()
                } else if (line.length < MAX_LINE_LENGTH) {
                    line.append(c)
                }
            }
        }

        override fun flush() {
            try {
                standardError.flush()
            } catch (_: Throwable) {
                // Same as above.
            }
            recordLine()
        }

        private fun recordLine() {
            val content = line.toString().trimEnd()
            line.setLength(0)
            if (content.isNotBlank()) LogHelper.record("E/System.err: $content")
        }
    }
}
