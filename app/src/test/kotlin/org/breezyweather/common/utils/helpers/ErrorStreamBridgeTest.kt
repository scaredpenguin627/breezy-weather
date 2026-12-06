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

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ErrorStreamBridgeTest {

    @Test
    fun stackTracesPrintedByTheSourcesReachTheLogRing() {
        // The sources report failures with printStackTrace(), which is the only trace a "dump logs"
        // export can show: apps cannot read the system logcat since Android 10.
        ErrorStreamBridge.install()

        System.err.println("java.util.concurrent.TimeoutException: The source did not signal an event")

        (LogHelper.dump().any { it.contains("TimeoutException") }) shouldBe true
    }

    @Test
    fun theRoundedLogHelperEntriesAreRecordedToo() {
        LogHelper.record("D/BreezyWeather: Refresh error: Data refresh failed")

        (LogHelper.dump().any { it.contains("Refresh error: Data refresh failed") }) shouldBe true
    }
}
