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

import org.breezyweather.unit.WeatherUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10

/**
 * Part of a chart height that a printed label is allowed to miss its plotted point by: below 1%,
 * a label looks like it is drawn at its own value.
 */
private const val MAX_LABEL_ERROR_FRACTION = 0.01

/**
 * Number of decimals a trend-chart label needs for a series spanning [span] display units, so that
 * the printed number and the plotted height agree.
 *
 * Labels are rounded, while trend charts plot the exact value. A label rounded to 0 decimals can
 * therefore sit half a degree away from its point, which is why two different temperatures could be
 * printed at the same height, and the same temperature at two different heights. Printing one more
 * decimal moves the rounding error below [MAX_LABEL_ERROR_FRACTION] of the chart height, without
 * flattening the curve the way rounding the plotted values would.
 *
 * @param span the plotted range (max - min) expressed in the unit the label is printed in
 * @param maxDecimals the finest precision worth printing, usually the precision of the data
 * @return 0 when whole units are already precise enough for that range, otherwise 1 (or up to
 * [maxDecimals] for extremely narrow ranges)
 */
fun trendLabelDecimals(span: Double, maxDecimals: Int = 1): Int {
    if (!span.isFinite() || span <= 0.0 || maxDecimals <= 0) return 0
    val errorBudget = MAX_LABEL_ERROR_FRACTION * span * 2.0
    return ceil(-log10(errorBudget)).toInt().coerceIn(0, maxDecimals)
}

/**
 * Same as [trendLabelDecimals], for a series plotted between [lowest] and [highest] reference
 * values and labelled in [unit].
 */
fun trendLabelDecimals(unit: WeatherUnit, highest: Double?, lowest: Double?, maxDecimals: Int = 1): Int {
    if (highest == null || lowest == null) return 0
    return trendLabelDecimals(
        span = abs(unit.convertFromReference(highest) - unit.convertFromReference(lowest)),
        maxDecimals = maxDecimals
    )
}
