package com.tambal_ban.workshop.data
import com.tambal_ban.R
import com.tambal_ban.core.network.ServerError
import com.tambal_ban.core.network.serverError
import com.tambal_ban.core.utils.jpegBytes
import com.tambal_ban.workshop.ui.*
import com.tambal_ban.workshop.viewmodel.*
import com.tambal_ban.workshop.data.*

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.tambal_ban.core.network.TambalBanApiService
import com.tambal_ban.core.utils.CrashlyticsHelper
import com.tambal_ban.core.utils.GeoUtils
import com.tambal_ban.workshop.data.database.WorkshopDbHelper
import com.tambal_ban.workshop.data.database.mappers.WorkshopMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class WorkshopRepository(
    private val dbHelper: WorkshopDbHelper,
    private val apiService: TambalBanApiService
) {
    private val TAG = "WorkshopRepository"

    suspend fun getWorkshopsInBounds(
            minLat: Double,
            maxLat: Double,
            minLng: Double,
            maxLng: Double,
            context: Context
    ): List<Workshop> =
            withContext(Dispatchers.IO) {
                if (isNetworkAvailable(context)) {
                    try {
                        val response = apiService.getWorkshops(
                            minLat = minLat, maxLat = maxLat, minLng = minLng, maxLng = maxLng
                        )
                        if (response.isSuccessful) {
                            val workshops = response.body() ?: emptyList()
                            saveWorkshopsToDb(workshops)
                            return@withContext workshops
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error fetching workshops", e)
                        CrashlyticsHelper.logNonFatal(e, "getWorkshopsInBounds failed")
                    }
                }

                val workshops = mutableListOf<Workshop>()
                val cursor = dbHelper.getWorkshopsInBounds(minLat, maxLat, minLng, maxLng)
                cursor?.use {
                    while (it.moveToNext()) {
                        workshops.add(WorkshopMapper.fromCursor(it))
                    }
                }
                return@withContext workshops
            }

    suspend fun getNearbyWorkshops(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        context: Context,
        limit: Int? = null,
        offset: Int? = null
    ): List<Workshop> =
        withContext(Dispatchers.IO) {
            val radiusKm = radiusMeters / 1000.0
            val radiusDegrees = radiusKm / 111.0
            val minLat = lat - radiusDegrees
            val maxLat = lat + radiusDegrees
            val minLng = lon - radiusDegrees
            val maxLng = lon + radiusDegrees

            if (isNetworkAvailable(context)) {
                try {
                    val response = apiService.getWorkshops(
                        minLat = minLat, maxLat = maxLat, minLng = minLng, maxLng = maxLng
                    )
                    if (response.isSuccessful) {
                        val workshops = response.body() ?: emptyList()
                        saveWorkshopsToDb(workshops)
                        return@withContext workshops.onEach {
                            it.distance = GeoUtils.calculateDistance(lat, lon, it.lat, it.lon)
                        }.filter { it.distance!! <= radiusKm }
                         .sortedBy { it.distance }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error fetching nearby workshops", e)
                    CrashlyticsHelper.logNonFatal(e, "getNearbyWorkshops failed")
                }
            }
            return@withContext findNearestWorkshops(lat, lon, radiusKm.toInt())
        }

    suspend fun findNearestWorkshops(
            userLat: Double,
            userLng: Double,
            radiusKm: Int
    ): List<Workshop> =
            withContext(Dispatchers.IO) {
                val radiusDegrees = radiusKm * 0.01
                val minLat = userLat - radiusDegrees
                val maxLat = userLat + radiusDegrees
                val minLng = userLng - radiusDegrees
                val maxLng = userLng + radiusDegrees

                val workshops = mutableListOf<Workshop>()
                val cursor = dbHelper.getWorkshopsInBounds(minLat, maxLat, minLng, maxLng)
                cursor?.use {
                    while (it.moveToNext()) {
                        val workshop = WorkshopMapper.fromCursor(it)
                        workshop.distance = GeoUtils.calculateDistance(
                            userLat, userLng, workshop.lat, workshop.lon
                        )
                        if (workshop.distance!! <= radiusKm) {
                            workshops.add(workshop)
                        }
                    }
                }
                return@withContext workshops.sortedBy { it.distance }
            }

    suspend fun getAllWorkshops(
        context: Context,
        limit: Int? = null,
        offset: Int? = null
    ): List<Workshop> =
        withContext(Dispatchers.IO) {
            if (isNetworkAvailable(context)) {
                try {
                    val response = apiService.getWorkshops()
                    if (response.isSuccessful) {
                        val workshops = response.body() ?: emptyList()
                        saveWorkshopsToDb(workshops)
                        return@withContext workshops
                    } else {
                        Log.e(TAG, "getAllWorkshops error: ${response.errorBody()?.string()}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error fetching all workshops", e)
                    CrashlyticsHelper.logNonFatal(e, "getAllWorkshops failed")
                }
            }

            val workshops = mutableListOf<Workshop>()
            val db = dbHelper.readableDatabase
            val cursor = db.query(
                WorkshopDbHelper.TABLE_WORKSHOPS,
                null, null, null, null, null, null,
                if (limit != null) "$limit" else null
            )
            cursor.use {
                while (it.moveToNext()) {
                    workshops.add(WorkshopMapper.fromCursor(it))
                }
            }
            return@withContext workshops
        }

    suspend fun getClosestWorkshop(userLat: Double, userLng: Double): Workshop? =
            withContext(Dispatchers.IO) {
                val cursor = dbHelper.getClosestWorkshop(userLat, userLng, 0.05)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val workshop = WorkshopMapper.fromCursor(it)
                        workshop.distance = GeoUtils.calculateDistance(
                            userLat, userLng, workshop.lat, workshop.lon
                        )
                        return@withContext workshop
                    }
                }
                return@withContext null
            }

    suspend fun searchWorkshops(
        query: String,
        context: Context,
        limit: Int? = null,
        offset: Int? = null
    ): List<Workshop> =
        withContext(Dispatchers.IO) {
            if (isNetworkAvailable(context)) {
                try {
                    val response = apiService.getWorkshops(search = query)
                    if (response.isSuccessful) {
                        return@withContext response.body() ?: emptyList()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error searching workshops", e)
                    CrashlyticsHelper.logNonFatal(e, "searchWorkshops failed")
                }
            }

            val workshops = mutableListOf<Workshop>()
            val db = dbHelper.readableDatabase
            val cursor = db.query(
                WorkshopDbHelper.TABLE_WORKSHOPS,
                null,
                "${WorkshopDbHelper.COLUMN_NAME} LIKE ? OR ${WorkshopDbHelper.COLUMN_CITY} LIKE ?",
                arrayOf("%$query%", "%$query%"),
                null, null, null
            )
            cursor.use {
                while (it.moveToNext()) {
                    workshops.add(WorkshopMapper.fromCursor(it))
                }
            }
            return@withContext workshops
        }

    suspend fun getWorkshopById(id: String): Workshop? =
            withContext(Dispatchers.IO) {
                try {
                    val response = apiService.getWorkshopById(id)
                    if (response.isSuccessful) {
                        return@withContext response.body()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error fetching workshop by ID", e)
                    CrashlyticsHelper.logNonFatal(e, "getWorkshopById failed")
                }

                val db = dbHelper.readableDatabase
                val cursor = db.query(
                    WorkshopDbHelper.TABLE_WORKSHOPS,
                    null,
                    "${WorkshopDbHelper.COLUMN_ID} = ?",
                    arrayOf(id),
                    null, null, null
                )
                cursor.use {
                    if (it.moveToFirst()) {
                        return@withContext WorkshopMapper.fromCursor(it)
                    }
                }
                return@withContext null
            }

    suspend fun addWorkshop(
        submission: WorkshopSubmission,
        imageUri: Uri? = null,
        context: Context
    ): Result<Workshop> = withContext(Dispatchers.IO) {
        try {
            var finalSubmission = submission
            if (imageUri != null) {
                val imageUrl = uploadImage(imageUri, context)
                finalSubmission = submission.copy(imageUrl = imageUrl)
            }

            val response = apiService.addWorkshop(finalSubmission)
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(response.serverError())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error adding workshop", e)
            CrashlyticsHelper.logNonFatal(e, "addWorkshop failed")
            Result.failure(e)
        }
    }

    suspend fun uploadImage(imageUri: Uri, context: Context): String {
        val bytes = jpegBytes(context, imageUri) ?: throw ServerError(context.getString(R.string.error_photo_unreadable))
        val body = bytes.toRequestBody("image/jpeg".toMediaType())
        val part = MultipartBody.Part.createFormData("file", "workshop.jpg", body)
        val response = apiService.uploadWorkshopImage(part)
        if (!response.isSuccessful || response.body() == null) {
            throw response.serverError()
        }
        return response.body()!!.url
    }

    private fun saveWorkshopsToDb(workshops: List<Workshop>) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            workshops.forEach { workshop ->
                db.insertWithOnConflict(
                        WorkshopDbHelper.TABLE_WORKSHOPS,
                        null,
                        WorkshopMapper.toContentValues(workshop),
                        android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving to DB", e)
        } finally {
            db.endTransaction()
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val connectivityManager =
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
