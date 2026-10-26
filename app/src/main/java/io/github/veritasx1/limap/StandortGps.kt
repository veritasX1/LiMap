/*
 * Copyright 2026, LiSoftware
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.veritasx1.limap

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import org.maplibre.android.location.engine.LocationEngine
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineRequest
import org.maplibre.android.location.engine.LocationEngineResult

/**
 * Standort nur aus dem GPS-Empfänger (8f0b646e). MapLibres eigene Engine nimmt auch den
 * NETWORK_PROVIDER, der Funkzellen und WLANs an einen Dienst schickt; das will LiMap nicht.
 * Ohne Fix gibt es eben keinen Punkt – kein Rückgriff auf Netzortung.
 */
@SuppressLint("MissingPermission") // Aufrufer aktiviert erst nach erteilter ACCESS_FINE_LOCATION
class StandortGps(context: Context) : LocationEngine {
    private val lm = context.getSystemService(LocationManager::class.java)
    private val hoerer = HashMap<LocationEngineCallback<LocationEngineResult>, LocationListener>()

    override fun getLastLocation(callback: LocationEngineCallback<LocationEngineResult>) {
        val letzte = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        if (letzte != null) callback.onSuccess(LocationEngineResult.create(letzte))
        else callback.onFailure(IllegalStateException("Noch kein GPS-Fix"))
    }

    override fun requestLocationUpdates(
        request: LocationEngineRequest,
        callback: LocationEngineCallback<LocationEngineResult>,
        looper: Looper?,
    ) {
        removeLocationUpdates(callback)
        val h = LocationListener { ort: Location -> callback.onSuccess(LocationEngineResult.create(ort)) }
        hoerer[callback] = h
        lm.requestLocationUpdates(
            LocationManager.GPS_PROVIDER, request.interval, request.displacement, h, looper ?: Looper.getMainLooper()
        )
    }

    override fun requestLocationUpdates(request: LocationEngineRequest, pendingIntent: PendingIntent) {
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, request.interval, request.displacement, pendingIntent)
    }

    override fun removeLocationUpdates(callback: LocationEngineCallback<LocationEngineResult>) {
        hoerer.remove(callback)?.let { lm.removeUpdates(it) }
    }

    override fun removeLocationUpdates(pendingIntent: PendingIntent) {
        lm.removeUpdates(pendingIntent)
    }
}
