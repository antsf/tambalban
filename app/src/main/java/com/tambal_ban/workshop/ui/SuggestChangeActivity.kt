package com.tambal_ban.workshop.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.ui.LoginActivity
import com.tambal_ban.core.network.serverError
import com.tambal_ban.core.network.userMessage
import com.tambal_ban.core.ui.BaseActivity
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.databinding.ActivitySuggestChangeBinding
import com.tambal_ban.workshop.data.ChangeBodies
import com.tambal_ban.workshop.data.Twin
import com.tambal_ban.workshop.data.WorkshopFields
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker

/** The four kinds of suggestion (tambalban-web flows.md §4). One screen; [Kind] picks what shows. */
class SuggestChangeActivity : BaseActivity() {

    enum class Kind(val wire: String, val title: Int) {
        DATA("update", R.string.suggest_data),
        LOCATION("location", R.string.suggest_location),
        CLOSED("closed", R.string.suggest_closed),
        DUPLICATE("duplicate", R.string.suggest_duplicate),
    }

    private lateinit var binding: ActivitySuggestChangeBinding
    private lateinit var kind: Kind
    private lateinit var workshopId: String
    private var fields: WorkshopFields? = null
    private var photo: Uri? = null
    private var pendingImageUrl: String? = null

    private val app get() = application as TambalBanApp

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photo = uri
            binding.tvPhotoChosen.visibility = View.VISIBLE
        }
    }

    private val serviceBoxes by lazy {
        with(binding) {
            ChangeBodies.SERVICES.zip(
                listOf<CheckBox>(cbMotorcycle, cbCar, cbTruck, cbTubeless, cbVulcanizer, cbBalancing, cbSpooring, cbRoadside)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySuggestChangeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySafeArea(binding.root)

        kind = Kind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: Kind.DATA.name)
        workshopId = intent.getStringExtra(EXTRA_ID) ?: return finish()

        binding.header.tvHeader.setText(kind.title)
        binding.header.btnBack.setOnClickListener { finish() }
        binding.btnRetry.setOnClickListener { load() }
        binding.btnSend.setOnClickListener { send() }
        binding.btnPhoto.setOnClickListener {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        load()
    }

    override fun onResume() {
        super.onResume()
        binding.map.onResume()
    }

    override fun onPause() {
        binding.map.onPause()
        super.onPause()
    }

    /** The form only opens on what the server holds now: a cached copy would propose stale values. */
    private fun load() {
        binding.groupError.visibility = View.GONE
        binding.form.visibility = View.GONE
        binding.progress.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val current = app.apiService.getWorkshopFields(workshopId).body() ?: error("no workshop")
                val mine = app.apiService.getMyChanges().body() ?: error("no session")
                val twins = if (kind == Kind.DUPLICATE) app.apiService.getTwins(workshopId).body() ?: error("no twins") else emptyList()
                val open = mine.firstOrNull { it.workshopId == workshopId && it.kind == kind.wire && it.status == "pending" }
                fields = current
                show(current, open?.payload ?: JsonObject(emptyMap()), open?.note.orEmpty(), twins)
            } catch (e: Exception) {
                if (!app.authRepository.isLoggedIn()) signIn() else binding.groupError.visibility = View.VISIBLE
            } finally {
                binding.progress.visibility = View.GONE
            }
        }
    }

    private fun show(current: WorkshopFields, sent: JsonObject, note: String, twins: List<Twin>) = with(binding) {
        form.visibility = View.VISIBLE
        tvWorkshop.text = current.name
        etNote.setText(note)
        btnSend.visibility = View.VISIBLE
        when (kind) {
            Kind.DATA -> showData(current, sent)
            Kind.LOCATION -> showMap(current, sent)
            Kind.CLOSED -> {
                groupClosed.visibility = View.VISIBLE
                when (sent.text("state")) {
                    "closed" -> rbClosed.isChecked = true
                    "moved" -> rbMoved.isChecked = true
                    "unsure" -> rbUnsure.isChecked = true
                }
            }
            Kind.DUPLICATE -> {
                groupDuplicate.visibility = View.VISIBLE
                rgTwins.removeAllViews()
                twins.forEach { twin ->
                    rgTwins.addView(RadioButton(this@SuggestChangeActivity).apply {
                        id = View.generateViewId()
                        tag = twin.id
                        text = "${twin.name} · ${twin.meters.toInt()} m"
                        minHeight = resources.getDimensionPixelSize(R.dimen.touch_target_min)
                        layoutParams = RadioGroup.LayoutParams(RadioGroup.LayoutParams.MATCH_PARENT, RadioGroup.LayoutParams.WRAP_CONTENT)
                        isChecked = twin.id == sent.text("other_id")
                    })
                }
                if (twins.isEmpty()) {
                    tvNoTwins.visibility = View.VISIBLE
                    // Nothing to report: no button that cannot work.
                    btnSend.visibility = View.GONE
                }
            }
        }
    }

    private fun showData(current: WorkshopFields, sent: JsonObject) = with(binding) {
        groupData.visibility = View.VISIBLE
        fun value(key: String, published: String?) = if (key in sent) sent.text(key).orEmpty() else published.orEmpty()
        etName.setText(value("name", current.name))
        etAddress.setText(value("address", current.address))
        etPhone.setText(value("phone", current.phone))
        etHours.setText(value("opening_hours", current.openingHours))
        cbWhatsapp.isChecked = ChangeBodies.sameNumber(value("whatsapp", current.whatsapp), value("phone", current.phone))
        val services = (sent["services"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.toSet()
            ?: current.services()
        serviceBoxes.forEach { (key, box) -> box.isChecked = key in services }
        pendingImageUrl = sent.text("image_url")
        tvPhotoChosen.visibility = if (pendingImageUrl != null) View.VISIBLE else View.GONE
    }

    /** The pin stays at the map's centre and the map moves under it, as on the add form on the web. */
    private fun showMap(current: WorkshopFields, sent: JsonObject) = with(binding) {
        groupLocation.visibility = View.VISIBLE
        val published = GeoPoint(current.lat, current.lon)
        val start = GeoPoint(sent.number("lat") ?: current.lat, sent.number("lon") ?: current.lon)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.controller.setZoom(18.0)
        map.controller.setCenter(start)
        map.overlays.clear()
        map.overlays.add(Marker(map).apply {
            position = published
            title = getString(R.string.suggest_old_pin)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            alpha = 0.5f
        })
        fun moved() {
            tvMoved.text = getString(
                R.string.suggest_moved,
                ChangeBodies.movedMeters(current.lat, current.lon, map.mapCenter.latitude, map.mapCenter.longitude),
            )
        }
        map.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean { moved(); return false }
            override fun onZoom(event: ZoomEvent?): Boolean { moved(); return false }
        })
        // The map lives in a scroll view: keep a drag on it from scrolling the page.
        map.setOnTouchListener { view, _ -> view.parent.requestDisallowInterceptTouchEvent(true); false }
        map.post { moved() }
        Unit
    }

    private fun send() {
        val note = binding.etNote.text.toString()
        val body: JsonObject? = when (kind) {
            Kind.DATA -> null // built after the photo upload
            Kind.LOCATION -> ChangeBodies.location(binding.map.mapCenter.latitude, binding.map.mapCenter.longitude, note)
            Kind.CLOSED -> when (binding.rgClosed.checkedRadioButtonId) {
                R.id.rbClosed -> ChangeBodies.closed("closed", note)
                R.id.rbMoved -> ChangeBodies.closed("moved", note)
                R.id.rbUnsure -> ChangeBodies.closed("unsure", note)
                else -> return toast(getString(R.string.suggest_pick_one))
            }
            Kind.DUPLICATE -> binding.rgTwins.findViewById<View>(binding.rgTwins.checkedRadioButtonId)
                ?.let { ChangeBodies.duplicate(it.tag as String, note) }
                ?: return toast(getString(R.string.suggest_pick_one))
        }
        binding.btnSend.setLoading(true)
        lifecycleScope.launch {
            try {
                val response = app.apiService.submitChange(workshopId, body ?: dataBody(note))
                if (response.isSuccessful) {
                    AnalyticsHelper.logEvent("suggest_change")
                    toast(getString(R.string.suggest_sent))
                    finish()
                } else if (response.code() == 401) {
                    signIn()
                } else {
                    toast(response.serverError().userMessage(this@SuggestChangeActivity, R.string.suggest_failed))
                }
            } catch (e: Exception) {
                toast(e.userMessage(this@SuggestChangeActivity, R.string.suggest_failed))
            } finally {
                binding.btnSend.setLoading(false)
            }
        }
    }

    private suspend fun dataBody(note: String): JsonObject {
        val imageUrl = photo?.let { app.workshopRepository.uploadImage(it, this) } ?: pendingImageUrl
        return with(binding) {
            ChangeBodies.data(
                etName.text, etAddress.text, etPhone.text, cbWhatsapp.isChecked, etHours.text,
                serviceBoxes.filter { it.second.isChecked }.map { it.first }.toSet(), imageUrl, note,
            )
        }
    }

    private fun signIn() {
        toast(getString(R.string.suggest_login))
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    private fun JsonObject.number(key: String): Double? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull

    companion object {
        private const val EXTRA_ID = "workshop_id"
        private const val EXTRA_KIND = "kind"

        fun intent(context: Context, workshopId: String, kind: Kind): Intent =
            Intent(context, SuggestChangeActivity::class.java).putExtra(EXTRA_ID, workshopId).putExtra(EXTRA_KIND, kind.name)
    }
}
