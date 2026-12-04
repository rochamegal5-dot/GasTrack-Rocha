package com.gastrack.rocha

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

@Serializable
data class UbicacionInsert(
    val repartidor_id: String,
    val lat: Double,
    val lng: Double,
    val latitude: Double = lat,
    val longitude: Double = lng,
    val velocidad: Double,
    val speed: Double = velocidad,
    val bateria: Int,
    val battery: Int = bateria,
    val precision_gps: Float = 0f,
    val en_movimiento: Boolean = velocidad > 3,
    val fecha_local: String,
    val hoy: String = fecha_local,
    val timestamp: String,
    val event_id: String
) {
    companion object {
        private fun formatear(fecha: Date, zona: String, patron: String): String {
            val sdf = SimpleDateFormat(patron, Locale.US)
            sdf.timeZone = TimeZone.getTimeZone(zona)
            return sdf.format(fecha)
        }

        fun crear(
            repartidorId: String,
            lat: Double,
            lng: Double,
            velocidadKmh: Double,
            bateria: Int,
            precision: Float,
            capturedAtMillis: Long
        ): UbicacionInsert {
            val capturada = Date(capturedAtMillis)
            val fechaLocal = formatear(capturada, "America/Montevideo", "yyyy-MM-dd")
            val timestampUtc = formatear(capturada, "UTC", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
            return UbicacionInsert(
                repartidor_id = repartidorId,
                lat = lat,
                lng = lng,
                latitude = lat,
                longitude = lng,
                velocidad = velocidadKmh,
                speed = velocidadKmh,
                bateria = bateria,
                battery = bateria,
                precision_gps = precision,
                en_movimiento = velocidadKmh > 3,
                fecha_local = fechaLocal,
                hoy = fechaLocal,
                timestamp = timestampUtc,
                event_id = UUID.randomUUID().toString()
            )
        }
    }
}
