package com.example.network

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class Vec3(val x: Float, val y: Float, val z: Float)

object WorldMapGeometry {

    // Simplified coastline polygons (lat, lon) for instant 3D globe & offline vector fallback
    val continents: List<List<Pair<Double, Double>>> = listOf(
        // South America
        listOf(
            12.0 to -71.5, 10.5 to -62.0, 6.0 to -53.0, 0.0 to -49.5,
            -5.0 to -35.0, -13.0 to -38.5, -23.0 to -42.0, -34.0 to -53.0,
            -42.0 to -64.0, -54.5 to -68.0, -52.0 to -74.0, -40.0 to -73.5,
            -23.0 to -70.5, -12.0 to -77.0, -5.0 to -81.2, 2.0 to -79.5,
            9.0 to -76.5, 12.0 to -71.5
        ),
        // North & Central America
        listOf(
            9.0 to -78.0, 14.0 to -83.5, 21.5 to -87.0, 19.0 to -96.0,
            26.0 to -97.0, 30.0 to -89.0, 25.0 to -80.2, 35.0 to -75.5,
            41.0 to -70.0, 46.5 to -53.0, 58.0 to -63.0, 63.0 to -78.0,
            69.0 to -95.0, 70.5 to -130.0, 71.0 to -156.5, 62.0 to -166.0,
            56.0 to -158.0, 59.0 to -138.0, 49.0 to -125.0, 38.0 to -123.0,
            32.5 to -117.0, 23.0 to -110.0, 16.0 to -98.0, 9.0 to -84.0,
            9.0 to -78.0
        ),
        // Greenland
        listOf(
            60.0 to -44.0, 68.0 to -53.0, 78.0 to -70.0, 83.0 to -34.0,
            74.0 to -20.0, 65.0 to -38.0, 60.0 to -44.0
        ),
        // Europe
        listOf(
            36.0 to -9.0, 43.5 to -9.0, 43.5 to -2.0, 48.5 to -4.5,
            51.0 to 2.0, 54.0 to 8.5, 57.5 to 10.0, 62.0 to 5.0,
            70.5 to 20.0, 70.0 to 31.0, 65.0 to 40.0, 56.0 to 38.0,
            47.0 to 39.0, 45.0 to 29.0, 41.0 to 29.0, 38.0 to 23.5,
            40.5 to 18.0, 44.0 to 12.5, 38.0 to 15.5, 43.5 to 7.0,
            40.0 to 0.0, 36.0 to -5.5, 36.0 to -9.0
        ),
        // UK & Ireland
        listOf(
            50.2 to -5.5, 53.5 to -3.0, 58.5 to -3.0, 57.5 to -1.8,
            52.5 to 1.7, 50.8 to 0.5, 50.2 to -5.5
        ),
        // Africa
        listOf(
            35.8 to -5.8, 37.0 to 10.5, 32.0 to 15.0, 31.5 to 32.3,
            22.0 to 36.8, 12.0 to 44.0, 11.8 to 51.2, 2.0 to 45.3,
            -10.5 to 40.5, -25.0 to 33.0, -34.8 to 20.0, -33.0 to 18.0,
            -17.0 to 11.8, -5.0 to 12.0, 4.0 to 9.5, 5.5 to -3.0,
            4.5 to -8.0, 14.5 to -17.5, 27.5 to -13.2, 35.8 to -5.8
        ),
        // Madagascar
        listOf(
            -12.0 to 49.3, -15.5 to 50.2, -25.0 to 47.0, -24.5 to 44.0,
            -16.0 to 45.0, -12.0 to 49.3
        ),
        // Asia
        listOf(
            41.0 to 29.0, 42.0 to 41.5, 47.0 to 39.0, 56.0 to 38.0,
            68.0 to 60.0, 73.0 to 80.0, 77.0 to 105.0, 72.0 to 140.0,
            66.0 to 170.0, 60.0 to 164.0, 53.0 to 141.0, 43.0 to 132.0,
            38.0 to 126.5, 35.0 to 129.0, 39.0 to 121.0, 31.0 to 121.5,
            22.0 to 114.0, 14.0 to 109.0, 1.5 to 104.0, 8.0 to 98.0,
            16.5 to 96.0, 22.0 to 91.5, 8.0 to 77.5, 22.5 to 69.0,
            25.0 to 61.0, 26.5 to 56.0, 29.5 to 48.5, 22.0 to 59.5,
            13.0 to 45.0, 28.0 to 34.5, 36.5 to 36.0, 41.0 to 29.0
        ),
        // Japan
        listOf(
            31.5 to 130.5, 34.5 to 136.5, 38.0 to 141.0, 45.0 to 142.0,
            43.0 to 145.0, 36.0 to 140.8, 33.5 to 130.0, 31.5 to 130.5
        ),
        // Indonesia (Sumatra + Java + Borneo simplified)
        listOf(
            5.5 to 95.3, -5.8 to 105.8, -8.5 to 114.5, -6.5 to 106.0, 1.5 to 103.5, 5.5 to 95.3
        ),
        // Australia
        listOf(
            -12.5 to 131.0, -12.0 to 136.8, -15.5 to 136.0, -11.0 to 142.5,
            -19.0 to 146.5, -28.0 to 153.5, -37.5 to 150.0, -38.5 to 144.0,
            -35.0 to 136.0, -32.0 to 128.0, -34.5 to 115.0, -22.0 to 114.0,
            -16.5 to 122.5, -12.5 to 131.0
        ),
        // New Zealand
        listOf(
            -35.0 to 173.5, -38.0 to 178.0, -46.5 to 168.0, -41.0 to 172.0, -35.0 to 173.5
        )
    )

