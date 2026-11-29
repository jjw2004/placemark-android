package ie.setu.placemark.activities

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import ie.setu.placemark.R
import ie.setu.placemark.models.AppData
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import timber.log.Timber

// Full screen map. Tap (or long press) to drop the pin, then "Use This Location"
// sends the latitude/longitude back to AddEditActivity
class MapPickerActivity : AppCompatActivity() {

    private lateinit var map: MapView
    private var selectedPoint: GeoPoint? = null
    private var marker: Marker? = null
    private var markTitle: String = "Selected location"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // OSM asks every app to identify itself when downloading map tiles
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_map_picker)

        // keep the button above the phone's navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        map = findViewById(R.id.map)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)

        // start where AddEditActivity tells us (the mark being edited), otherwise SETU Waterford
        val lat = intent.getDoubleExtra("latitude", 52.245954)
        val lon = intent.getDoubleExtra("longitude", -7.139539)
        intent.getStringExtra("title")
            ?.takeIf { it.isNotBlank() }
            ?.let { markTitle = it }
        val start = GeoPoint(lat, lon)

        map.controller.setZoom(18.0)
        map.controller.setCenter(start)

        // other marks first, so the pin we're moving is drawn on top of them
        showExistingMarkers()
        setSelectedPoint(start)

        // listens for taps on the map itself (not on a marker)
        val receiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                setSelectedPoint(point)
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean {
                setSelectedPoint(point)
                return true
            }
        }
        map.overlays.add(0, MapEventsOverlay(receiver))   // index 0 = underneath the markers

        findViewById<Button>(R.id.confirmLocationButton).setOnClickListener {
            val point = selectedPoint ?: return@setOnClickListener
            Timber.d("Location picked: ${point.latitude}, ${point.longitude}")

            // send the location back to the screen that opened us
            val result = intent
                .putExtra("latitude", point.latitude)
                .putExtra("longitude", point.longitude)

            setResult(Activity.RESULT_OK, result)
            finish()
        }
    }

    // Moves the pin to the tapped point (creates the pin the first time)
    private fun setSelectedPoint(point: GeoPoint) {
        selectedPoint = point

        if (marker == null) {
            marker = Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            map.overlays.add(marker)
        }

        marker?.position = point
        marker?.title = markTitle
        map.invalidate()   // redraw the map
    }

    // Shows every saved mark so you can see what's already nearby
    private fun showExistingMarkers() {
        val placemarks = AppData.placedMarkList.findAll()

        placemarks.forEach { placemark ->
            val point = GeoPoint(
                placemark.x, // latitude
                placemark.y  // longitude
            )

            val existing = Marker(map).apply {
                position = point
                title = placemark.title
                snippet = placemark.desc
                alpha = 0.5f   // faded, so they look different from the pin you're placing
                setAnchor(
                    Marker.ANCHOR_CENTER,
                    Marker.ANCHOR_BOTTOM
                )
            }

            map.overlays.add(existing)
        }

        map.invalidate()
    }

    // the map has to be told when the screen is shown/hidden
    override fun onResume() {
        super.onResume()
        map.onResume()
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }
}
