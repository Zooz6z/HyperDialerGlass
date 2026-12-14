package com.zeyad.hyperdialerglass

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.telecom.TelecomManager
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference

/**
 * HyperDialer Liquid Glass v3.0 — Bootloop-Safe LSPosed Module for HyperOS 4.
 *
 * Fixes from v2.0 screenshots:
 * 1. Full iPhone-sized 76dp circular keypad keys (no more small buttons!).
 * 2. Removed ghost circle on avatar_layer in InCallUI.
 * 3. Styled ONLY the inner icon circle inside CallButton (zero double-ring ghosting!).
 * 4. Applies user's Custom Call Poster (Per-Contact or Global) + Blur + Font Style/Size from SettingsActivity.
 * 5. Full Light Mode & Dark Mode Liquid Glass calibration + tactile haptics.
 */
class MainHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "[HyperDialerGlass]"
        private const val PKG_CONTACTS = "com.android.contacts"
        private const val PKG_INCALLUI = "com.android.incallui"

        private const val CLASS_DIALPAD_BUTTON = "com.android.contacts.dialpad.DialpadImageButton"
        private const val CLASS_INCALL_BUTTON = "com.android.incallui.callbutton.CallButton"
        private const val CLASS_ABSTRACT_INCALL_BUTTON = "com.android.incallui.view.AbstractInCallButton"
        private const val CLASS_ANSWER_PRESENTER = "com.android.incallui.AnswerPresenter"

        private const val TAG_GLASS_APPLIED = 0x5A474C53
        private const val TAG_GLASS_ANIM = 0x5A474C41
        private const val TAG_SLIDER_VIEW = 0x5A474C52
        private const val TAG_POSTER_VIEW = 0x5A474C50
        private const val TAG_FONT_APPLIED = 0x5A474C46

        private val DIALPAD_KEY_IDS = setOf(
            "one", "two", "three",
            "four", "five", "six",
            "seven", "eight", "nine",
            "star", "zero", "pound"
        )

        private val CALL_BUTTON_IDS = setOf(
            "single_call_button",
            "call_sim1",
            "call_sim2"
        )

        private val COMPACT_GLASS_IDS = setOf(
            "menu_dialpad",
            "close_dialpad"
        )

        private val INCALL_END_IDS = setOf(
            "call_hangup",
            "call_oval_hyper_end_call_view",
            "call_oval_hyper_reject_call_view"
        )

        private val INCALL_ANSWER_CONTAINERS = setOf(
            "answer_layout",
            "answer_panel",
            "answer_oper_layout",
            "answer_button_container"
        )

        private var latestAnswerPresenter: WeakReference<Any>? = null
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        when (lpparam.packageName) {
            PKG_CONTACTS -> {
                XposedBridge.log("$TAG v3.0 loaded in $PKG_CONTACTS")
                hookContactsDialer()
            }
            PKG_INCALLUI -> {
                XposedBridge.log("$TAG v3.0 loaded in $PKG_INCALLUI")
                hookInCallUi(lpparam.classLoader)
            }
            else -> return
        }
    }

    // =========================================================================
    // PART 1: com.android.contacts (Full iPhone-size Liquid Glass Keypad + iOS Fonts)
    // =========================================================================
    private fun hookContactsDialer() {
        runCatching {
            XposedHelpers.findAndHookMethod(
                View::class.java,
                "onAttachedToWindow",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val view = param.thisObject as? View ?: return
                            styleContactsView(view, HookConfigReader.read())
                        }
                    }
                }
            )
        }

        runCatching {
            XposedHelpers.findAndHookMethod(
                View::class.java,
                "setBackgroundDrawable",
                Drawable::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val view = param.thisObject as? View ?: return
                        val incoming = param.args[0]
                        val cls = view.javaClass.name
                        val idName = resolveIdName(view)
                        val cfg = HookConfigReader.read()

                        when {
                            cls == CLASS_DIALPAD_BUTTON || idName in DIALPAD_KEY_IDS -> {
                                if (incoming !is LiquidGlassKeyDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassKeyDrawable)
                                        ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, frostLevel = cfg.frostLevel)
                                }
                            }
                            idName == "dialer_background_view" -> {
                                if (incoming !is LiquidGlassPanelDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassPanelDrawable)
                                        ?: LiquidGlassPanelDrawable(view.resources, frostLevel = cfg.frostLevel)
                                }
                            }
                            idName in CALL_BUTTON_IDS -> {
                                if (incoming !is LiquidGlassAccentDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassAccentDrawable)
                                        ?: LiquidGlassAccentDrawable(view.resources, isRed = false)
                                }
                            }
                        }
                    }
                }
            )
        }

        runCatching {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val decor = (param.thisObject as? Activity)?.window?.decorView ?: return
                            val cfg = HookConfigReader.read()
                            decor.post { walkTree(decor) { styleContactsView(it, cfg) } }
                            decor.postDelayed({ walkTree(decor) { styleContactsView(it, cfg) } }, 320L)
                        }
                    }
                }
            )
        }
    }

    private fun styleContactsView(view: View, cfg: RuntimeGlassConfig) {
        val cls = view.javaClass.name
        val idName = resolveIdName(view)

        when {
            // Full iPhone-sized circular keypad button (bump height to 76dp!)
            cls == CLASS_DIALPAD_BUTTON || idName in DIALPAD_KEY_IDS -> {
                val targetHeightPx = GlassTheme.dp(view.resources, 76f).toInt()
                val lp = view.layoutParams
                if (lp != null && lp.height > 0 && lp.height < targetHeightPx) {
                    lp.height = targetHeightPx
                    view.layoutParams = lp
                }
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, frostLevel = cfg.frostLevel).also {
                        view.background = it
                    }
                view.foreground = null
                view.outlineProvider = null
                attachSpringPress(view, 0.89f, cfg.hapticsEnabled) { drawable.pressProgress = it }
            }

            idName == "dialer_background_view" -> {
                val lp = view.layoutParams
                if (lp != null && lp.height > 0) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                    view.layoutParams = lp
                }
                if (view.background !is LiquidGlassPanelDrawable) {
                    view.background = LiquidGlassPanelDrawable(view.resources, frostLevel = cfg.frostLevel)
                }
                view.foreground = null
            }

            idName == "dialpad_keys_container" || idName == "dialpad_container" || idName == "dialer_pad" -> {
                view.setBackgroundColor(Color.TRANSPARENT)
                if (view is ViewGroup) {
                    view.clipChildren = false
                    view.clipToPadding = false
                }
                val lp = view.layoutParams
                if (idName == "dialpad_keys_container" && lp != null && lp.height > 0) {
                    val needed = GlassTheme.dp(view.resources, 316f).toInt()
                    if (lp.height < needed) {
                        lp.height = needed
                        view.layoutParams = lp
                    }
                }
            }

            idName in CALL_BUTTON_IDS -> {
                val drawable = (view.background as? LiquidGlassAccentDrawable)
                    ?: LiquidGlassAccentDrawable(view.resources, isRed = false).also { view.background = it }
                view.foreground = null
                attachSpringPress(view, 0.93f, cfg.hapticsEnabled) { drawable.pressProgress = it }
            }

            idName in COMPACT_GLASS_IDS -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, frostLevel = cfg.frostLevel).also {
                        view.background = it
                    }
                attachSpringPress(view, 0.91f, cfg.hapticsEnabled) { drawable.pressProgress = it }
            }

            // Apply custom iOS-style font & scale to Contacts / Recents names
            view is TextView && (idName == "name" || idName == "cliv_name_textview" || idName == "title" || idName == "primary_text") -> {
                applyCustomFont(view, cfg)
            }
        }
    }

    // =========================================================================
    // PART 2: com.android.incallui (Clean Single-Ring Glass Buttons + Posters + Slide to Answer)
    // =========================================================================
    private fun hookInCallUi(classLoader: ClassLoader) {
        runCatching {
            val presenterClass = XposedHelpers.findClass(CLASS_ANSWER_PRESENTER, classLoader)
            XposedBridge.hookAllConstructors(
                presenterClass,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        latestAnswerPresenter = WeakReference(param.thisObject)
                    }
                }
            )
        }

        runCatching {
            XposedHelpers.findAndHookMethod(
                View::class.java,
                "onAttachedToWindow",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val view = param.thisObject as? View ?: return
                            styleInCallView(view, HookConfigReader.read())
                        }
                    }
                }
            )
        }

        runCatching {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val activity = param.thisObject as? Activity ?: return
                            val decor = activity.window?.decorView as? ViewGroup ?: return
                            val cfg = HookConfigReader.read()
                            decor.post {
                                applyCallPosterBackground(decor, cfg)
                                walkTree(decor) { styleInCallView(it, cfg) }
                            }
                            decor.postDelayed({
                                applyCallPosterBackground(decor, cfg)
                                walkTree(decor) { styleInCallView(it, cfg) }
                            }, 450L)
                        }
                    }
                }
            )
        }
    }

    private fun applyCallPosterBackground(decor: ViewGroup, cfg: RuntimeGlassConfig) {
        // Detect caller name/number on screen so Per-Contact Poster matches automatically!
        val callerText = findCallerNameText(decor)
        val bitmap = HookConfigReader.loadPosterBitmap(callerText) ?: return

        val existing = decor.findViewWithTag<ImageView>(TAG_POSTER_VIEW)
        val posterView = existing ?: ImageView(decor.context).apply {
            tag = TAG_POSTER_VIEW
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            decor.addView(this, 0)
        }

        posterView.setImageDrawable(BitmapDrawable(decor.resources, bitmap))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            posterView.setRenderEffect(
                if (cfg.posterBlur) RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP) else null
            )
        }
    }

    private fun findCallerNameText(root: View): String? {
        if (root is TextView) {
            val idName = resolveIdName(root).orEmpty()
            val txt = root.text?.toString()?.trim().orEmpty()
            if (txt.isNotEmpty() && (idName.contains("name") || idName.contains("phoneNumber") || idName.contains("caller"))) {
                return txt
            }
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findCallerNameText(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun styleInCallView(view: View, cfg: RuntimeGlassConfig) {
        val cls = view.javaClass.name
        val superCls = view.javaClass.superclass?.name.orEmpty()
        val idName = resolveIdName(view)

        when {
            // 1. Incoming Call Slide to Answer (controlled by Settings toggle)
            cfg.slideToAnswer && (idName == "answer_layout" || idName == "answer_oper_layout") -> {
                if (view is ViewGroup) {
                    injectSlideToAnswerOverlay(view, cfg.hapticsEnabled)
                }
            }

            // 2. End Call button -> Single crisp Crimson Liquid Glass circle
            idName in INCALL_END_IDS -> {
                val drawable = (view.background as? LiquidGlassAccentDrawable)
                    ?: LiquidGlassAccentDrawable(view.resources, isRed = true).also { view.background = it }
                view.foreground = null
                attachSpringPress(view, 0.90f, cfg.hapticsEnabled) { drawable.pressProgress = it }
            }

            // 3. Active Call Buttons (FIX: target ONLY inner icon view so there is ZERO double-ring ghosting!)
            cls == CLASS_INCALL_BUTTON || superCls == CLASS_ABSTRACT_INCALL_BUTTON -> {
                // Keep outer container completely transparent!
                view.setBackgroundColor(Color.TRANSPARENT)
                view.foreground = null

                val iconTarget = findInnerIconCircle(view)
                if (iconTarget != null) {
                    val drawable = (iconTarget.background as? LiquidGlassKeyDrawable)
                        ?: LiquidGlassKeyDrawable(
                            iconTarget.resources,
                            forceCircle = true,
                            forceDarkGlass = true,
                            frostLevel = cfg.frostLevel
                        ).also { iconTarget.background = it }
                    drawable.isToggledActive = view.isSelected || view.isActivated || iconTarget.isSelected
                    iconTarget.foreground = null
                    attachSpringPress(view, 0.91f, cfg.hapticsEnabled) { drawable.pressProgress = it }
                }
            }

            idName == "btn_speaker_bg" || idName == "audioButton" -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, forceDarkGlass = true, frostLevel = cfg.frostLevel).also {
                        view.background = it
                    }
                drawable.isToggledActive = view.isSelected || view.isActivated
                attachSpringPress(view, 0.91f, cfg.hapticsEnabled) { drawable.pressProgress = it }
            }

            // 4. Caller Name Typography in Call Screen
            view is TextView && idName != null && (idName.contains("name") || idName == "call_card_state_info") -> {
                applyCustomFont(view, cfg)
            }

            // 5. In-Call DTMF Keypad digits
            idName in DIALPAD_KEY_IDS -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, forceDarkGlass = true, frostLevel = cfg.frostLevel).also {
                        view.background = it
                    }
                attachSpringPress(view, 0.90f, cfg.hapticsEnabled) { drawable.pressProgress = it }
            }
        }
    }

    /**
     * Finds the actual circular icon child inside a CallButton ViewGroup (never the TextView label!).
     */
    private fun findInnerIconCircle(view: View): View? {
        if (view !is ViewGroup) return view
        for (i in 0 until view.childCount) {
            val child = view.getChildAt(i)
            if (child is ImageView) return child
            if (child is ViewGroup) {
                val nested = findInnerIconCircle(child)
                if (nested is ImageView) return nested
            }
        }
        return null
    }

    private fun injectSlideToAnswerOverlay(answerContainer: ViewGroup, hapticsEnabled: Boolean) {
        if (answerContainer.getTag(TAG_SLIDER_VIEW) != null) return

        val stockAnswer = findViewByIdName(answerContainer, setOf("answer_call", "call_oval_hyper_answer_call_view", "answer"))
        val stockReject = findViewByIdName(answerContainer, setOf("call_oval_hyper_reject_call_view", "decline", "reject"))

        for (i in 0 until answerContainer.childCount) {
            val child = answerContainer.getChildAt(i)
            val cid = resolveIdName(child)
            if (cid in INCALL_ANSWER_CONTAINERS || cid == "answer_call" || cid == "call_oval_hyper_answer_call_view" || cid == "call_oval_hyper_reject_call_view") {
                child.alpha = 0f
                child.isClickable = false
            }
        }

        val slider = LiquidGlassSlideToAnswerView(
            context = answerContainer.context,
            hapticsEnabled = hapticsEnabled,
            onSlideAnswer = { performSafeAnswer(answerContainer.context, stockAnswer) },
            onDeclineClick = { performSafeDecline(answerContainer.context, stockReject) }
        )

        val density = answerContainer.resources.displayMetrics.density
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (156 * density).toInt()
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = (22 * density).toInt()
        }

        runCatching {
            answerContainer.addView(slider, lp)
            answerContainer.setTag(TAG_SLIDER_VIEW, slider)
        }
    }

    @SuppressLint("MissingPermission")
    private fun performSafeAnswer(context: Context, fallbackAnswerView: View?) {
        val answeredViaTelecom = runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            if (tm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                tm.acceptRingingCall()
                true
            } else false
        }.getOrDefault(false)
        if (answeredViaTelecom) return

        val presenter = latestAnswerPresenter?.get()
        if (presenter != null) {
            val ok = runCatching {
                XposedHelpers.callMethod(presenter, "onAnswer", 0, context)
                true
            }.getOrDefault(false)
            if (ok) return
        }
        runCatching { fallbackAnswerView?.performClick() }
    }

    @SuppressLint("MissingPermission")
    private fun performSafeDecline(context: Context, fallbackRejectView: View?) {
        val declinedViaTelecom = runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            if (tm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                tm.endCall()
            } else false
        }.getOrDefault(false)
        if (declinedViaTelecom) return

        val presenter = latestAnswerPresenter?.get()
        if (presenter != null) {
            val ok = runCatching {
                XposedHelpers.callMethod(presenter, "onDecline", context)
                true
            }.getOrDefault(false)
            if (ok) return
        }
        runCatching { fallbackRejectView?.performClick() }
    }

    private fun applyCustomFont(tv: TextView, cfg: RuntimeGlassConfig) {
        tv.typeface = cfg.resolveTypeface()
        if (tv.getTag(TAG_FONT_APPLIED) != true) {
            tv.setTag(TAG_FONT_APPLIED, true)
            val basePx = tv.textSize
            if (cfg.fontScaleMultiplier != 1.0f && basePx > 0f) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, basePx * cfg.fontScaleMultiplier)
            }
        }
    }

    private fun walkTree(view: View, action: (View) -> Unit) {
        action(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                walkTree(view.getChildAt(i), action)
            }
        }
    }

    private fun findViewByIdName(root: View, names: Set<String>): View? {
        if (resolveIdName(root) in names) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findViewByIdName(root.getChildAt(i), names)
                if (found != null) return found
            }
        }
        return null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSpringPress(
        view: View,
        pressedScale: Float,
        hapticsEnabled: Boolean,
        onProgress: (Float) -> Unit
    ) {
        if (view.getTag(TAG_GLASS_APPLIED) == true) return
        view.setTag(TAG_GLASS_APPLIED, true)

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (hapticsEnabled) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    animatePress(v, true, pressedScale, onProgress)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animatePress(v, false, pressedScale, onProgress)
                }
            }
            false
        }
    }

    private fun animatePress(
        view: View,
        pressed: Boolean,
        pressedScale: Float,
        onProgress: (Float) -> Unit
    ) {
        (view.getTag(TAG_GLASS_ANIM) as? ValueAnimator)?.cancel()

        val targetScale = if (pressed) pressedScale else 1.0f
        view.animate().cancel()
        view.animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
            .setDuration(if (pressed) 70L else 210L)
            .setInterpolator(if (pressed) DecelerateInterpolator() else OvershootInterpolator(1.65f))
            .start()

        val glowAnim = ValueAnimator.ofFloat(if (pressed) 0f else 1f, if (pressed) 1f else 0f).apply {
            duration = if (pressed) 70L else 220L
            addUpdateListener { anim -> onProgress(anim.animatedValue as Float) }
        }
        view.setTag(TAG_GLASS_ANIM, glowAnim)
        glowAnim.start()
    }

    private fun resolveIdName(view: View): String? {
        val id = view.id
        if (id == View.NO_ID) return null
        return runCatching { view.resources.getResourceEntryName(id) }.getOrNull()
    }
}
