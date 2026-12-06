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

import io.reactivex.rxjava3.core.Observable
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * The anonymous "publish to web" protocol of Power BI, which is where DENR-EMB publishes the Metro
 * Manila real-time air quality report. The page itself holds no data: it embeds a report that is
 * queried in three steps (see [EmbPowerBi]).
 */
internal interface EmbPowerBiApi {
    @GET
    @Headers(
        "Accept: text/html,*/*",
        "Origin: https://app.powerbi.com",
        "Referer: https://app.powerbi.com/"
    )
    fun getReportPage(@Url url: String): Observable<ResponseBody>

    @GET
    @Headers(
        "Accept: application/json, text/plain, */*",
        "Origin: https://app.powerbi.com",
        "Referer: https://app.powerbi.com/"
    )
    fun getModelInfo(
        @Url url: String,
        @Header("X-PowerBI-ResourceKey") resourceKey: String,
    ): Observable<ResponseBody>

    @POST
    @Headers(
        "Accept: application/json, text/plain, */*",
        "Content-Type: application/json;charset=UTF-8",
        "Origin: https://app.powerbi.com",
        "Referer: https://app.powerbi.com/"
    )
    fun queryReport(
        @Url url: String,
        @Header("X-PowerBI-ResourceKey") resourceKey: String,
        @Header("RequestId") requestId: String,
        @Header("ActivityId") activityId: String,
        @Body body: RequestBody,
    ): Observable<ResponseBody>
}
