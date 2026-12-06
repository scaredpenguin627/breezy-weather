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

package org.breezyweather.ui.common.widgets.trend

import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.breezyweather.ui.common.widgets.trend.chart.trendValueCoordinate
import org.breezyweather.unit.formatting.trendLabelDecimals
import org.breezyweather.unit.temperature.TemperatureUnit
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The trend chart maps a range of values onto the height of the plotting area, and prints a label
 * next to each point: a label must only ever appear at one height.
 */
class TrendValueScaleTest {

    private val chartHeight = 273f
    private val chartBottom = 300f

    /** Values are decidegrees Celsius, as stored by [org.breezyweather.unit.temperature.Temperature]. */
    private val lowest = 271f
    private val highest = 320f

    private fun height(value: Float, highest: Float = this.highest, lowest: Float = this.lowest): Int {
        return trendValueCoordinate(
            chartHeight = chartHeight,
            chartBottom = chartBottom,
            value = value,
            max = highest,
            min = lowest
        ).roundToInt()
    }

    private fun labelFor(deciCelsius: Int): String = String.format(Locale.US, "%.1f", deciCelsius / 10.0)

    @Test
    fun theRangeIsMappedOntoThePlottingArea() {
        height(highest) shouldBe (chartBottom - chartHeight).roundToInt()
        height(lowest) shouldBe chartBottom.roundToInt()
        height((lowest + highest) / 2) shouldBe (chartBottom - chartHeight / 2).roundToInt()
    }

    @Test
    fun aFlatSeriesIsCentredInsteadOfBeingDividedByZero() {
        val centred = (chartBottom - chartHeight / 2).roundToInt()
        height(305f, 305f, 305f) shouldBe centred
        height(0f, 0f, 0f) shouldBe centred
    }

    @Test
    fun valuesPrintedWithTheSameLabelAreDrawnAtTheSameHeight() {
        // The reported bug: 30.4 °C and 30.5 °C printed "30°" and "31°" almost at one height, while
        // two hours printed "30°" sat tens of pixels apart. With the labels printed at the precision
        // of the plotted data, the printed number identifies the height.
        val decimals = trendLabelDecimals(
            unit = TemperatureUnit.CELSIUS,
            highest = highest.toDouble(),
            lowest = lowest.toDouble()
        )
        decimals shouldBe 1

        val heightsByLabel = mutableMapOf<String, Int>()
        for (deci in lowest.toInt()..highest.toInt()) {
            val label = labelFor(deci)
            val y = height(deci.toFloat())
            heightsByLabel.put(label, y)?.let { previous -> previous shouldBe y }
        }
        // And every printed label owns its own height.
        heightsByLabel.values.toSet().size shouldBe heightsByLabel.size
    }

    @Test
    fun differentLabelsAreNeverFlattenedTogether() {
        val decimals = trendLabelDecimals(
            unit = TemperatureUnit.CELSIUS,
            highest = highest.toDouble(),
            lowest = lowest.toDouble()
        )
        val span = (highest - lowest) / 10.0
        // One label step is worth a handful of pixels of the chart.
        val pixelsPerLabelStep = chartHeight * 10.0.pow(-decimals.toDouble()) / span
        pixelsPerLabelStep.toInt() shouldBeGreaterThan 2
    }
}
