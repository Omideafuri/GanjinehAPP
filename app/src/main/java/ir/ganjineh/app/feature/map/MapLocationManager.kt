package ir.ganjineh.app.feature.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style

enum class LocationPermissionState {
    IDLE,
    RATIONALE_VISIBLE,
    GRANTED,
    DENIED,
    SERVICES_DISABLED,
    UNAVAILABLE,
}

object MapLocationManager {
    val LOCATION_PERMISSIONS = arrayOf(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION,
    )

    fun hasLocationPermission(context: Context): Boolean =
        LOCATION_PERMISSIONS.any { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }

    fun isLocationServiceEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun enableAndCenterOnce(
        context: Context,
        mapLibreMap: MapLibreMap,
        style: Style,
    ): Boolean {
        if (!hasLocationPermission(context) || !isLocationServiceEnabled(context)) {
            return false
        }
        return runCatching {
            val component = mapLibreMap.locationComponent
            if (!component.isLocationComponentActivated) {
                component.activateLocationComponent(
                    LocationComponentActivationOptions.builder(context, style).build(),
                )
            }
            component.isLocationComponentEnabled = true
            component.renderMode = RenderMode.COMPASS
            component.cameraMode = CameraMode.NONE // Do not continuously hijack camera
            val lastLoc = component.lastKnownLocation
            if (lastLoc != null) {
                mapLibreMap.animateCamera(
                    org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(
                        org.maplibre.android.geometry.LatLng(lastLoc.latitude, lastLoc.longitude),
                        RashtMapDefaults.NEIGHBORHOOD_ZOOM,
                    ),
                )
            }
            true
        }.getOrDefault(false)
    }
}
