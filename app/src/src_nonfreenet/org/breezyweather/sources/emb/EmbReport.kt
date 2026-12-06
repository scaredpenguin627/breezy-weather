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

package org.breezyweather.sources.emb

import kotlinx.serialization.Serializable
import org.breezyweather.common.serializer.DateSerializer
import java.util.Date

/**
 * The reading of the DENR-EMB report, as the source exposes it.
 */
@Serializable
internal data class EmbReport(
    /** When the report itself was last updated, not when it was read. */
    @Serializable(DateSerializer::class) val fetchedAt: Date,
    /** The clock printed on the report, in its own wording. */
    val dataClock: String? = null,
    val stations: List<EmbStation>,
)

@Serializable
internal data class EmbStation(
    val name: String,
    // Maximum of the station's PM10 and PM2.5 subindices. Neither value is a concentration.
    val aqi: Int? = null,
)