    fun latLonToSphere(latDeg: Double, lonDeg: Double): Vec3 {
        val lat = latDeg * PI / 180.0
        val lon = lonDeg * PI / 180.0
        val cosLat = cos(lat)
        return Vec3(
            x = (cosLat * sin(lon)).toFloat(),
            y = sin(lat).toFloat(),
            z = (cosLat * cos(lon)).toFloat()
        )
    }

    fun rotatePoint(p: Vec3, yawDeg: Float, pitchDeg: Float): Vec3 {
        val yaw = (yawDeg * PI / 180.0).toFloat()
        val pitch = (pitchDeg * PI / 180.0).toFloat()

        // Rotate around Y axis (yaw)
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val x1 = p.x * cosY - p.z * sinY
        val z1 = p.x * sinY + p.z * cosY
        val y1 = p.y

        // Rotate around X axis (pitch)
        val cosP = cos(pitch)
        val sinP = sin(pitch)
        val y2 = y1 * cosP - z1 * sinP
        val z2 = y1 * sinP + z1 * cosP

        return Vec3(x1, y2, z2)
    }

    fun interpolateGreatCircle(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
        steps: Int
    ): List<Pair<Double, Double>> {
        val phi1 = lat1 * PI / 180.0
        val lam1 = lon1 * PI / 180.0
        val phi2 = lat2 * PI / 180.0
        val lam2 = lon2 * PI / 180.0

        val x1 = cos(phi1) * cos(lam1)
        val y1 = cos(phi1) * sin(lam1)
        val z1 = sin(phi1)

        val x2 = cos(phi2) * cos(lam2)
        val y2 = cos(phi2) * sin(lam2)
        val z2 = sin(phi2)

        val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1.0, 1.0)
        val omega = kotlin.math.acos(dot)
        if (omega < 1e-5) {
            return List(steps + 1) { lat1 to lon1 }
        }
        val sinOmega = sin(omega)

        return (0..steps).map { i ->
            val t = i.toDouble() / steps.toDouble()
            val a = sin((1.0 - t) * omega) / sinOmega
            val b = sin(t * omega) / sinOmega
            val x = a * x1 + b * x2
            val y = a * y1 + b * y2
            val z = a * z1 + b * z2
            val lat = atan2(z, sqrt(x * x + y * y)) * 180.0 / PI
            val lon = atan2(y, x) * 180.0 / PI
            lat to lon
        }
    }

    // Web Mercator normalized [0..1] coordinates
    fun lonToNormX(lon: Double): Double = (lon + 180.0) / 360.0

    fun latToNormY(lat: Double): Double {
        val clamped = lat.coerceIn(-85.0511, 85.0511)
        val rad = clamped * PI / 180.0
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
    }
}
