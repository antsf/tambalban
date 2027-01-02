package com.tambal_ban.core.ads

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.ads.*
import com.google.android.gms.ads.nativead.AdChoicesView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import com.tambal_ban.R
import com.tambal_ban.core.utils.Constants

/** Manager class for AdMob ads */
class AdMobManager(private val context: Context) {

    private var nativeAd: NativeAd? = null

    /** Initialize AdMob */
    fun initialize() {
        MobileAds.initialize(context) { initializationStatus ->
            val status = initializationStatus.adapterStatusMap
            // AdMob initialized
        }
    }

    /**
     * One banner per screen, owned by that screen's lifecycle. The row keeps its height from the start so
     * nothing jumps when the ad arrives, and goes away only if no ad ever came.
     */
    fun loadBannerAd(owner: LifecycleOwner, adContainer: FrameLayout) {
        val banner = AdView(adContainer.context)
        var loaded = false
        banner.setAdSize(AdSize.BANNER)
        banner.adUnitId = Constants.ADMOB_BANNER_AD_UNIT
        banner.adListener =
                object : AdListener() {
                    override fun onAdLoaded() {
                        loaded = true
                        adContainer.visibility = View.VISIBLE
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        if (!loaded) adContainer.visibility = View.GONE // a failed refresh keeps the old ad
                    }
                }
        adContainer.addView(banner, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        owner.lifecycle.addObserver(
                object : DefaultLifecycleObserver {
                    override fun onResume(owner: LifecycleOwner) = banner.resume()
                    override fun onPause(owner: LifecycleOwner) = banner.pause()
                    override fun onDestroy(owner: LifecycleOwner) = banner.destroy()
                }
        )
        banner.loadAd(AdRequest.Builder().build())
    }

    /** Load native ad */
    fun loadNativeAd(callback: (NativeAd?) -> Unit) {
        val adLoader =
                AdLoader.Builder(context, Constants.ADMOB_NATIVE_AD_UNIT)
                        .forNativeAd { nativeAd ->
                            this.nativeAd = nativeAd
                            callback(nativeAd)
                        }
                        .withAdListener(
                                object : AdListener() {
                                    override fun onAdLoaded() {
                                        // Native ad loaded
                                    }

                                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                                        callback(null)
                                    }
                                }
                        )
                        .build()

        adLoader.loadAd(AdRequest.Builder().build())
    }

    /** Populate native ad view */
    fun populateNativeAdView(nativeAd: NativeAd, adView: NativeAdView) {
        adView.headlineView = adView.findViewById(R.id.ad_headline)
        adView.callToActionView = adView.findViewById(R.id.ad_call_to_action)
        adView.iconView = adView.findViewById(R.id.ad_icon)
        adView.advertiserView = adView.findViewById(R.id.ad_advertiser)
        adView.adChoicesView = adView.findViewById<AdChoicesView>(R.id.ad_choices)
        // One line at normal text size; with larger text the row grows instead of cutting the words off.
        (adView.headlineView as android.widget.TextView).maxLines =
                if (adView.resources.configuration.fontScale > 1f) Int.MAX_VALUE else 1

        adView.headlineView?.let { (it as? android.widget.TextView)?.text = nativeAd.headline }

        adView.callToActionView?.let {
            if (nativeAd.callToAction.isNullOrEmpty()) {
                it.visibility = View.GONE
            } else {
                it.visibility = View.VISIBLE
                (it as? android.widget.Button)?.text = nativeAd.callToAction
            }
        }

        adView.iconView?.let {
            if (nativeAd.icon != null) {
                (it as? android.widget.ImageView)?.setImageDrawable(nativeAd.icon?.drawable)
            } else {
                it.visibility = View.GONE
            }
        }

        adView.advertiserView?.let {
            if (nativeAd.advertiser.isNullOrEmpty()) {
                it.visibility = View.GONE
            } else {
                it.visibility = View.VISIBLE
                (it as? android.widget.TextView)?.text = nativeAd.advertiser
            }
        }

        adView.setNativeAd(nativeAd)
    }

    /** Destroy native ad */
    fun destroyNativeAd() {
        nativeAd?.destroy()
        nativeAd = null
    }
}
