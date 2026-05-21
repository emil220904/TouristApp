package com.example.touristapp

import androidx.core.graphics.toColorInt

enum class PoiCategory(val displayName: String, hexColor: String, val queryTag: String) {
    FOOD("Ресторант / Храна", "#FFFFD700", """nwr["amenity"="restaurant"]"""),
    CAFE("Кафе / Бар", "#FF8B4513", """nwr["amenity"~"cafe|bar"]"""),
    NATURE("Парк / Природа", "#FF32CD32", """nwr["leisure"="park"]"""),
    CULTURE("Музей / Култура", "#FF1E90FF", """nwr["tourism"="museum"]"""),
    SIGHTS("Забележителност", "#FFFF8C00", """nwr["tourism"~"attraction|viewpoint|zoo"]["zoo"!="enclosure"]["attraction"!="animal"]"""),
    DEFAULT("туристът", "#FFD3D3D3", "");

    val color: Int = hexColor.toColorInt()
}
