package com.example.touristapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import com.example.touristapp.databinding.ActivityMainBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import android.view.MotionEvent



class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var map: MapView

    private var currentRadius = 1000
    private var myLocation = GeoPoint(42.6977, 23.3219)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val repository = OverpassRepository()

    private var radiusPolygon: Polygon? = null
    private var selectedMarker: Marker? = null

    private val categoryMap by lazy {
        mapOf(
            binding.cbRestaurants to PoiCategory.FOOD,
            binding.cbCafes to PoiCategory.CAFE,
            binding.cbParks to PoiCategory.NATURE,
            binding.cbMuseums to PoiCategory.CULTURE,
            binding.cbAttractions to PoiCategory.SIGHTS
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        initUI()
        setupMapClickEvents()
        addCenterMarker()
        requestLocationPermission()
    }

    private fun initUI() = with(binding) {
        this@MainActivity.map = mapView
        map.setMultiTouchControls(true)
        map.controller.setZoom(15.0)
        map.controller.setCenter(myLocation)

        controlsLayout.bringToFront()

        categoryMap.forEach { (checkBox, category) ->
            checkBox.buttonTintList = ColorStateList.valueOf(category.color)
        }

        seekBarRadius.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            @SuppressLint("SetTextI18n")
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentRadius = if (progress < 100) 100 else progress
                tvRadius.text = "Радиус: $currentRadius м"
                if (fromUser) drawRadiusCircle()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                hideBottomSheetDetails()
                startSearch()
            }
        })

        btnSearch.setOnClickListener {
            hideBottomSheetDetails()
            startSearch()
        }

        fabMyLocation.setOnClickListener {
            map.controller.animateTo(myLocation)
            map.controller.setZoom(16.0)
            Toast.makeText(this@MainActivity, "Центриране върху Вашата локация", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startSearch() {
        if (categoryMap.keys.none { it.isChecked }) {
            Toast.makeText(this, "Изберете поне една категория!", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Търсене...", Toast.LENGTH_SHORT).show()
        fetchPlacesFromOverpass()
    }

    private fun fetchPlacesFromOverpass() {
        val selectedCategories = categoryMap.filter { it.key.isChecked }.values.toList()

        repository.fetchPlaces(
            lat = myLocation.latitude,
            lon = myLocation.longitude,
            radius = currentRadius,
            selectedCategories = selectedCategories,
            onSuccess = { places ->
                runOnUiThread {
                    refreshMapLayers()
                    places.forEach { place ->
                        createAndAddMarker(place)
                    }
                    map.invalidate()
                    Toast.makeText(this, "Търсенето приключи", Toast.LENGTH_SHORT).show()
                }
            },
            onError = {
                runOnUiThread { Toast.makeText(this, "Грешка при изтегляне на данни!", Toast.LENGTH_SHORT).show() }
            }
        )
    }

    @SuppressLint("DefaultLocale")
    private fun createAndAddMarker(place: PoiPlace) {
        val fullAddress = if (place.street.isNotEmpty()) "Адрес: ул. ${place.street} ${place.houseNumber}".trim() else "Адрес: Липсва информация"
        val poiGeoPoint = GeoPoint(place.lat, place.lon)
        val distanceInMeters = myLocation.distanceToAsDouble(poiGeoPoint).toInt()
        val distanceText = if (distanceInMeters >= 1000) String.format("Разстояние: %.1f км", distanceInMeters / 1000.0) else "Разстояние: $distanceInMeters м"

        val poiMarker = Marker(map).apply {
            position = poiGeoPoint
            title = place.name
            infoWindow = null
            icon = getScaledIcon(this@MainActivity, R.drawable.ic_pin, 100, place.category.color)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            relatedObject = place.category.color

        }

        poiMarker.setOnMarkerClickListener { _, _ ->
            map.controller.animateTo(poiGeoPoint)
            map.controller.setZoom(17.5)

            resetSelectedMarker()
            selectedMarker = poiMarker
            poiMarker.icon = getScaledIcon(this@MainActivity, R.drawable.ic_pin, 140, place.category.color)
            map.invalidate()

            showBottomSheetDetails(
                name = place.name,
                category = place.category.displayName,
                distance = distanceText,
                address = fullAddress,
                hours = place.openingHours,
                lat = place.lat,
                lon = place.lon
            )
            true
        }
        map.overlays.add(poiMarker)
    }
    private fun resetSelectedMarker() {
        selectedMarker?.let { marker ->
            val color = marker.relatedObject as Int
            marker.icon = getScaledIcon(this, R.drawable.ic_pin, 100, color)
        }
        selectedMarker = null
    }
    private fun refreshMapLayers() {
        map.overlays.clear()
        selectedMarker = null
        setupMapClickEvents()
        drawRadiusCircle()
        addCenterMarker()
    }
    private fun hideBottomSheetDetails() {
        binding.bottomSheet.viewInvisible()
        resetSelectedMarker()
        map.invalidate()
    }

    @SuppressLint("SetTextI18n")
    private fun showBottomSheetDetails(name: String, category: String, distance: String, address: String, hours: String, lat: Double, lon: Double) = with(binding) {
        tvPoiDistance.viewVisible()
        tvPoiAddress.viewVisible()
        tvPoiHours.viewVisible()
        btnNavigate.viewVisible()

        tvPoiName.text = name
        tvPoiCategory.text = category
        tvPoiDistance.text = distance
        tvPoiAddress.text = address
        tvPoiHours.text = "Работно време: $hours"

        bottomSheet.viewVisible()

        btnNavigate.setOnClickListener {
            val mapIntent = Intent(Intent.ACTION_VIEW, "google.navigation:q=$lat,$lon".toUri())
            mapIntent.setPackage("com.google.android.apps.maps")
            try {
                startActivity(mapIntent)
            } catch (_: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, "geo:$lat,$lon?q=$lat,$lon".toUri()))
            }
        }
    }




    private fun setupMapClickEvents() {
        val mapEventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                hideBottomSheetDetails()
                return true
            }
            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        map.overlays.add(mapEventsOverlay)
    }

    private fun requestLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
        } else {
            getCurrentLocation()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            getCurrentLocation()
        } else {
            Toast.makeText(this, "Приложението се нуждае от локация!", Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun getCurrentLocation() {
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                myLocation = GeoPoint(location.latitude, location.longitude)
                map.controller.setCenter(myLocation)
                refreshMapLayers()
                map.invalidate()
            }
        }
    }

    private fun drawRadiusCircle() {
        radiusPolygon?.let { map.overlays.remove(it) }

        radiusPolygon = object : Polygon() {
            override fun onSingleTapConfirmed(e: MotionEvent?, mapView: MapView?): Boolean {
                return false
            }
        }.apply {
            setPoints(Polygon.pointsAsCircle(myLocation, currentRadius.toDouble()))
            fillPaint.color = Color.argb(40, 30, 144, 255)
            outlinePaint.color = Color.argb(150, 30, 144, 255)
            outlinePaint.strokeWidth = 3f
        }

        if (map.overlays.isEmpty()) {
            map.overlays.add(radiusPolygon)
        } else {
            map.overlays.add(0, radiusPolygon)
        }

        map.postInvalidate()
    }

    private fun addCenterMarker() {
        val startMarker = Marker(map).apply {
            position = myLocation
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "Вие сте тук"
            infoWindow = null
            icon = getScaledIcon(this@MainActivity, R.drawable.ic_pin, 100, Color.RED)
        }

        startMarker.setOnMarkerClickListener { _, _ ->
            resetSelectedMarker()
            map.invalidate()

            with(binding) {
                tvPoiName.text = "Вашата локация"
                tvPoiCategory.text = "Вие се намирате тук"
                tvPoiDistance.viewInvisible()
                tvPoiAddress.viewInvisible()
                tvPoiHours.viewInvisible()
                btnNavigate.viewInvisible()
                bottomSheet.viewVisible()
            }
            true
        }
        map.overlays.add(startMarker)
    }

    override fun onResume() { super.onResume(); map.onResume() }
    override fun onPause() { super.onPause(); map.onPause() }
}


fun View.viewVisible() { this.visibility = View.VISIBLE }
fun View.viewInvisible() { this.visibility = View.GONE }

fun getScaledIcon(context: Context, resourceId: Int, heightInPixels: Int, tintColor: Int): Drawable {
    val drawable = ContextCompat.getDrawable(context, resourceId)?.mutate()
        ?: return ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default)!!

    if (drawable is android.graphics.drawable.LayerDrawable) {
        val pinBody = drawable.findDrawableByLayerId(R.id.pin_body)
        if (pinBody != null) {
            val wrapped = DrawableCompat.wrap(pinBody).mutate()
            DrawableCompat.setTint(wrapped, tintColor)
            drawable.setDrawableByLayerId(R.id.pin_body, wrapped)
        }
    } else {
        val wrapped = DrawableCompat.wrap(drawable).mutate()
        DrawableCompat.setTint(wrapped, tintColor)
    }

    val ratio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
    val widthInPixels = (heightInPixels * ratio).toInt()
    val bitmap = createBitmap(widthInPixels, heightInPixels)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap.toDrawable(context.resources)
}