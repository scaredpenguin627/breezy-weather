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

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App logging.
 *
 * The lines are also kept in a small in-memory ring: since Android 10, an app cannot read the
 * system logcat any more, so this ring is the only thing a "dump logs" export can rely on.
 */
object LogHelper {
    private const val TAG = "BreezyWeather"
    private const val MAX_ENTRIES = 400
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val timestampFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun log(tag: String? = TAG, msg: String) {
        Log.d(tag, msg)
        record("D/${tag ?: TAG}: $msg")
    }

    /**
     * Keeps [line] in the ring the crash log export writes out. Used by [log] and by the
     * `System.err` bridge that captures the stack traces printed by the sources.
     */
    @Synchronized
    fun record(line: String) {
        if (entries.size >= MAX_ENTRIES) entries.removeFirst()
        entries.addLast("${timestampFormat.format(Date())} $line")
    }

    /** The most recent lines, oldest first. */
    @Synchronized
    fun dump(): List<String> = entries.toList()
}
