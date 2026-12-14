package com.zeyad.hyperdialerglass

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference

/**
 * HyperDialer Liquid Glass v2.0 — Bootloop-Safe LSPosed Module for HyperOS 4.
 *
 * Scoped strictly to:
 * 1. com.android.contacts  (MIUIContactsTGlobal v18.30.xx — Circular iOS 26/27 Liquid Glass Keypad)
 * 2. com.android.incallui  (HyperOS 4 InCallUI v40.01.xx — Slide to Answer + Liquid Glass Active Call)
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
                XposedBridge.log("$TAG v2.0 loaded in $PKG_CONTACTS")
                hookContactsDialer()
            }
            PKG_INCALLUI -> {
                XposedBridge.log("$TAG v2.0 loaded in $PKG_INCALLUI")
                hookInCallUi(lpparam.classLoader)
            }
            else -> return
        }
    }

    // =========================================================================
    // PART 1: com.android.contacts (HyperOS 4 Dialpad — Circular Liquid Glass)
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
                            styleContactsView(view)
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

                        when {
                            cls == CLASS_DIALPAD_BUTTON || idName in DIALPAD_KEY_IDS -> {
                                if (incoming !is LiquidGlassKeyDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassKeyDrawable)
                                        ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true)
                                }
                            }
                            idName == "dialer_background_view" -> {
                                if (incoming !is LiquidGlassPanelDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassPanelDrawable)
                                        ?: LiquidGlassPanelDrawable(view.resources)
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
                            decor.post { walkTree(decor) { styleContactsView(it) } }
                            decor.postDelayed({ walkTree(decor) { styleContactsView(it) } }, 320L)
                        }
                    }
                }
            )
        }
    }

    private fun styleContactsView(view: View) {
        val cls = view.javaClass.name
        val idName = resolveIdName(view)

        when {
            cls == CLASS_DIALPAD_BUTTON || idName in DIALPAD_KEY_IDS -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true).also { view.background = it }
                view.foreground = null
                view.outlineProvider = null
                attachSpringPress(view, 0.89f) { drawable.pressProgress = it }
            }
            idName == "dialer_background_view" -> {
                if (view.background !is LiquidGlassPanelDrawable) {
                    view.background = LiquidGlassPanelDrawable(view.resources)
                }
                view.foreground = null
            }
            idName in CALL_BUTTON_IDS -> {
                val drawable = (view.background as? LiquidGlassAccentDrawable)
                    ?: LiquidGlassAccentDrawable(view.resources, isRed = false).also { view.background = it }
                view.foreground = null
                attachSpringPress(view, 0.93f) { drawable.pressProgress = it }
            }
            idName in COMPACT_GLASS_IDS -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true).also { view.background = it }
                attachSpringPress(view, 0.91f) { drawable.pressProgress = it }
            }
            idName == "dialpad_keys_container" || idName == "dialpad_container" || idName == "double_call_container" -> {
                view.setBackgroundColor(Color.TRANSPARENT)
                if (view is ViewGroup) {
                    view.clipChildren = false
                    view.clipToPadding = false
                }
            }
        }
    }

    // =========================================================================
    // PART 2: com.android.incallui (Slide to Answer + Liquid Glass Call Screen)
    // =========================================================================
    private fun hookInCallUi(classLoader: ClassLoader) {
        // Capture live AnswerPresenter instance whenever HyperOS initializes it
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
                            styleInCallView(view)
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
                            val decor = activity.window?.decorView ?: return
                            decor.post { walkTree(decor) { styleInCallView(it) } }
                            decor.postDelayed({ walkTree(decor) { styleInCallView(it) } }, 400L)
                        }
                    }
                }
            )
        }
    }

    private fun styleInCallView(view: View) {
        val cls = view.javaClass.name
        val superCls = view.javaClass.superclass?.name.orEmpty()
        val idName = resolveIdName(view)

        when {
            // 1. Incoming Call Container -> Inject iOS Liquid Glass Slide to Answer!
            idName == "answer_layout" || idName == "answer_oper_layout" -> {
                if (view is ViewGroup) {
                    injectSlideToAnswerOverlay(view)
                }
            }

            // 2. End Call / Hangup button -> Crimson Liquid Glass Circle
            idName in INCALL_END_IDS -> {
                val drawable = (view.background as? LiquidGlassAccentDrawable)
                    ?: LiquidGlassAccentDrawable(view.resources, isRed = true).also { view.background = it }
                view.foreground = null
                attachSpringPress(view, 0.90f) { drawable.pressProgress = it }
            }

            // 3. Active Call Buttons (Speaker, Mute, Hold, Keypad, Record, Add) -> Circular Liquid Glass
            cls == CLASS_INCALL_BUTTON ||
                superCls == CLASS_ABSTRACT_INCALL_BUTTON ||
                idName == "audioButton" ||
                idName == "btn_speaker" ||
                idName == "btn_speaker_bg" -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, forceDarkGlass = true).also {
                        view.background = it
                    }
                drawable.isToggledActive = view.isSelected || view.isActivated
                view.foreground = null
                attachSpringPress(view, 0.90f) { drawable.pressProgress = it }
            }

            // 4. Caller Avatar ring -> Luminous Liquid Glass halo
            idName == "call_avatar" || idName == "avatar_layer" -> {
                if (view.background !is LiquidGlassKeyDrawable) {
                    view.background = LiquidGlassKeyDrawable(view.resources, forceCircle = true, forceDarkGlass = true)
                }
            }

            // 5. In-call DTMF Keypad digits -> Circular Liquid Glass
            idName in DIALPAD_KEY_IDS -> {
                val drawable = (view.background as? LiquidGlassKeyDrawable)
                    ?: LiquidGlassKeyDrawable(view.resources, forceCircle = true, forceDarkGlass = true).also {
                        view.background = it
                    }
                attachSpringPress(view, 0.90f) { drawable.pressProgress = it }
            }
        }
    }

    private fun injectSlideToAnswerOverlay(answerContainer: ViewGroup) {
        if (answerContainer.getTag(TAG_SLIDER_VIEW) != null) return

        // Find stock answer/reject views as fallback click targets
        val stockAnswer = findViewByIdName(answerContainer, setOf("answer_call", "call_oval_hyper_answer_call_view", "answer"))
        val stockReject = findViewByIdName(answerContainer, setOf("call_oval_hyper_reject_call_view", "decline", "reject"))

        // Dim/hide the stock swipe buttons cleanly without breaking layout bounds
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
        // Path 1: Android TelecomManager.acceptRingingCall() (privileged inside com.android.incallui)
        val answeredViaTelecom = runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            if (tm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                tm.acceptRingingCall()
                true
            } else false
        }.getOrDefault(false)

        if (answeredViaTelecom) return

        // Path 2: Live HyperOS AnswerPresenter.onAnswer(0, context)
        val presenter = latestAnswerPresenter?.get()
        if (presenter != null) {
            val ok = runCatching {
                XposedHelpers.callMethod(presenter, "onAnswer", 0, context)
                true
            }.getOrDefault(false)
            if (ok) return
        }

        // Path 3: Stock answer view click fallback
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

    // =========================================================================
    // Shared Helpers
    // =========================================================================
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
        onProgress: (Float) -> Unit
    ) {
        if (view.getTag(TAG_GLASS_APPLIED) == true) return
        view.setTag(TAG_GLASS_APPLIED, true)

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> animatePress(v, true, pressedScale, onProgress)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animatePress(v, false, pressedScale, onProgress)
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
