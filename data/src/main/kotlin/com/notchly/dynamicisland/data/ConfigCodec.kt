package com.notchly.dynamicisland.data

import com.notchly.dynamicisland.core.*
import org.json.JSONArray
import org.json.JSONObject

/** Konversi Config ke JSON. Nilai yang hilang atau tidak dikenal memakai bawaan. */
internal object ConfigCodec {
    fun encode(c: Config): String = JSONObject().apply {
        put("v", 6);
        put("fitContent", c.fitContent); put("cameraGap", c.cameraGap); put("iconGap", c.iconGap)
        put("artColor", c.artColor); put("neon", c.neon); put("iconColor", c.iconColor); put("chargeIsland", c.chargeIsland)
        put("mediaIcon", c.mediaIcon.name); put("songRing", c.songRing); put("textMode", c.textMode.name)
        put("musicDecor", c.musicDecor.name); put("beatSync", c.beatSync); put("swipeDismiss", c.swipeDismiss)
        put("barVeil", c.barVeil)
        put("eventWidth", c.eventWidth); put("borderWidth", c.borderWidth); put("glow", c.glow); put("pressScale", c.pressScale); put("bubbleSize", c.bubbleSize); put("bubbleGap", c.bubbleGap); put("bubbleMax", c.bubbleMax); put("navOpacity", c.navOpacity); put("navBlur", c.navBlur); put("messageLines", c.messageLines); put("expandedPadding", c.expandedPadding); put("eqBarWidth", c.eqBarWidth); 
        put("longOnEvent", c.longOnEvent); put("circleIdle", c.circleIdle); put("compactTitle", c.compactTitle); put("glowPulse", c.glowPulse); put("bottomMode", c.bottomMode); put("separateCard", c.separateCard); put("showAppName", c.showAppName); put("showActions", c.showActions); put("eqPeaks", c.eqPeaks); put("compactColor", c.compactColor); put("textColor", c.textColor); 
        put("idleContent", c.idleContent.name); put("borderStyle", c.borderStyle.name); put("appTheme", c.appTheme.name); 
         put("enabled", c.enabled); put("onboarded", c.onboarded); put("theme", c.theme.name)
        put("custom", JSONObject().apply {
            put("bg", c.custom.background); put("text", c.custom.text); put("icon", c.custom.icon)
            put("border", c.custom.border); put("radius", c.custom.radius); put("shadow", c.custom.shadow)
            put("glow", c.custom.glow); put("glass", c.custom.glass)
        })
        put("cameraAlign", c.cameraAlign.name); put("offsetX", c.offsetX); put("offsetY", c.offsetY)
        put("topMargin", c.topMargin); put("width", c.width); put("height", c.height)
        put("expandedWidth", c.expandedWidth); put("cornerRadius", c.cornerRadius)
        put("paddingLeft", c.paddingLeft); put("paddingRight", c.paddingRight); put("cameraWidth", c.cameraWidth)
        put("scale", c.scale); put("opacity", c.opacity); put("shadow", c.shadow)
        put("iconSize", c.iconSize); put("fontSize", c.fontSize); put("speed", c.speed)
        put("stiffness", c.stiffness); put("fadeMillis", c.fadeMillis); put("expandStyle", c.expandStyle.name)
        put("collapseStyle", c.collapseStyle.name); put("transition", c.transition.name)
        put("autoHide", c.autoHide); put("autoExpand", c.autoExpand); put("touchSensitivity", c.touchSensitivity)
        put("longPressMillis", c.longPressMillis); put("expandedTimeout", c.expandedTimeout)
        put("notificationSeconds", c.notificationSeconds); put("notificationFilter", c.notificationFilter.name)
        put("lockHide", c.lockHideContent); put("shape", c.shape.name); put("faceStyle", c.faceStyle.name)
        put("glass", JSONObject().apply {
            val g = c.glass
            put("tint", g.tint.name); put("custom", g.customTint); put("opacity", g.opacity); put("blur", g.blur)
            put("reflection", g.reflection); put("highlight", g.highlight); put("edge", g.edge)
            put("refraction", g.refraction); put("shadow", g.shadow); put("gloss", g.gloss); put("speed", g.reflectSpeed)
        })
        put("events", JSONObject().apply {
            c.events.forEach { (f, s) ->
                put(f.name, JSONObject().put("anim", s.anim.name).put("millis", s.millis).put("banner", s.banner))
            }
        })
        put("hidePreview", c.hidePreview); put("showOnLockScreen", c.showOnLockScreen)
        put("hideLandscape", c.hideLandscape); put("haptics", c.haptics); put("split", c.split)
        put("expandedStyle", c.expandedStyle.name); put("accent", c.accent); put("expandedHeight", c.expandedHeight)
        put("expandedRadius", c.expandedRadius); put("expandedOpacity", c.expandedOpacity); put("flowLight", c.flowLight)
        put("eqStyle", c.eqStyle.name); put("eqBars", c.eqBars); put("eqSpeed", c.eqSpeed); put("eqRainbow", c.eqRainbow)
        put("multiStyle", c.multiStyle.name); put("colorful", c.colorful)
        put("waveform", c.waveform); put("rotateArtwork", c.rotateArtwork); put("startOnBoot", c.startOnBoot)
        put("batteryNormal", c.batteryNormal); put("batteryLow", c.batteryLow); put("batteryCritical", c.batteryCritical)
        put("gestures", JSONObject().apply { c.gestures.forEach { (g, a) -> put(g.name, a.name) } })
        put("disabled", JSONArray(c.disabledFeatures.map { it.name }))
        put("blocked", JSONArray(c.blockedApps.toList()))
        put("allowed", JSONArray(c.allowedOnly.toList()))
        put("hiddenIn", JSONArray(c.hiddenInApps.toList()))
        put("priority", JSONArray(c.priority.map { it.name }))
    }.toString()

