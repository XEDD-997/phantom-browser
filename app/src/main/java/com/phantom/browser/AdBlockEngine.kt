package com.phantom.browser

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

class AdBlockEngine(private val context: Context) {

    companion object {
        private const val TAG = "PhantomAdBlock"

        // Hardcoded aggressive blocklist of ad/tracker domain patterns
        private val BLOCKED_DOMAIN_PATTERNS = listOf(
            // Major ad networks
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "google-analytics.com", "googletagmanager.com", "googletagservices.com",
            "pagead2.googlesyndication.com", "adservice.google.",
            "facebook.com/tr", "connect.facebook.net/en_US/fbevents",
            "ads.facebook.com", "pixel.facebook.com",
            "ads.twitter.com", "analytics.twitter.com",
            "ads.yahoo.com", "analytics.yahoo.com",
            "adsserver.", "adserver.", "adserv.",

            // Common ad domains
            "adnxs.com", "adsrvr.org", "adtechus.com", "advertising.com",
            "adobedtm.com", "ad.doubleclick.net", "adform.net",
            "admob.com", "adsymptotic.com", "adtrue.com",
            "amazon-adsystem.com", "analytics.google.com",
            "app.adjust.com", "app.appsflyer.com",
            "bidswitch.net", "bluekai.com", "bounceexchange.com",
            "branch.io", "brealtime.com", "brid.tv",
            "casalemedia.com", "cedexis.com", "chartbeat.com",
            "clicktale.net", "cloudflareinsights.com",
            "contextweb.com", "cpmstar.com", "crwdcntrl.net",
            "criteo.com", "criteo.net",
            "demdex.net", "demandbase.com", "districtm.io",
            "dotomi.com", "doubleverify.com",
            "emxdgt.com", "everesttech.net", "exelator.com",
            "eyeota.net", "fastclick.net",
            "flashtalking.com", "freewheel.com", "fwmrm.net",
            "go2cloud.org", "gumgum.com",
            "id5-sync.com", "imasdk.googleapis.com",
            "indexww.com", "inmobi.com", "insightexpressai.com",
            "intentiq.com", "ipredictive.com",
            "justpremium.com", "krxd.net",
            "liadm.com", "lijit.com", "liveintent.com",
            "liveramp.com", "lotame.com",
            "mathtag.com", "media.net", "mediavine.com",
            "mgid.com", "mixpanel.com", "moatads.com", "mookie1.com",
            "mopub.com", "myvisualiq.net",
            "nativo.com", "nexac.com",
            "onetag-sys.com", "openx.net", "ooyala.com",
            "outbrain.com", "owneriq.net",
            "pardot.com", "permutive.com", "pippio.com",
            "pro-market.net", "pubmatic.com", "pubmine.com",
            "quantserve.com", "rfihub.com", "richrelevance.com",
            "rlcdn.com", "rubiconproject.com",
            "s.amazon-adsystem.com", "sascdn.com",
            "sb.scorecardresearch.com", "scorecardresearch.com",
            "segment.com", "segment.io", "serving-sys.com",
            "sharethrough.com", "simpli.fi", "siteimproveanalytics.com",
            "sitescout.com", "smartadserver.com", "smaato.net",
            "spotxchange.com", "stickyadstv.com",
            "taboola.com", "tapad.com", "teads.tv",
            "tidaltv.com", "tiqcdn.com", "tremorhub.com",
            "tribalfusion.com", "turn.com", "tvpixel.com",
            "undertone.com", "unrulymedia.com",
            "viralize.com",
            "weborama.com",
            "yieldmo.com", "yimg.com/cv/",
            "zedo.com", "zemanta.com",

            // Popup / redirect networks
            "popads.net", "popcash.net", "propellerads.com",
            "juicyads.com", "exoclick.com", "trafficjunky.com",
            "pushcrew.com", "pushengage.com", "pushwoosh.com",
            "onesignal.com", "airpush.com", "startapp.com",
            "revenuehits.com", "hilltopads.com",
            "clickadu.com", "clickaine.com", "clickdealer.com",
            "revcontent.com", "content.ad", "contentabc.com",
            "trafficfactory.biz", "trafficstars.com",
            "adcash.com", "adsterra.com", "bidvertiser.com",
            "plugrush.com", "ero-advertising.com",
            "tsyndicate.com", "a-ads.com",

            // Streaming site ad networks
            "disqus.com/embed/", "disquscdn.com",
            "consensu.org", "trustarc.com",
            "cookiebot.com", "cookieinformation.com",
            "onetrust.com", "osano.com",

            // Crypto miners
            "coinhive.com", "coin-hive.com", "cryptoloot.pro",
            "jsecoin.com", "authedmine.com",
            "ppoi.org", "cryptonight.wasm",

            // Fingerprinting
            "fingerprintjs.com", "arkoselabs.com",

            // Aggressive popup domains commonly found on streaming sites
            "adrunnr.com", "adexchangecloud.com", "ad-maven.com",
            "admaven.com", "ad4mat.com", "adspyglass.com",
            "bongacams.com", "chaturbate.com",
            "dfrnt.com", "dl-protect.com",
            "eclkmpbn.com", "eclkmpsa.com",
            "fastlnk.com", "get-a-fuck.com",
            "hpyrdr.com", "imgclick.net",
            "jokerlivestream.com", "juicycpm.com",
            "lnkr.us", "mcafee.com/activate",
            "notification-ede.workers.dev",
            "onclicmax.com", "onclkds.com",
            "onclickrev.com", "onclicksuper.com",
            "popmyads.com", "privatecpm.com",
            "pushance.com", "pushno.com",
            "richpush.co", "richpush.com",
            "s2s.rayjump.com",
            "syndication.exosrv.com",
            "terraclick.com", "tf2content.com",
            "trackvoluum.com", "uselnk.com",
            "vengal.info", "volatileads.com",
            "whos.amung.us",
            "yamtrk.com", "yottos.com",
            "zergnet.com",

            // Notification spam
            "pushpushgo.com", "gravitec.net",
            "sendpulse.com/push", "webpushr.com",
            "subscribers.com", "push.world",
        )

        // URL path patterns to block
        private val BLOCKED_PATH_PATTERNS = listOf(
            "/ads/", "/ad/", "/adserver/",
            "/banner/", "/banners/",
            "/popup/", "/popunder/", "/popundr/",
            "/tracking/", "/tracker/", "/track/",
            "/pixel/", "/beacon/",
            "/analytics.", "/stat/", "/stats/",
            "prebid", "bidder",
            "/vast/", "/vpaid/", "/vmap/",
            "pagead", "show_ads", "showads",
            "adsense", "adsbygoogle",
            ".ads.", "ad_", "_ad.",
            "/sponsor/", "/sponsored/",
            "click.php", "popurl",
            "redirect.php", "go.php",
            "/out/", "/away/", "/jump/",
        )

        // File extensions to block
        private val BLOCKED_EXTENSIONS = listOf(
            ".gif?ad", ".gif?banner",
        )
    }

