package ie.setu.placemark.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import ie.setu.placemark.R
import ie.setu.placemark.models.AppData
import ie.setu.placemark.models.PlacedMarkData
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import timber.log.Timber

// Shows every saved mark on one map. Tapping a marker fills in the
// details panel underneath (title, description, image)
class MapListActivity : AppCompatActivity() {

    private lateinit var mapView: MapView

    private lateinit var txtTitle: TextView
    private lateinit var txtDescription: TextView
    private lateinit var imgPlace: ImageView
    private lateinit var emptyText: TextView
    private lateinit var editButton: Button

    // the mark currently shown in the details panel (null = none picked yet)
    private var selectedId: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // OSM asks every app to identify itself when downloading map tiles
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_map_list)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Initialise views
        mapView = findViewById(R.id.mapList)
        txtTitle = findViewById(R.id.mapTitleText)
        txtDescription = findViewById(R.id.mapDescText)
        imgPlace = findViewById(R.id.mapImageView)
        emptyText = findViewById(R.id.mapEmptyText)
        editButton = findViewById(R.id.mapEditButton)

        // Configure OpenStreetMap
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)

        // open the selected mark in the normal add/edit form
        editButton.setOnClickListener {
            val id = selectedId ?: return@setOnClickListener
            Timber.d("Editing mark id=$id from the map")
            startActivity(
                Intent(this, AddEditActivity::class.java).putExtra("id", id)
            )
        }

        findViewById<Button>(R.id.mapBackButton).setOnClickListener {
            finish()
        }
    }

    // Puts a marker on the map for every saved mark.
    // Runs every time the screen comes back, so edits made in AddEditActivity show up
    private fun loadMarkers() {

        val placemarks = AppData.placedMarkList.findAll()

        // start from a clean map, then add the copyright text + markers again
        mapView.overlays.clear()
        mapView.overlays.add(CopyrightOverlay(this))

        // empty list: show the message and stop here
        emptyText.visibility = if (placemarks.isEmpty()) View.VISIBLE else View.GONE

        placemarks.forEach { placemark ->

            val marker = Marker(mapView)

            marker.position = GeoPoint(placemark.x, placemark.y)
            marker.title = placemark.title
            marker.snippet = placemark.desc

            marker.setAnchor(
                Marker.ANCHOR_CENTER,
                Marker.ANCHOR_BOTTOM
            )

            // Handle marker selection
            marker.setOnMarkerClickListener { _, _ ->
                displayPlace(placemark)
                true   // true = we handled the click, so the default popup doesn't open
            }

            mapView.overlays.add(marker)
        }

        zoomToShowAll(placemarks)

        // if a mark was selected before, refresh its details (it may have been edited or deleted)
        val selected = selectedId?.let { AppData.placedMarkList.findOne(it) }
        if (selected != null) displayPlace(selected) else clearPlace()

        mapView.invalidate()
    }

    // Zooms the map so every marker fits on screen
    private fun zoomToShowAll(placemarks: List<PlacedMarkData>) {
        if (placemarks.isEmpty()) {
            // nothing to show - default to SETU Waterford
            mapView.controller.setZoom(12.0)
            mapView.controller.setCenter(GeoPoint(52.245954, -7.139539))
            return
        }

        if (placemarks.size == 1) {
            // a box around one point has no size, so just centre on it
            val only = placemarks.first()
            mapView.controller.setZoom(15.0)
            mapView.controller.setCenter(GeoPoint(only.x, only.y))
            return
        }

        val box = BoundingBox.fromGeoPoints(placemarks.map { GeoPoint(it.x, it.y) })

        // the map needs to know its own size before it can zoom to a box,
        // so wait until it has been laid out on screen
        mapView.post {
            mapView.zoomToBoundingBox(box.increaseByScale(1.3f), false)   // 1.3 = a bit of space around the edges
        }
    }

    // Fills the details panel with the tapped mark
    private fun displayPlace(placemark: PlacedMarkData) {
        selectedId = placemark.id
        editButton.isEnabled = true

        txtTitle.text = placemark.title
        txtDescription.text = placemark.desc

        if (placemark.imageUri != null) {
            imgPlace.setImageURI(Uri.parse(placemark.imageUri))
        } else {
            imgPlace.setImageResource(android.R.drawable.ic_menu_gallery)
        }
    }

    // Nothing selected: show the hint text instead
    private fun clearPlace() {
        selectedId = null
        editButton.isEnabled = false
        txtTitle.text = "Tap a marker"
        txtDescription.text = "Its details will show here"
        imgPlace.setImageDrawable(null)
    }

    // the map has to be told when the screen is shown/hidden
    override fun onResume() {
        super.onResume()
        mapView.onResume()
        loadMarkers()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroy() {
        mapView.onDetach()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()

        mapView.tileProvider.clearTileCache()
        mapView.invalidate()
    }
}
