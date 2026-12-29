package com.local.batterymonitor.usage

import com.local.batterymonitor.data.BuiltInCategories

/**
 * Bundled offline catalog of popular global & Indian apps.
 * Matches exact package IDs first, then substring rules.
 */
object PopularAppsCatalog {

    private val EXACT_PACKAGES: Map<String, String> = mapOf(
        // Finance & Payments (UPI, Indian & global banking, investing)
        "com.google.android.apps.nbu.paisa.user" to BuiltInCategories.FINANCE, // Google Pay India
        "com.google.android.apps.walletnfcrel" to BuiltInCategories.FINANCE,
        "com.samsung.android.spay" to BuiltInCategories.FINANCE,
        "com.phonepe.app" to BuiltInCategories.FINANCE,
        "net.one97.paytm" to BuiltInCategories.FINANCE,
        "in.org.npci.upiapp" to BuiltInCategories.FINANCE, // BHIM
        "com.dreamplug.androidapp" to BuiltInCategories.FINANCE, // CRED
        "com.zerodha.kite3" to BuiltInCategories.FINANCE,
        "com.nextbillion.groww" to BuiltInCategories.FINANCE,
        "in.upstox.app" to BuiltInCategories.FINANCE,
        "com.indwealth" to BuiltInCategories.FINANCE,
        "com.snapwork.hdfc" to BuiltInCategories.FINANCE,
        "com.csam.icici.bank.imobile" to BuiltInCategories.FINANCE,
        "com.sbi.lotusintouch" to BuiltInCategories.FINANCE, // YONO SBI
        "com.msf.kbank.mobile" to BuiltInCategories.FINANCE, // Kotak
        "com.axis.mobile" to BuiltInCategories.FINANCE,
        "money.jupiter" to BuiltInCategories.FINANCE,
        "com.epifi.paisa" to BuiltInCategories.FINANCE, // Fi Money
        "indwin.c3.shareapp" to BuiltInCategories.FINANCE, // Slice
        "com.naviapp" to BuiltInCategories.FINANCE,
        "com.mobikwik_new" to BuiltInCategories.FINANCE,
        "com.freecharge.android" to BuiltInCategories.FINANCE,

        // Shopping & Quick Commerce (India + global)
        "in.amazon.mshop.android.shopping" to BuiltInCategories.SHOPPING,
        "com.amazon.mshop.android.shopping" to BuiltInCategories.SHOPPING,
        "com.flipkart.android" to BuiltInCategories.SHOPPING,
        "com.myntra.android" to BuiltInCategories.SHOPPING,
        "com.ril.ajio" to BuiltInCategories.SHOPPING,
        "com.meesho.supply" to BuiltInCategories.SHOPPING,
        "com.fsn.nykaa" to BuiltInCategories.SHOPPING,
        "com.grofers.customerapp" to BuiltInCategories.SHOPPING, // Blinkit
        "com.zeptoconsumerapp" to BuiltInCategories.SHOPPING, // Zepto
        "in.swiggy.android" to BuiltInCategories.SHOPPING,
        "com.application.zomato" to BuiltInCategories.SHOPPING,
        "com.bigbasket.mobileapp" to BuiltInCategories.SHOPPING,
        "com.jpl.jiomart" to BuiltInCategories.SHOPPING,
        "com.tatadigital.tcp" to BuiltInCategories.SHOPPING, // Tata Neu
        "com.snapdeal.main" to BuiltInCategories.SHOPPING,

        // Travel & Maps (India + global)
        "com.google.android.apps.maps" to BuiltInCategories.TRAVEL_MAPS,
        "com.waze" to BuiltInCategories.TRAVEL_MAPS,
        "com.ubercab" to BuiltInCategories.TRAVEL_MAPS,
        "com.olacabs.customer" to BuiltInCategories.TRAVEL_MAPS,
        "com.rapido.passenger" to BuiltInCategories.TRAVEL_MAPS,
        "in.juspay.nammayatri" to BuiltInCategories.TRAVEL_MAPS,
        "cris.org.in.prs.ima" to BuiltInCategories.TRAVEL_MAPS, // IRCTC Rail Connect
        "com.makemytrip" to BuiltInCategories.TRAVEL_MAPS,
        "com.goibibo" to BuiltInCategories.TRAVEL_MAPS,
        "in.redbus.android" to BuiltInCategories.TRAVEL_MAPS,
        "com.confirmtkt.lite" to BuiltInCategories.TRAVEL_MAPS,
        "com.ixigo.train.ixitrain" to BuiltInCategories.TRAVEL_MAPS,
        "com.easemytrip.android" to BuiltInCategories.TRAVEL_MAPS,
        "com.whereismytrain.android" to BuiltInCategories.TRAVEL_MAPS,

        // Social Media
        "com.instagram.android" to BuiltInCategories.SOCIAL_MEDIA,
        "com.instagram.barcelona" to BuiltInCategories.SOCIAL_MEDIA, // Threads
        "com.facebook.katana" to BuiltInCategories.SOCIAL_MEDIA,
        "com.twitter.android" to BuiltInCategories.SOCIAL_MEDIA,
        "com.reddit.frontpage" to BuiltInCategories.SOCIAL_MEDIA,
        "com.snapchat.android" to BuiltInCategories.SOCIAL_MEDIA,
        "com.linkedin.android" to BuiltInCategories.SOCIAL_MEDIA,
        "com.pinterest" to BuiltInCategories.SOCIAL_MEDIA,
        "in.mohalla.sharechat" to BuiltInCategories.SOCIAL_MEDIA,
        "in.mohalla.video" to BuiltInCategories.SOCIAL_MEDIA, // Moj
        "com.eterno.shortvideos" to BuiltInCategories.SOCIAL_MEDIA, // Josh

        // Messaging
        "com.whatsapp" to BuiltInCategories.MESSAGING,
        "com.whatsapp.w4b" to BuiltInCategories.MESSAGING,
        "org.telegram.messenger" to BuiltInCategories.MESSAGING,
        "org.thoughtcrime.securesms" to BuiltInCategories.MESSAGING, // Signal
        "com.facebook.orca" to BuiltInCategories.MESSAGING,
        "com.discord" to BuiltInCategories.MESSAGING,
        "com.Slack" to BuiltInCategories.MESSAGING,
        "com.samsung.android.messaging" to BuiltInCategories.MESSAGING,
        "com.google.android.apps.messaging" to BuiltInCategories.MESSAGING,

        // Calling
        "com.google.android.apps.meetings" to BuiltInCategories.CALLING,
        "us.zoom.videomeetings" to BuiltInCategories.CALLING,
        "com.microsoft.teams" to BuiltInCategories.CALLING,

        // Browsing
        "com.android.chrome" to BuiltInCategories.BROWSING,
        "com.sec.android.app.sbrowser" to BuiltInCategories.BROWSING,
        "org.mozilla.firefox" to BuiltInCategories.BROWSING,
        "com.brave.browser" to BuiltInCategories.BROWSING,
        "com.microsoft.emmx" to BuiltInCategories.BROWSING,
        "com.duckduckgo.mobile.android" to BuiltInCategories.BROWSING,
        "com.opera.browser" to BuiltInCategories.BROWSING,

        // Entertainment & Streaming
        "com.google.android.youtube" to BuiltInCategories.ENTERTAINMENT,
        "com.google.android.apps.youtube.music" to BuiltInCategories.ENTERTAINMENT,
        "com.netflix.mediaclient" to BuiltInCategories.ENTERTAINMENT,
        "com.amazon.avod.thirdpartyclient" to BuiltInCategories.ENTERTAINMENT, // Prime Video
        "in.startv.hotstar" to BuiltInCategories.ENTERTAINMENT,
        "com.jio.media.ondemand" to BuiltInCategories.ENTERTAINMENT, // JioCinema
        "com.sonyliv" to BuiltInCategories.ENTERTAINMENT,
        "com.graymatrix.did" to BuiltInCategories.ENTERTAINMENT, // ZEE5
        "com.spotify.music" to BuiltInCategories.ENTERTAINMENT,
        "com.jio.media.jiobeats" to BuiltInCategories.ENTERTAINMENT, // JioSaavn
        "com.bsbportal.music" to BuiltInCategories.ENTERTAINMENT, // Wynk
        "com.gaana" to BuiltInCategories.ENTERTAINMENT,
        "com.apple.android.music" to BuiltInCategories.ENTERTAINMENT,
        "org.videolan.vlc" to BuiltInCategories.ENTERTAINMENT,

        // Camera & Photos
        "com.sec.android.app.camera" to BuiltInCategories.CAMERA_PHOTOS,
        "com.android.camera2" to BuiltInCategories.CAMERA_PHOTOS,
        "com.google.android.GoogleCamera" to BuiltInCategories.CAMERA_PHOTOS,
        "com.sec.android.gallery3d" to BuiltInCategories.CAMERA_PHOTOS,
        "com.google.android.apps.photos" to BuiltInCategories.CAMERA_PHOTOS,
        "com.niksoftware.snapseed" to BuiltInCategories.CAMERA_PHOTOS,
        "com.adobe.lrmobile" to BuiltInCategories.CAMERA_PHOTOS,
        "com.lemon.lvoverseas" to BuiltInCategories.CAMERA_PHOTOS, // CapCut
        "com.camerasideas.instashot" to BuiltInCategories.CAMERA_PHOTOS, // InShot
        "com.canva.editor" to BuiltInCategories.CAMERA_PHOTOS,

        // Education
        "com.duolingo" to BuiltInCategories.EDUCATION,
        "com.unacademyapp" to BuiltInCategories.EDUCATION,
        "xyz.penpencil.physicswala" to BuiltInCategories.EDUCATION, // PhysicsWallah
        "com.byjus.thelearningapp" to BuiltInCategories.EDUCATION,
        "org.khanacademy.android" to BuiltInCategories.EDUCATION,
        "org.coursera.android" to BuiltInCategories.EDUCATION,
        "com.udemy.android" to BuiltInCategories.EDUCATION,
        "com.quizlet.quizletandroid" to BuiltInCategories.EDUCATION,

        // Tools
        "com.local.batterymonitor" to BuiltInCategories.TOOLS,
        "com.sec.android.app.popupcalculator" to BuiltInCategories.TOOLS,
        "com.google.android.calculator" to BuiltInCategories.TOOLS,
        "com.sec.android.app.clockpackage" to BuiltInCategories.TOOLS,
        "com.google.android.deskclock" to BuiltInCategories.TOOLS,
        "com.sec.android.app.myfiles" to BuiltInCategories.TOOLS,
        "com.google.android.apps.nbu.files" to BuiltInCategories.TOOLS,
        "com.google.android.apps.adm" to BuiltInCategories.TOOLS, // Find My Device
        "com.google.android.apps.authenticator2" to BuiltInCategories.TOOLS,
        "com.adobe.scan.android" to BuiltInCategories.TOOLS,
        "com.intsig.camscanner" to BuiltInCategories.TOOLS,

        // Productive
        "com.google.android.gm" to BuiltInCategories.PRODUCTIVE,
        "com.microsoft.office.outlook" to BuiltInCategories.PRODUCTIVE,
        "com.google.android.calendar" to BuiltInCategories.PRODUCTIVE,
        "com.samsung.android.calendar" to BuiltInCategories.PRODUCTIVE,
        "com.google.android.keep" to BuiltInCategories.PRODUCTIVE,
        "com.samsung.android.app.notes" to BuiltInCategories.PRODUCTIVE,
        "com.google.android.apps.docs" to BuiltInCategories.PRODUCTIVE,
        "com.google.android.apps.docs.editors.docs" to BuiltInCategories.PRODUCTIVE,
        "com.google.android.apps.docs.editors.sheets" to BuiltInCategories.PRODUCTIVE,
        "notion.id" to BuiltInCategories.PRODUCTIVE,
        "com.sec.android.app.shealth" to BuiltInCategories.PRODUCTIVE
    )

