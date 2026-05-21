package com.example.touristapp

import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

data class PoiPlace(
    val lat: Double,
    val lon: Double,
    val name: String,
    val street: String,
    val houseNumber: String,
    val openingHours: String,
    val category: PoiCategory
)

class OverpassRepository {

    fun fetchPlaces(
        lat: Double,
        lon: Double,
        radius: Int,
        selectedCategories: List<PoiCategory>,
        onSuccess: (List<PoiPlace>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        Thread {
            try {
                if (selectedCategories.isEmpty()) {
                    onSuccess(emptyList())
                    return@Thread
                }
                val queryNodes = selectedCategories.joinToString("") {
                    "${it.queryTag}(around:$radius,$lat,$lon);"
                }
                val query = """[out:json];($queryNodes);out center;""".trimIndent()
                val urlString = "https://overpass-api.de/api/interpreter?data=${URLEncoder.encode(query, "UTF-8")}"
                val result = URL(urlString).readText()
                val elements = JSONObject(result).getJSONArray("elements")
                val placesList = mutableListOf<PoiPlace>()

                for (i in 0 until elements.length()) {
                    val element = elements.getJSONObject(i)
                    val poiLat = if (element.has("lat")) element.getDouble("lat") else element.getJSONObject("center").getDouble("lat")
                    val poiLon = if (element.has("lon")) element.getDouble("lon") else element.getJSONObject("center").getDouble("lon")

                    val tags = element.optJSONObject("tags") ?: continue
                    val zooTag = tags.optString("zoo", "")
                    val attractionTag = tags.optString("attraction", "")
                    val leisure = tags.optString("leisure", "")
                    val rawName = tags.optString("name", "")

                    if (zooTag == "enclosure" || attractionTag == "animal") continue
                    if (leisure == "park" && rawName.isEmpty()) continue

                    val name = tags.optString("name", "Обект без име")
                    val street = tags.optString("addr:street", "")
                    val houseNumber = tags.optString("addr:housenumber", "")
                    val openingHours = tags.optString("opening_hours", "Липсва информация")
                    val category = getCategoryFromTags(tags)

                    placesList.add(
                        PoiPlace(
                            lat = poiLat,
                            lon = poiLon,
                            name = name,
                            street = street,
                            houseNumber = houseNumber,
                            openingHours = openingHours,
                            category = category
                        )
                    )
                }
                onSuccess(placesList)
            } catch (e: Exception) {
                e.printStackTrace()
                onError(e)
            }
        }.start()
    }

    private fun getCategoryFromTags(tags: JSONObject): PoiCategory {
        val amenity = tags.optString("amenity")
        val tourism = tags.optString("tourism")
        val leisure = tags.optString("leisure")

        return when {
            amenity == "restaurant" -> PoiCategory.FOOD
            amenity in setOf("cafe", "bar") -> PoiCategory.CAFE
            leisure == "park" -> PoiCategory.NATURE
            tourism == "museum" -> PoiCategory.CULTURE
            tourism in setOf("attraction", "viewpoint", "zoo") -> PoiCategory.SIGHTS
            else -> PoiCategory.DEFAULT
        }
    }
}