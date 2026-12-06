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

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Instant

class EmbPowerBiTest {

    @Test
    fun theQueryHostIsTheApiTwinOfTheRedirectCluster() {
        val page = "var resolvedClusterUri = 'https://wabi-east-asia-a-primary-redirect.analysis.windows.net';"
        page.toClusterApiUri() shouldBe "https://wabi-east-asia-a-primary-api.analysis.windows.net"

        val fixed = """{"FixedClusterUri":"https://wabi-west-europe-e-redirect.analysis.windows.net/"}"""
        fixed.toClusterApiUri() shouldBe "https://wabi-west-europe-e-api.analysis.windows.net"
    }

    @Test
    fun theDatasetIsReadFromTheReportMetadata() {
        // The metadata document repeats keys with different casing, which is why only the number is read
        """{"annotationsEnabled":true,"id":1351667,"modelId":1446602,"objectId":"bb3d7b6b"}""".toModelId() shouldBe
            1446602
    }

    @Test
    fun rowsAreDecodedFromTheirFieldCodes() {
        val body = """
            {"results":[{"result":{"data":{
              "descriptor":{"Select":[
                {"Value":"G0","Name":"CAMS.Station"},
                {"Value":"M0","Name":"Sum(CAMS.PM10AQI)"}
              ]},
              "dsr":{"DS":[{"PH":[{"DM0":[
                {"S":[{"N":"G0","T":1},{"N":"M0","T":1}],"C":["Manila","44L"]},
                {"C":["Quezon City","12L"]}
              ]}]}]}
            }}}]}
        """.trimIndent()

        val rows = decodeRows(body)
        rows.map { it["CAMS.Station"]?.toString() } shouldContainExactly listOf("\"Manila\"", "\"Quezon City\"")
        rows.map { it["Sum(CAMS.PM10AQI)"]?.toString() } shouldContainExactly listOf("44", "12")
    }

    @Test
    fun theReadingTimeIsDecodedFromEpochMilliseconds() {
        val body = """
            {"results":[{"result":{"data":{
              "descriptor":{"Select":[{"Value":"M0","Name":"Min(CAMS.Date_Time)"}]},
              "dsr":{"DS":[{"PH":[{"DM1":[{"S":[{"N":"M0","T":7}],"M0":1796536800000}]}]}]}
            }}}]}
        """.trimIndent()

        decodeRows(body).single()["Min(CAMS.Date_Time)"]?.toString() shouldBe "\"2026-12-06T06:00:00Z\""
    }

    @Test
    fun anUnreadablePayloadYieldsNoRows() {
        decodeRows("""{"results":[]}""").shouldContainExactly(emptyList())
        decodeRows("<html>login</html>").shouldContainExactly(emptyList())
    }

    @Test
    fun aStationReportsTheWorseOfItsTwoSubindices() {
        val pm10 = listOf(row("Manila", 44), row("Quezon City", 12), row("Pasig", 31))
        val pm25 = listOf(row("Manila", 38), row("Quezon City", 57))
        val updated = listOf(
            mapOf("Min(CAMS.Date_Time)" to kotlinx.serialization.json.JsonPrimitive("2026-12-06T02:00:00Z"))
        )

        val report = embReportOf(pm10, pm25, updated)

        report.stations.map { it.name } shouldContainExactly listOf("Manila", "Quezon City", "Pasig")
        report.stations.map { it.aqi } shouldContainExactly listOf(44, 57, 31)
        report.dataClock shouldBe "2026-12-06 02:00"
        report.fetchedAt.toInstant() shouldBe Instant.parse("2026-12-06T02:00:00Z")
    }

    @Test
    fun aReportWithoutReadingsFallsBackToTheFetchTime() {
        val report = embReportOf(pm10 = emptyList(), pm25 = emptyList(), updated = emptyList())

        report.stations.shouldContainExactly(emptyList())
        report.dataClock shouldBe null
    }

    private fun row(station: String, aqi: Int): Map<String, kotlinx.serialization.json.JsonElement> {
        return mapOf(
            "CAMS.Station" to kotlinx.serialization.json.JsonPrimitive(station),
            "Sum(CAMS.PM10AQI)" to kotlinx.serialization.json.JsonPrimitive(aqi),
            "Sum(CAMS.PM25AQI)" to kotlinx.serialization.json.JsonPrimitive(aqi)
        )
    }
}
