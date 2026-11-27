package com.tambal_ban.workshop.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.tambal_ban.core.network.SupabaseService
import com.tambal_ban.workshop.data.database.WorkshopDbHelper
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.util.regex.Pattern

class WorkshopRepositoryTest {

    private val service = mockk<SupabaseService>()
    private val dbHelper = mockk<WorkshopDbHelper>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)
    private val connectivityManager = mockk<ConnectivityManager>()
    private val network = mockk<Network>()
    private val capabilities = mockk<NetworkCapabilities>()
    private lateinit var repository: WorkshopRepository

    private fun mockWorkshop(id: String = "ws-1") = Workshop(
        id = id,
        name = "Tambal Ban Jaya",
        lat = -6.2,
        lon = 106.8,
        phone = "08123456789",
        address = "Jl. Test No.1"
    )

    @Before
    fun setUp() {
        repository = WorkshopRepository(dbHelper, service)
        every { context.getSystemService(Context.CONNECTIVITY_SERVICE) } returns connectivityManager
        every { connectivityManager.activeNetwork } returns network
        every { connectivityManager.getNetworkCapabilities(network) } returns capabilities
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns true
    }

    @Test
    fun `getWorkshopsInBounds success returns workshop list`() = runTest {
        val workshops = listOf(mockWorkshop())
        coEvery { service.getWorkshopsInBounds(any(), any(), any(), any(), any(), any(), any()) } returns
            Response.success(workshops)

        val result = repository.getWorkshopsInBounds(-6.3, -6.1, 106.7, 106.9, context)

        assertEquals(1, result.size)
        assertEquals("ws-1", result.first().id)
    }

    @Test
    fun `getWorkshopsInBounds API failure falls back to local DB empty`() = runTest {
        coEvery { service.getWorkshopsInBounds(any(), any(), any(), any(), any(), any(), any()) } returns
            Response.error(500, "".toResponseBody("application/json".toMediaType()))
        every { dbHelper.getWorkshopsInBounds(any(), any(), any(), any()) } returns null

        val result = repository.getWorkshopsInBounds(-6.3, -6.1, 106.7, 106.9, context)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `getWorkshopsInBounds network exception falls back to local DB`() = runTest {
        coEvery { service.getWorkshopsInBounds(any(), any(), any(), any(), any(), any(), any()) } throws
            java.io.IOException("No network")
        every { dbHelper.getWorkshopsInBounds(any(), any(), any(), any()) } returns null

        val result = repository.getWorkshopsInBounds(-6.3, -6.1, 106.7, 106.9, context)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `getWorkshopsInBounds offline uses local DB`() = runTest {
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns false
        every { dbHelper.getWorkshopsInBounds(any(), any(), any(), any()) } returns null

        val result = repository.getWorkshopsInBounds(-6.3, -6.1, 106.7, 106.9, context)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `getWorkshopById success returns workshop`() = runTest {
        val workshop = mockWorkshop()
        coEvery { service.getWorkshopById(any()) } returns Response.success(listOf(workshop))

        val result = repository.getWorkshopById("ws-1")

        assertNotNull(result)
        assertEquals("ws-1", result?.id)
    }

    @Test
    fun `getWorkshopById error response returns null`() = runTest {
        coEvery { service.getWorkshopById(any()) } returns
            Response.error(404, "".toResponseBody("application/json".toMediaType()))

        val result = repository.getWorkshopById("ws-1")

        assertNull(result)
    }

    @Test
    fun `getWorkshopById network exception returns null`() = runTest {
        coEvery { service.getWorkshopById(any()) } throws java.io.IOException("Timeout")

        val result = repository.getWorkshopById("ws-1")

        assertNull(result)
    }

    @Test
    fun `searchWorkshops success returns list`() = runTest {
        val workshops = listOf(mockWorkshop())
        coEvery { service.searchWorkshops(any(), any(), any(), any()) } returns Response.success(workshops)

        val result = repository.searchWorkshops("jaya", context)

        assertEquals(1, result.size)
    }

    @Test
    fun `searchWorkshops offline uses local DB`() = runTest {
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns false
        every { dbHelper.readableDatabase } returns mockk(relaxed = true) {
            every { query(any(), any(), any(), any(), any(), any(), any(), any()) } returns mockk(relaxed = true) {
                every { moveToNext() } returns false
                every { close() } returns Unit
            }
        }

        val result = repository.searchWorkshops("jaya", context)

        assertTrue(result.isEmpty())
    }

    private fun fixtureCursor(rows: List<Workshop>): Cursor {
        val columns = listOf(
            "id", "name", "lat", "lon", "phone", "address", "city", "province",
            "opening_hours", "rating", "total_reviews", "image_url", "source", "verified", "created_at"
        )
        var position = -1
        return mockk<Cursor> {
            every { moveToNext() } answers { ++position < rows.size }
            every { getColumnIndexOrThrow(any()) } answers { columns.indexOf(firstArg<String>()) }
            every { getString(any()) } answers {
                val row = rows[position]
                when (columns[firstArg<Int>()]) {
                    "id" -> row.id
                    "name" -> row.name
                    "phone" -> row.phone
                    "address" -> row.address
                    "city" -> row.city
                    "province" -> row.province
                    "opening_hours" -> row.openingHours
                    "image_url" -> row.imageUrl
                    "source" -> row.source
                    "created_at" -> row.createdAt
                    else -> error("Unexpected string column")
                }
            }
            every { getDouble(any()) } answers {
                val row = rows[position]
                when (columns[firstArg<Int>()]) {
                    "lat" -> row.lat
                    "lon" -> row.lon
                    "rating" -> row.rating
                    else -> error("Unexpected double column")
                }
            }
            every { getInt(any()) } answers {
                val row = rows[position]
                when (columns[firstArg<Int>()]) {
                    "verified" -> if (row.verified) 1 else 0
                    "total_reviews" -> row.totalReviews
                    else -> error("Unexpected integer column")
                }
            }
            every { close() } returns Unit
        }
    }

    private val legacyLimitPattern = Pattern.compile("\\s*\\d+\\s*(,\\s*\\d+\\s*)?")

    private fun parsePagination(limit: String?): Pair<Long?, Long> {
        if (limit == null) return null to 0L
        val parts = limit.split(',').map { it.trim().toLong() }
        return if (parts.size == 2) parts[1] to parts[0] else parts[0] to 0L
    }

    private fun offlineQueryFixture(
        rows: List<Workshop>,
        queries: MutableList<Pair<String?, String?>>
    ) {
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns false
        val db = mockk<SQLiteDatabase>()
        every { dbHelper.readableDatabase } returns db

        fun queryCursor(selection: String?, order: String?, limit: String?, selectionArgs: Array<String>?): Cursor {
            // SQLiteQueryBuilder on Android 10 validates this before building the SQL.
            if (limit != null && !legacyLimitPattern.matcher(limit).matches()) {
                throw IllegalArgumentException("invalid LIMIT clauses:$limit")
            }
            queries.add(order to limit)
            val term = selectionArgs?.firstOrNull()?.trim('%')
            val verifiedOnly = selection?.let {
                Regex("\\bverified\\s*=\\s*1\\b", RegexOption.IGNORE_CASE).containsMatchIn(it)
            } == true
            var selected = rows.filter {
                (!verifiedOnly || it.verified) &&
                    (term == null || it.name.contains(term, ignoreCase = true) ||
                        it.city?.contains(term, ignoreCase = true) == true)
            }
            if (!order.isNullOrBlank()) {
                selected = selected.sortedWith(compareBy<Workshop> { it.name }.thenBy { it.id })
            }
            val (count, offset) = parsePagination(limit)
            selected = selected.drop(offset.coerceAtMost(selected.size.toLong()).toInt())
            if (count != null && count < selected.size.toLong()) selected = selected.take(count.toInt())
            return fixtureCursor(selected)
        }

        every { db.query(any(), any(), any(), any(), any(), any(), any()) } answers {
            queryCursor(arg(2), arg(6), null, arg(3))
        }
        every { db.query(any(), any(), any(), any(), any(), any(), any(), any()) } answers {
            queryCursor(arg(2), arg(6), arg(7), arg(3))
        }
    }

    private fun assertPagedQueries(queries: List<Pair<String?, String?>>) {
        assertTrue(
            "Every page needs name order with a stable ID tie-breaker",
            queries.all { it.first == "name ASC, id ASC" }
        )
        assertEquals(listOf(1L to 0L, 1L to 1L, 1L to 2L), queries.map { parsePagination(it.second) })
    }

    @Test
    fun `offline all workshops pages honor limit offset stable order and exhaustion`() = runTest {
        val queries = mutableListOf<Pair<String?, String?>>()
        offlineQueryFixture(
            listOf(
                mockWorkshop("ws-2").copy(verified = true),
                mockWorkshop("ws-1").copy(verified = true),
                mockWorkshop("unverified").copy(name = "A Jaya", verified = false)
            ),
            queries
        )

        val pages = (0..2).map { offset ->
            repository.getAllWorkshops(context, limit = 1, offset = offset).map { it.id }
        }

        assertEquals(listOf(listOf("ws-1"), listOf("ws-2"), emptyList<String>()), pages)
        assertPagedQueries(queries)
    }

    @Test
    fun `offline search pages honor limit offset name or city matching and exhaustion`() = runTest {
        val queries = mutableListOf<Pair<String?, String?>>()
        offlineQueryFixture(
            listOf(
                mockWorkshop("ws-2").copy(name = "Workshop Other", city = "Jaya", verified = true),
                mockWorkshop("ws-3").copy(name = "Unrelated", city = "Bandung", verified = true),
                mockWorkshop("ws-1").copy(verified = true),
                mockWorkshop("unverified").copy(name = "A Jaya", city = "Jaya", verified = false),
            ),
            queries
        )

        val pages = (0..2).map { offset ->
            repository.searchWorkshops("jaya", context, limit = 1, offset = offset).map { it.id }
        }

        assertEquals(listOf(listOf("ws-1"), listOf("ws-2"), emptyList<String>()), pages)
        assertPagedQueries(queries)
    }

    @Test
    fun `offline nearby pagination follows radius filtering and distance sorting`() = runTest {
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns false
        val rows = listOf(
            mockWorkshop("outside").copy(lat = -6.225, lon = 106.825, verified = true),
            mockWorkshop("farther").copy(lon = 106.81, verified = true),
            mockWorkshop("closest").copy(lon = 106.805, verified = true)
        )
        every { dbHelper.getWorkshopsInBounds(any(), any(), any(), any()) } answers { fixtureCursor(rows) }

        val pages = (0..2).map { offset ->
            repository.getNearbyWorkshops(-6.2, 106.8, 3000, context, limit = 1, offset = offset).map { it.id }
        }

        assertEquals(listOf(listOf("closest"), listOf("farther"), emptyList<String>()), pages)
    }

    @Test
    fun `offline all and search offset only return verified ordered remainder then exhaust`() = runTest {
        val queries = mutableListOf<Pair<String?, String?>>()
        offlineQueryFixture(
            listOf(
                mockWorkshop("ws-3").copy(name = "Z Jaya", verified = true),
                mockWorkshop("unverified").copy(name = "A Jaya", verified = false),
                mockWorkshop("ws-2").copy(name = "M Jaya", verified = true),
                mockWorkshop("ws-1").copy(name = "B Jaya", verified = true)
            ),
            queries
        )

        val allRemainder = repository.getAllWorkshops(context, limit = null, offset = 1)
        val allExhausted = repository.getAllWorkshops(context, limit = null, offset = 3)
        val searchRemainder = repository.searchWorkshops("jaya", context, limit = null, offset = 1)
        val searchExhausted = repository.searchWorkshops("jaya", context, limit = null, offset = 3)

        assertEquals(listOf("ws-2", "ws-3"), allRemainder.map { it.id })
        assertTrue(allExhausted.isEmpty())
        assertEquals(listOf("ws-2", "ws-3"), searchRemainder.map { it.id })
        assertTrue(searchExhausted.isEmpty())
        assertTrue((allRemainder + searchRemainder).all { it.verified })
        assertTrue(queries.all { it.first == "name ASC, id ASC" })
    }
}
