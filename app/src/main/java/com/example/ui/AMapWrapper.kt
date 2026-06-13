package com.example.ui

import android.os.Bundle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.PolylineOptions
import com.amap.api.maps.model.CircleOptions
import com.example.data.LatLngPoint

@Composable
fun AMapWrapper(
    points: List<LatLngPoint>,
    modifier: Modifier = Modifier,
    apiKey: String = "",
    showAsHeatmap: Boolean = false
) {
    val context = LocalContext.current

    // Set privacy consent status and API Key dynamically (Mandatory for AutoNavi map initialization!)
    LaunchedEffect(apiKey) {
        MapsInitializer.updatePrivacyShow(context, true, true)
        MapsInitializer.updatePrivacyAgree(context, true)
        com.amap.api.location.AMapLocationClient.updatePrivacyShow(context, true, true)
        com.amap.api.location.AMapLocationClient.updatePrivacyAgree(context, true)
        if (apiKey.trim().isNotEmpty()) {
            MapsInitializer.setApiKey(apiKey.trim())
            com.amap.api.location.AMapLocationClient.setApiKey(apiKey.trim())
        }
    }

    // Safely hold standard MapView reference
    val mapView = remember { MapView(context) }

    // Tie map lifecycle states strictly to Compose host
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(Bundle())
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { view ->
            val aMap = view.map ?: return@AndroidView
            aMap.clear()

            if (points.isNotEmpty()) {
                val mapLatLngList = points.map { LatLng(it.latitude, it.longitude) }

                if (showAsHeatmap) {
                    // Underlay thick warm red glowing line under the track
                    aMap.addPolyline(
                        PolylineOptions()
                            .addAll(mapLatLngList)
                            .color(android.graphics.Color.argb(85, 255, 61, 0))
                            .width(50f)
                    )
                    aMap.addPolyline(
                        PolylineOptions()
                            .addAll(mapLatLngList)
                            .color(android.graphics.Color.argb(170, 255, 193, 7))
                            .width(22f)
                    )

                    // Place density circles on coordinates to form beautiful thermal gradient blending
                    points.forEach { pt ->
                        val lPt = LatLng(pt.latitude, pt.longitude)
                        aMap.addCircle(
                            CircleOptions()
                                .center(lPt)
                                .radius(40.0) // 40m glow
                                .fillColor(android.graphics.Color.argb(40, 255, 23, 68))
                                .strokeWidth(0f)
                        )
                        aMap.addCircle(
                            CircleOptions()
                                .center(lPt)
                                .radius(15.0) // 15m intense core
                                .fillColor(android.graphics.Color.argb(130, 255, 112, 67))
                                .strokeWidth(0f)
                        )
                    }
                } else {
                    // Trace polyline path in vibrant teal
                    aMap.addPolyline(
                        PolylineOptions()
                            .addAll(mapLatLngList)
                            .color(android.graphics.Color.parseColor("#1DE9B6"))
                            .width(12f)
                    )
                }

                // Define Start Anchor Point
                val startPt = mapLatLngList.first()
                aMap.addMarker(
                    MarkerOptions()
                        .position(startPt)
                        .title("起点")
                )

                // Define Ending Stop Point
                if (mapLatLngList.size > 1) {
                    val endPt = mapLatLngList.last()
                    aMap.addMarker(
                        MarkerOptions()
                            .position(endPt)
                            .title("终点")
                    )
                }

                // Adjust focus bounds to fit all elements
                try {
                    val boundsBuilder = LatLngBounds.Builder()
                    for (pt in mapLatLngList) {
                        boundsBuilder.include(pt)
                    }
                    val bounds = boundsBuilder.build()
                    // Apply camera animation padding
                    aMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100))
                } catch (e: Exception) {
                    // Fallback to latest target center zoom
                    aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(mapLatLngList.last(), 16f))
                }
            } else {
                // Standard default focus point (West Lake, Hangzhou)
                aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(30.2520, 120.1540), 14f))
            }
        }
    )
}
