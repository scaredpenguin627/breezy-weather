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

import android.content.Context
import breezyweather.domain.location.model.Location
import breezyweather.domain.source.SourceFeature
import breezyweather.domain.weather.model.AirQuality
import breezyweather.domain.weather.wrappers.AirQualityWrapper
import breezyweather.domain.weather.wrappers.WeatherWrapper
import dagger.hilt.android.qualifiers.ApplicationContext
import io.reactivex.rxjava3.core.Observable
import org.breezyweather.common.exceptions.InvalidOrIncompleteDataException
import org.breezyweather.common.exceptions.OutdatedServerDataException
import org.breezyweather.common.exceptions.UnsupportedFeatureException
import org.breezyweather.common.preference.Preference
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named

class EmbService @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("JsonClient") jsonClient: Retrofit.Builder,
) : EmbServiceStub() {

    override val privacyPolicyUrl =
        "https://privacy.microsoft.com/privacystatement"
    override val attributionLinks = mapOf("DENR-EMB NCR" to "https://ncr.emb.gov.ph/realtimeairmonitoring/")

    /** Nothing to configure: the report is read from the source itself. */
    override val isConfigured = true

    override fun getPreferences(context: Context): List<Preference> = emptyList()

    private val powerBi by lazy {
        EmbPowerBi(
            context,
            jsonClient.baseUrl("https://app.powerbi.com/").build().create(EmbPowerBiApi::class.java)
        )
    }

    override fun requestWeather(
        context: Context,
        location: Location,
        requestedFeatures: List<SourceFeature>,
    ): Observable<WeatherWrapper> {
        if (SourceFeature.AIR_QUALITY !in requestedFeatures ||
            !isFeatureSupportedForLocation(location, SourceFeature.AIR_QUALITY)
        ) {
            return Observable.error(UnsupportedFeatureException())
        }
        return powerBi.request().map { report ->
            WeatherWrapper(airQuality = report.toAirQuality(location, System.currentTimeMillis()))
        }
    }
}

internal fun EmbReport.toAirQuality(location: Location, nowMillis: Long): AirQualityWrapper {
    // The report is read live, but EMB can still stop updating it: a snapshot nobody refreshed is
    // not something to show as the current air quality.
    if (nowMillis - fetchedAt.time > TimeUnit.DAYS.toMillis(1)) {
        throw OutdatedServerDataException()
    }
    val observations = stations.mapNotNull { station ->
        station.aqi?.takeIf { it >= 0 }?.let { station.name to it }
    }.toMap()
    val nearest = EmbServiceStub.nearestStation(location, observations.keys) ?: throw InvalidOrIncompleteDataException()
    return AirQualityWrapper(
        current = AirQuality(
            reportedAqi = observations.getValue(nearest),
            reportedStation = nearest,
            reportedClock = dataClock?.takeIf { it.isNotBlank() }
        ),
        fetchedAt = fetchedAt
    )
}
