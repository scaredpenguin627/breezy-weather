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

package org.breezyweather.unit.formatting

import io.kotest.matchers.shouldBe
import org.breezyweather.unit.ratio.RatioUnit
import org.breezyweather.unit.temperature.TemperatureUnit
import org.junit.jupiter.api.Test

/**
 * Trend charts plot the exact value while labels are rounded, so the precision of the label decides
 * whether two different temperatures can be printed at the same height.
 */
class TrendLabelDecimalsTest {

    @Test
    fun wideSeriesKeepWholeNumbers() {
        // 20%..95% relative humidity: a whole percent is 1.3% of the chart height.
        trendLabelDecimals(span = 75.0) shouldBe 0
        // A 0..200 air quality index.
        trendLabelDecimals(span = 200.0) shouldBe 0
    }

    @Test
    fun narrowTemperatureSeriesPrintOneDecimal() {
        // A 25..34 °C week: half a degree would be 5% of the chart height, 0.1 °C only 0.5%.
        trendLabelDecimals(span = 9.0) shouldBe 1
        trendLabelDecimals(span = 4.0) shouldBe 1
        // Already at the finest precision worth printing, never more.
        trendLabelDecimals(span = 0.5) shouldBe 1
        trendLabelDecimals(span = 0.5, maxDecimals = 2) shouldBe 2
    }

    @Test
    fun degradesGracefully() {
        trendLabelDecimals(span = 0.0) shouldBe 0
        trendLabelDecimals(span = -3.0) shouldBe 0
        trendLabelDecimals(span = Double.NaN) shouldBe 0
        trendLabelDecimals(span = 9.0, maxDecimals = 0) shouldBe 0
    }

    @Test
    fun theRangeOfASeriesIsConvertedToTheUnitOfItsLabels() {
        // Values are stored in decidegrees Celsius: 25..34 °C spans 9 °C.
        trendLabelDecimals(TemperatureUnit.CELSIUS, highest = 340.0, lowest = 250.0) shouldBe 1
        trendLabelDecimals(TemperatureUnit.FAHRENHEIT, highest = 340.0, lowest = 250.0) shouldBe 1
        // Ratios are stored in per mille: 20%..95% spans 75 points.
        trendLabelDecimals(RatioUnit.PERCENT, highest = 950.0, lowest = 200.0) shouldBe 0
        trendLabelDecimals(TemperatureUnit.CELSIUS, highest = null, lowest = 250.0) shouldBe 0
    }

    @Test
    fun theChosenPrecisionBoundsTheRoundingError() {
        // Whenever the range allows it, a label is within 1% of the chart height of its point.
        listOf(8.0, 9.0, 20.0, 60.0, 120.0).forEach { span ->
            val decimals = trendLabelDecimals(span)
            val error = 0.5 * Math.pow(10.0, -decimals.toDouble())
            (error / span <= 0.01 || decimals == 1) shouldBe true
        }
    }
}
