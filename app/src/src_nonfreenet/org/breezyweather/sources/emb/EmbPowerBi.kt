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
import android.util.Base64
import androidx.annotation.RawRes
import io.reactivex.rxjava3.core.Observable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.breezyweather.R
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Reads the DENR-EMB Metro Manila air quality report straight from the Power BI report the EMB
 * website embeds, so the app does not depend on a periodically refreshed copy of it.
 *
 * The anonymous embed protocol is three requests:
 * 1. the report page, to learn the cluster the report lives on;
 * 2. `modelsAndExploration`, to learn the dataset (model) id;
 * 3. `querydata`, to run a fixed semantic query (a "recipe" recorded from the report) and get rows.
 */
internal class EmbPowerBi(
    private val context: Context,
    private val api: EmbPowerBiApi,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun request(): Observable<EmbReport> = Observable.defer {
        api.getReportPage(reportPageUrl())
            .timeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .map { body -> body.use { it.string() }.toClusterApiUri() }
            .flatMap { cluster ->
                api.getModelInfo(
                    url = "$cluster/public/reports/$RESOURCE_KEY/modelsAndExploration?preferReadOnlySession=true",
                    resourceKey = RESOURCE_KEY
                )
                    .timeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .map { body -> cluster to body.use { it.string() }.toModelId() }
            }
            .flatMap { (cluster, modelId) ->
                Observable.zip(
                    runRecipe(cluster, modelId, R.raw.emb_pm10_recipe),
                    runRecipe(cluster, modelId, R.raw.emb_pm25_recipe),
                    runRecipe(cluster, modelId, R.raw.emb_updated_recipe)
                ) { pm10, pm25, updated -> embReportOf(pm10, pm25, updated) }
            }
    }

    private fun runRecipe(
        cluster: String,
        modelId: Long,
        @RawRes recipe: Int,
    ): Observable<List<Map<String, JsonElement?>>> {
        return api.queryReport(
            url = "$cluster/public/reports/querydata?synchronous=true",
            resourceKey = RESOURCE_KEY,
            requestId = UUID.randomUUID().toString(),
            activityId = UUID.randomUUID().toString(),
            body = recipeBody(recipe, modelId).toRequestBody(JSON_MEDIA_TYPE)
        )
            .timeout(QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .map { body -> decodeRows(body.use { it.string() }) }
    }

    private fun recipeBody(@RawRes recipe: Int, modelId: Long): String {
        val text = context.resources.openRawResource(recipe).bufferedReader().use { it.readText() }
        val root = json.parseToJsonElement(text).jsonObject
        return JsonObject(root + ("modelId" to JsonPrimitive(modelId))).toString()
    }

    private fun reportPageUrl(): String {
        // {"k":"<resourceKey>","t":"<tenantId>","m":10}, base64 encoded, is what the EMB iframe embeds
        val embed = """{"k":"$RESOURCE_KEY","t":"$TENANT_ID","m":10}"""
        val encoded = Base64.encodeToString(embed.toByteArray(), Base64.NO_WRAP)
        return "https://app.powerbi.com/view?r=" + URLEncoder.encode(encoded, "UTF-8")
    }

    companion object {
        /** DENR-EMB NCR real-time air quality report, from https://ncr.emb.gov.ph/realtimeairmonitoring/ */
        private const val RESOURCE_KEY = "156a380e-4084-4645-8a01-6a1e845d7416"
        private const val TENANT_ID = "f6f4a692-43b3-433b-92b2-65c4e6ccd920"

        private const val REQUEST_TIMEOUT_SECONDS = 20L
        private const val QUERY_TIMEOUT_SECONDS = 30L
        private val JSON_MEDIA_TYPE = "application/json;charset=UTF-8".toMediaType()
    }
}

/** The cluster that hosts the report, as an `-api` host the query endpoints answer on. */
internal fun String.toClusterApiUri(): String {
    val redirect = RESOLVED_CLUSTER.find(this)?.groupValues?.get(1)
        ?: FIXED_CLUSTER.find(this)?.groupValues?.get(1)
        ?: error("Power BI did not name the cluster of the report")
    val normalized = redirect.trimEnd('/')
    val api = normalized.replace(Regex("-redirect\\."), "-api.")
    if (api == normalized) error("Unexpected Power BI cluster: $normalized")
    return api
}

/** The dataset of the embedded report. It is only a number, so a regex is enough to find it. */
internal fun String.toModelId(): Long {
    return MODEL_ID.find(this)?.groupValues?.get(1)?.toLongOrNull()
        ?: error("Power BI did not name the dataset of the report")
}

/**
 * Decodes the rows of a Power BI "data shape result".
 *
 * Each dataset holds phases, each phase holds members, each member is a list of items. An item
 * carries `S` (the field list, omitted when it repeats the previous item), then either `C` (a cell
 * array aligned with `S`) or one property per field. Values can be dictionary indexes (`DN`),
 * int64 written as `44L`, or dates as epoch milliseconds (type 7).
 *
 * @return one map per row, keyed by the field names the report declares.
 */
internal fun decodeRows(responseBody: String): List<Map<String, JsonElement?>> {
    val root = runCatching { Json.parseToJsonElement(responseBody).jsonObjectOrNull() }.getOrNull()
        ?: return emptyList()
    val data = root["results"]?.jsonArrayOrNull()?.firstNotNullOfOrNull {
        it.jsonObjectOrNull()?.get("result")?.jsonObjectOrNull()?.get("data")?.jsonObjectOrNull()
    } ?: return emptyList()
    val dsr = data["dsr"]?.jsonObjectOrNull() ?: return emptyList()

    val alias = data["descriptor"]?.jsonObjectOrNull()?.get("Select")?.jsonArrayOrNull()
        ?.mapNotNull { it.jsonObjectOrNull() }
        ?.mapNotNull { field ->
            val code = field["Value"]?.jsonPrimitiveOrNull()?.contentOrNull ?: return@mapNotNull null
            val name = field["Name"]?.jsonPrimitiveOrNull()?.contentOrNull ?: return@mapNotNull null
            code to name
        }
        ?.toMap()
        .orEmpty()

    val rows = mutableListOf<Map<String, JsonElement?>>()
    for (dataset in dsr["DS"]?.jsonArrayOrNull().orEmpty()) {
        val dictionaries = dataset.jsonObjectOrNull()?.get("ValueDicts")?.jsonObjectOrNull().orEmpty()
        for (phase in dataset.jsonObjectOrNull()?.get("PH")?.jsonArrayOrNull().orEmpty()) {
            for (member in phase.jsonObjectOrNull()?.values.orEmpty()) {
                var fields: List<JsonObject> = emptyList()
                for (item in member.jsonArrayOrNull().orEmpty()) {
                    val itemObject = item.jsonObjectOrNull() ?: continue
                    itemObject["S"]?.jsonArrayOrNull()?.let { schema ->
                        fields = schema.mapNotNull { it.jsonObjectOrNull() }
                    }
                    if (fields.isEmpty()) continue
                    val cells = itemObject["C"]?.jsonArrayOrNull()
                    val row = LinkedHashMap<String, JsonElement?>(fields.size)
                    fields.forEachIndexed { index, field ->
                        val code = field["N"]?.jsonPrimitiveOrNull()?.contentOrNull ?: return@forEachIndexed
                        val raw = if (cells != null) cells.getOrNull(index) else itemObject[code]
                        row[alias[code] ?: code] = decodeCell(raw, field, dictionaries)
                    }
                    rows += row
                }
            }
        }
    }
    return rows
}

private fun decodeCell(
    raw: JsonElement?,
    field: JsonObject,
    dictionaries: Map<String, JsonElement>,
): JsonElement? {
    if (raw == null || raw is JsonNull) return null
    val dictionaryName = field["DN"]?.jsonPrimitiveOrNull()?.contentOrNull
    if (dictionaryName != null) {
        val index = raw.jsonPrimitiveOrNull()?.intOrNull ?: return null
        return dictionaries[dictionaryName]?.jsonArrayOrNull()?.getOrNull(index)
    }
    val primitive = raw.jsonPrimitiveOrNull()
    val text = primitive?.takeIf { it.isString }?.contentOrNull
    if (text != null && INT64_TEXT.matches(text)) {
        return JsonPrimitive(text.dropLast(1).toLongOrNull())
    }
    // Type 7 is a date, which Power BI sends as epoch milliseconds
    if (field["T"]?.jsonPrimitiveOrNull()?.intOrNull == 7 && primitive != null && !primitive.isString) {
        val millis = primitive.longOrNull ?: return null
        return JsonPrimitive(Instant.ofEpochMilli(millis).toString())
    }
    return raw
}

private val RESOLVED_CLUSTER = Regex("""resolvedClusterUri\s*=\s*'([^']+)'""")
private val FIXED_CLUSTER = Regex(""""FixedClusterUri":"([^"]+)"""")
private val MODEL_ID = Regex(""""modelId":(\d+)""")
private val INT64_TEXT = Regex("""-?\d+L""")

internal fun JsonElement?.jsonObjectOrNull(): JsonObject? = this as? JsonObject
internal fun JsonElement?.jsonArrayOrNull(): JsonArray? = this as? JsonArray
internal fun JsonElement?.jsonPrimitiveOrNull(): JsonPrimitive? = this as? JsonPrimitive

private const val STATION_FIELD = "CAMS.Station"
private const val PM10_FIELD = "Sum(CAMS.PM10AQI)"
private const val PM25_FIELD = "Sum(CAMS.PM25AQI)"
private const val UPDATED_FIELD = "Min(CAMS.Date_Time)"

/** EMB transports its local reading time as if it were UTC, like the report does. */
private val DATA_CLOCK_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withZone(ZoneOffset.UTC)

/**
 * Builds the report the source exposes from the three Power BI datasets: the index of a station is the
 * worse of its PM10 and PM2.5 subindices, and the clock is the reading time the report publishes.
 */
internal fun embReportOf(
    pm10: List<Map<String, JsonElement?>>,
    pm25: List<Map<String, JsonElement?>>,
    updated: List<Map<String, JsonElement?>>,
): EmbReport {
    val stations = LinkedHashMap<String, Int?>()

    fun merge(rows: List<Map<String, JsonElement?>>, field: String) {
        rows.forEach { row ->
            val name = row[STATION_FIELD]?.jsonPrimitiveOrNull()?.contentOrNull ?: return@forEach
            val aqi = row[field]?.jsonPrimitiveOrNull()?.intOrNull
            val previous = stations[name]
            stations[name] = when {
                aqi == null -> previous
                previous == null -> aqi
                // The reported index of a station is the worse of its PM10 and PM2.5 subindices
                else -> maxOf(previous, aqi)
            }
        }
    }
    merge(pm10, PM10_FIELD)
    merge(pm25, PM25_FIELD)

    val reportedAt = updated.firstNotNullOfOrNull { row ->
        row[UPDATED_FIELD]?.jsonPrimitiveOrNull()?.contentOrNull
    }
    val instant = reportedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    return EmbReport(
        fetchedAt = instant?.let(Date::from) ?: Date(),
        dataClock = instant?.let { DATA_CLOCK_FORMAT.format(it) },
        stations = stations.map { (name, aqi) -> EmbStation(name = name, aqi = aqi) }
    )
}