    fun decode(text: String?): Config {
        val d = Config()
        if (text == null) return d
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return d
        fun int(k: String, v: Int) = o.optInt(k, v)
        fun bool(k: String, v: Boolean) = o.optBoolean(k, v)
        fun strings(k: String): List<String> =
            o.optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
        val custom = o.optJSONObject("custom")?.let {
            val p = d.custom
            Palette(
                it.optLong("bg", p.background), it.optLong("text", p.text), it.optLong("icon", p.icon),
                it.optLong("border", p.border), it.optInt("radius", p.radius), it.optInt("shadow", p.shadow),
                it.optBoolean("glow", p.glow), it.optBoolean("glass", p.glass),
            )
        } ?: d.custom
        val gestures = o.optJSONObject("gestures")?.let { g ->
            Gesture.entries.associateWith { named(g.optString(it.name), d.gesture(it)) }
        } ?: d.gestures
        // Pengaturan versi lama memakai animasi bawaan yang baru.
        val old = o.optInt("v", 1) < 2
        // Bentuk dan susunan bawaan berubah di versi 3.
        val before3 = o.optInt("v", 1) < 3
        val before4 = o.optInt("v", 1) < 4
        val before5 = o.optInt("v", 1) < 5
        return Config(
            eventWidth = int("eventWidth", d.eventWidth),
            borderWidth = int("borderWidth", d.borderWidth),
            glow = int("glow", d.glow),
            pressScale = int("pressScale", d.pressScale),
            bubbleSize = int("bubbleSize", d.bubbleSize),
            bubbleGap = int("bubbleGap", d.bubbleGap),
            bubbleMax = int("bubbleMax", d.bubbleMax),
            navOpacity = int("navOpacity", d.navOpacity),
            navBlur = int("navBlur", d.navBlur),
            messageLines = int("messageLines", d.messageLines),
            expandedPadding = int("expandedPadding", d.expandedPadding),
            eqBarWidth = int("eqBarWidth", d.eqBarWidth),
            longOnEvent = bool("longOnEvent", d.longOnEvent),
            circleIdle = bool("circleIdle", d.circleIdle),
            compactTitle = bool("compactTitle", d.compactTitle),
            glowPulse = bool("glowPulse", d.glowPulse),
            bottomMode = bool("bottomMode", d.bottomMode),
            separateCard = bool("separateCard", d.separateCard),
            showAppName = bool("showAppName", d.showAppName),
            showActions = bool("showActions", d.showActions),
            eqPeaks = bool("eqPeaks", d.eqPeaks),
            compactColor = o.optLong("compactColor", d.compactColor),
            textColor = o.optLong("textColor", d.textColor),
            idleContent = named(o.optString("idleContent"), d.idleContent),
            borderStyle = named(o.optString("borderStyle"), d.borderStyle),
            appTheme = named(o.optString("appTheme"), d.appTheme),
            expandedStyle = named(o.optString("expandedStyle"), d.expandedStyle),
            accent = o.optLong("accent", d.accent), expandedHeight = int("expandedHeight", d.expandedHeight),
            expandedRadius = int("expandedRadius", d.expandedRadius),
            expandedOpacity = int("expandedOpacity", d.expandedOpacity), flowLight = bool("flowLight", d.flowLight),
            eqStyle = if (before3) d.eqStyle else named(o.optString("eqStyle"), d.eqStyle), eqBars = int("eqBars", d.eqBars),
            eqSpeed = int("eqSpeed", d.eqSpeed), eqRainbow = if (before3) d.eqRainbow else bool("eqRainbow", d.eqRainbow),
            enabled = bool("enabled", d.enabled), onboarded = bool("onboarded", d.onboarded),
            theme = if (before4) d.theme else named(o.optString("theme"), d.theme), custom = custom,
            cameraAlign = named(o.optString("cameraAlign"), d.cameraAlign),
            offsetX = int("offsetX", d.offsetX), offsetY = int("offsetY", d.offsetY),
            topMargin = int("topMargin", d.topMargin), width = if (before3) d.width else int("width", d.width), height = if (before3) d.height else int("height", d.height),
            expandedWidth = int("expandedWidth", d.expandedWidth), cornerRadius = int("cornerRadius", d.cornerRadius),
            paddingLeft = int("paddingLeft", d.paddingLeft), paddingRight = int("paddingRight", d.paddingRight),
            cameraWidth = int("cameraWidth", d.cameraWidth), scale = int("scale", d.scale),
            opacity = int("opacity", d.opacity), shadow = int("shadow", d.shadow),
            iconSize = int("iconSize", d.iconSize), fontSize = int("fontSize", d.fontSize),
            speed = int("speed", d.speed), stiffness = if (old) d.stiffness else int("stiffness", d.stiffness),
            fadeMillis = if (old) d.fadeMillis else int("fadeMillis", d.fadeMillis),
            expandStyle = if (before4) d.expandStyle else named(o.optString("expandStyle"), d.expandStyle),
            collapseStyle = if (before4) d.collapseStyle else named(o.optString("collapseStyle"), d.collapseStyle),
            transition = if (old) d.transition else named(o.optString("transition"), d.transition),
            autoHide = bool("autoHide", d.autoHide), autoExpand = bool("autoExpand", d.autoExpand),
            touchSensitivity = int("touchSensitivity", d.touchSensitivity),
            longPressMillis = int("longPressMillis", d.longPressMillis),
            expandedTimeout = int("expandedTimeout", d.expandedTimeout),
            notificationSeconds = int("notificationSeconds", d.notificationSeconds),
            notificationFilter = named(o.optString("notificationFilter"), d.notificationFilter),
            hidePreview = bool("hidePreview", d.hidePreview), showOnLockScreen = if (before4) d.showOnLockScreen else bool("showOnLockScreen", d.showOnLockScreen),
            lockHideContent = bool("lockHide", d.lockHideContent),
            shape = named(o.optString("shape"), d.shape), faceStyle = named(o.optString("faceStyle"), d.faceStyle),
            glass = o.optJSONObject("glass")?.let { g ->
                val x = d.glass
                GlassSettings(
                    named(g.optString("tint"), x.tint), g.optLong("custom", x.customTint), g.optInt("opacity", x.opacity),
                    g.optInt("blur", x.blur), g.optInt("reflection", x.reflection), g.optInt("highlight", x.highlight),
                    g.optInt("edge", x.edge), g.optInt("refraction", x.refraction), g.optInt("shadow", x.shadow),
                    g.optInt("gloss", x.gloss), g.optInt("speed", x.reflectSpeed),
                )
            } ?: d.glass,
            events = o.optJSONObject("events")?.let { e ->
                Feature.entries.filter { e.has(it.name) }.associateWith { f ->
                    val j = e.getJSONObject(f.name)
                    val x = defaultEventStyle(f)
                    EventStyle(named(j.optString("anim"), x.anim), j.optInt("millis", x.millis), j.optBoolean("banner", x.banner))
                }
            } ?: d.events,
            hideLandscape = bool("hideLandscape", d.hideLandscape), haptics = bool("haptics", d.haptics),
            multiStyle = if (before3) d.multiStyle else named(o.optString("multiStyle"), d.multiStyle), colorful = bool("colorful", d.colorful),
            split = bool("split", d.split), waveform = bool("waveform", d.waveform),
            rotateArtwork = if (before5) d.rotateArtwork else bool("rotateArtwork", d.rotateArtwork),
            mediaIcon = named(o.optString("mediaIcon"), d.mediaIcon), songRing = bool("songRing", d.songRing),
            textMode = named(o.optString("textMode"), d.textMode),
            musicDecor = named(o.optString("musicDecor"), d.musicDecor), beatSync = bool("beatSync", d.beatSync),
            swipeDismiss = bool("swipeDismiss", d.swipeDismiss), barVeil = bool("barVeil", d.barVeil),
            fitContent = bool("fitContent", d.fitContent), cameraGap = o.optInt("cameraGap", d.cameraGap),
            iconGap = o.optInt("iconGap", d.iconGap), artColor = bool("artColor", d.artColor),
            neon = bool("neon", d.neon), iconColor = o.optLong("iconColor", d.iconColor),
            chargeIsland = bool("chargeIsland", d.chargeIsland), startOnBoot = bool("startOnBoot", d.startOnBoot),
            batteryNormal = o.optLong("batteryNormal", d.batteryNormal),
            batteryLow = o.optLong("batteryLow", d.batteryLow),
            batteryCritical = o.optLong("batteryCritical", d.batteryCritical),
            gestures = gestures,
            disabledFeatures = strings("disabled").mapNotNull { n -> Feature.entries.find { it.name == n } }.toSet(),
            blockedApps = strings("blocked").toSet(), allowedOnly = strings("allowed").toSet(),
            hiddenInApps = strings("hiddenIn").toSet(),
            priority = strings("priority").mapNotNull { n -> Kind.entries.find { it.name == n } }
                .let { saved ->
                    saved.toMutableList().apply {
                        Kind.entries.forEachIndexed { i, kind -> if (kind !in this) add(i.coerceAtMost(size), kind) }
                    }
                },
        )
    }

    private inline fun <reified T : Enum<T>> named(name: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