    // Runtime cache for fast lookups
    private val domainCache = ConcurrentHashMap<String, Boolean>()
    private var customBlockedDomains = mutableSetOf<String>()
    private var whitelistedDomains = mutableSetOf<String>()

    var shieldMode: ShieldMode = ShieldMode.AGGRESSIVE
        set(value) {
            field = value
            domainCache.clear()
        }

    enum class ShieldMode {
        AGGRESSIVE,   // Block everything possible
        RELAXED       // Allow minimal ads for site functionality
    }

    fun shouldBlockRequest(url: String, pageUrl: String?): Boolean {
        if (shieldMode == ShieldMode.RELAXED) {
            // In relaxed mode, only block the worst offenders
            return isAggressiveAdOrTracker(url)
        }
        return isBlocked(url, pageUrl)
    }

    private fun isBlocked(url: String, pageUrl: String?): Boolean {
        val lowerUrl = url.lowercase()

        // Check cache
        val cachedResult = domainCache[extractDomain(lowerUrl)]
        if (cachedResult != null) return cachedResult

        // Check whitelist
        val domain = extractDomain(lowerUrl)
        if (whitelistedDomains.any { domain.contains(it) }) {
            domainCache[domain] = false
            return false
        }

        val blocked = checkDomainPatterns(lowerUrl) ||
                checkPathPatterns(lowerUrl) ||
                checkCustomBlocked(lowerUrl) ||
                isThirdPartyTracker(lowerUrl, pageUrl)

        domainCache[domain] = blocked
        return blocked
    }

    private fun isAggressiveAdOrTracker(url: String): Boolean {
        val lowerUrl = url.lowercase()
        // Only block popup/redirect networks and crypto miners in relaxed mode
        val aggressivePatterns = listOf(
            "popads.net", "popcash.net", "propellerads.com",
            "juicyads.com", "exoclick.com", "trafficjunky.com",
            "coinhive.com", "coin-hive.com", "cryptoloot.pro",
            "onclicmax.com", "onclkds.com", "onclickrev.com",
            "pushcrew.com", "pushengage.com", "pushwoosh.com",
            "popunder", "popundr", "popup",
            "ad-maven.com", "admaven.com", "adsterra.com",
            "clickadu.com", "hilltopads.com",
            "trafficfactory.biz", "trafficstars.com",
            "bongacams.com", "chaturbate.com",
            "get-a-fuck.com", "privatecpm.com",
            "/popunder", "/popundr",
        )
        return aggressivePatterns.any { lowerUrl.contains(it) }
    }

    private fun checkDomainPatterns(url: String): Boolean {
        return BLOCKED_DOMAIN_PATTERNS.any { url.contains(it) }
    }

    private fun checkPathPatterns(url: String): Boolean {
        return BLOCKED_PATH_PATTERNS.any { url.contains(it) }
    }

    private fun checkCustomBlocked(url: String): Boolean {
        return customBlockedDomains.any { url.contains(it) }
    }

    private fun isThirdPartyTracker(url: String, pageUrl: String?): Boolean {
        if (pageUrl == null) return false
        val urlDomain = extractBaseDomain(url)
        val pageDomain = extractBaseDomain(pageUrl)
        if (urlDomain == pageDomain) return false

        // Third-party scripts with tracking indicators
        val trackingIndicators = listOf(
            "track", "pixel", "beacon", "analytics",
            "collect", "log", "metric", "telemetry",
            "fingerprint", "identify", "visitor",
        )
        return trackingIndicators.any { url.contains(it) }
    }

    fun addBlockedDomain(domain: String) {
        customBlockedDomains.add(domain.lowercase())
        domainCache.clear()
    }

    fun addWhitelistedDomain(domain: String) {
        whitelistedDomains.add(domain.lowercase())
        domainCache.clear()
    }

    fun removeWhitelistedDomain(domain: String) {
        whitelistedDomains.remove(domain.lowercase())
        domainCache.clear()
    }

    fun getBlockedCount(): Int = domainCache.count { it.value }

    private fun extractDomain(url: String): String {
        return try {
            val withoutProtocol = url.substringAfter("://")
            withoutProtocol.substringBefore("/").substringBefore(":")
        } catch (e: Exception) { url }
    }

    private fun extractBaseDomain(url: String): String {
        val domain = extractDomain(url)
        val parts = domain.split(".")
        return if (parts.size >= 2) {
            "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        } else domain
    }
}