    /** Set of user-facing preinstalled apps that should ALWAYS be treated as normal apps, never buried in System. */
    val USER_FACING_PREINSTALLED: Set<String> = EXACT_PACKAGES.keys + setOf(
        "com.samsung.android.app.contacts",
        "com.google.android.contacts",
        "com.sec.android.app.voicenote",
        "com.sec.android.daemonapp"
    )

    fun lookup(packageName: String, label: String): String? {
        EXACT_PACKAGES[packageName]?.let { return it }

        val p = packageName.lowercase()
        val l = label.lowercase()
        return when {
            p.contains("gpay") || p.contains("paytm") || p.contains("phonepe") ||
                p.contains("paisa") || p.contains("upi") || p.contains("cred") ||
                p.contains("zerodha") || p.contains("groww") || p.contains("upstox") ||
                p.contains("hdfc") || p.contains("icici") || p.contains("sbi") ||
                p.contains("kotak") || p.contains("axis") || p.contains("bank") ||
                p.contains("wallet") || p.contains("spay") -> BuiltInCategories.FINANCE

            p.contains("amazon") && p.contains("shop") || p.contains("flipkart") ||
                p.contains("myntra") || p.contains("ajio") || p.contains("meesho") ||
                p.contains("nykaa") || p.contains("blinkit") || p.contains("zepto") ||
                p.contains("swiggy") || p.contains("zomato") || p.contains("bigbasket") ||
                p.contains("jiomart") -> BuiltInCategories.SHOPPING

            p.contains("uber") || p.contains("olacab") || p.contains("rapido") ||
                p.contains("irctc") || p.contains("makemytrip") || p.contains("goibibo") ||
                p.contains("redbus") || p.contains("ixigo") || p.contains("maps") ||
                p.contains("waze") -> BuiltInCategories.TRAVEL_MAPS

            p.contains("camera") || p.contains("gallery") || p.contains("photos") ||
                p.contains("snapseed") || p.contains("lightroom") || p.contains("capcut") ||
                p.contains("inshot") -> BuiltInCategories.CAMERA_PHOTOS

            p.contains("duolingo") || p.contains("unacademy") || p.contains("byju") ||
                p.contains("physicswala") || p.contains("coursera") || p.contains("udemy") ||
                p.contains("khanacademy") -> BuiltInCategories.EDUCATION

            p.contains("instagram") || p.contains("facebook") || p.contains("twitter") ||
                p.contains("reddit") || p.contains("snapchat") || p.contains("tiktok") ||
                p.contains("linkedin") || p.contains("pinterest") || p.contains("sharechat") ||
                p.contains("threads") -> BuiltInCategories.SOCIAL_MEDIA

            p.contains("whatsapp") || p.contains("telegram") || p.contains("signal") ||
                p.contains("discord") || p.contains("slack") || p.contains("viber") -> BuiltInCategories.MESSAGING

            p.contains("browser") || p.contains("chrome") || p.contains("firefox") ||
                p.contains("brave") || p.contains("opera") || p.contains("duckduckgo") ||
                l.contains("browser") -> BuiltInCategories.BROWSING

            p.contains("youtube") || p.contains("netflix") || p.contains("hotstar") ||
                p.contains("jiocinema") || p.contains("spotify") || p.contains("sonyliv") ||
                p.contains("zee5") || p.contains("primevideo") || p.contains("vlc") ||
                p.contains("jiosaavn") || p.contains("wynk") -> BuiltInCategories.ENTERTAINMENT

            p.contains("calculator") || p.contains("clock") || p.contains("myfiles") ||
                p.contains("file.explorer") || p.contains("scanner") || p.contains("batterymonitor") ||
                p.contains("authenticator") || p.contains("findmy") -> BuiltInCategories.TOOLS

            p.contains("docs") || p.contains("sheets") || p.contains("slides") ||
                p.contains("notion") || p.contains("notes") || p.contains("calendar") ||
                p.contains("gmail") || p.contains("outlook") || p.contains("keep") ||
                p.contains("drive") || p.contains("pdf") || p.contains("acrobat") ||
                p.contains("health") || p.contains("fitness") -> BuiltInCategories.PRODUCTIVE

            else -> null
        }
    }
}
