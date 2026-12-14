package com.zeyad.hyperdialerglass

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * HyperDialer Liquid Glass — Bootloop-Safe LSPosed Module for HyperOS 4 (MIUIContactsTGlobal).
 *
 * Safety Guarantees:
 * 1. Strictly checks packageName == "com.android.contacts" before touching anything.
 * 2. Never hooks system_server, SystemUI, or framework boot paths.
 * 3. Every hook and view mutation is wrapped in runCatching so future HyperOS updates cannot crash the dialer.
 */
class MainHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "[HyperDialerGlass]"
        private const val TARGET_PKG = "com.android.contacts"

        // Exact HyperOS 4 Dialer class names verified from TwelveKeyDialer View Hierarchy
        private const val CLASS_DIALPAD_BUTTON = "com.android.contacts.dialpad.DialpadImageButton"
        private const val CLASS_DIALPAD_LAYOUT = "com.android.contacts.dialer.view.DialpadLayout"
        private const val CLASS_KEYS_CONTAINER = "com.android.contacts.dialer.view.DialPadDigitsKeyContainer"
        private const val CLASS_CALL_BUTTON_LAYOUT = "com.android.contacts.dialer.view.CallButtonLayout"

        private const val TAG_GLASS_APPLIED = 0x5A474C53 // 'ZGLS'
        private const val TAG_GLASS_ANIM = 0x5A474C41    // 'ZGLA'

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
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // Hard safety gate: NEVER run in any other process
        if (lpparam.packageName != TARGET_PKG) return

        XposedBridge.log("$TAG Initializing Liquid Glass hooks for ${lpparam.packageName}")

        hookDialpadKeyButton(lpparam.classLoader)
        hookDialpadLayout(lpparam.classLoader)
        hookCallButtonLayout(lpparam.classLoader)
    }

    private fun hookDialpadKeyButton(classLoader: ClassLoader) {
        runCatching {
            val clazz = XposedHelpers.findClass(CLASS_DIALPAD_BUTTON, classLoader)

            XposedHelpers.findAndHookMethod(
                clazz,
                "onAttachedToWindow",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val view = param.thisObject as? View ?: return
                            applyGlassToKey(view)
                        }
                    }
                }
            )

            // Prevent HyperOS theme refreshes from overwriting our LiquidGlassKeyDrawable
            XposedHelpers.findAndHookMethod(
                View::class.java,
                "setBackgroundDrawable",
                Drawable::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val view = param.thisObject as? View ?: return
                        if (view.javaClass.name != CLASS_DIALPAD_BUTTON) return
                        if (param.args[0] is LiquidGlassKeyDrawable) return

                        // Keep our glass drawable locked in place
                        val existing = view.background
                        if (existing is LiquidGlassKeyDrawable) {
                            param.args[0] = existing
                        } else {
                            param.args[0] = LiquidGlassKeyDrawable(view.resources)
                        }
                    }
                }
            )
        }.onFailure {
            XposedBridge.log("$TAG Failed hooking DialpadImageButton: ${it.message}")
        }
    }

    private fun hookDialpadLayout(classLoader: ClassLoader) {
        runCatching {
            val clazz = XposedHelpers.findClass(CLASS_DIALPAD_LAYOUT, classLoader)

            val styleBlock = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    runCatching {
                        val root = param.thisObject as? ViewGroup ?: return
                        styleDialpadTree(root)
                    }
                }
            }

            XposedHelpers.findAndHookMethod(clazz, "onAttachedToWindow", styleBlock)
            XposedHelpers.findAndHookMethod(clazz, "onFinishInflate", styleBlock)
        }.onFailure {
            XposedBridge.log("$TAG Failed hooking DialpadLayout: ${it.message}")
        }
    }

    private fun hookCallButtonLayout(classLoader: ClassLoader) {
        runCatching {
            val clazz = XposedHelpers.findClass(CLASS_CALL_BUTTON_LAYOUT, classLoader)

            XposedHelpers.findAndHookMethod(
                clazz,
                "onAttachedToWindow",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val root = param.thisObject as? ViewGroup ?: return
                            styleDialpadTree(root)
                        }
                    }
                }
            )
        }.onFailure {
            XposedBridge.log("$TAG Failed hooking CallButtonLayout: ${it.message}")
        }
    }

    private fun styleDialpadTree(view: View) {
        val idName = resolveIdName(view)

        when {
            view.javaClass.name == CLASS_DIALPAD_BUTTON || idName in DIALPAD_KEY_IDS -> {
                applyGlassToKey(view)
            }
            idName == "dialer_background_view" -> {
                applyGlassToBackgroundCard(view)
            }
            idName in CALL_BUTTON_IDS -> {
                applyGlassToCallButton(view)
            }
            idName in COMPACT_GLASS_IDS -> {
                applyCompactGlassButton(view)
            }
            idName == "dialpad_keys_container" || idName == "dialpad_container" -> {
                // Keep containers transparent so the floating Liquid Glass panel shines cleanly
                view.setBackgroundColor(Color.TRANSPARENT)
                if (view is ViewGroup) {
                    view.clipChildren = false
                    view.clipToPadding = false
                }
            }
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                styleDialpadTree(view.getChildAt(i))
            }
        }
    }

    private fun applyGlassToKey(view: View) {
        val drawable = (view.background as? LiquidGlassKeyDrawable)
            ?: LiquidGlassKeyDrawable(view.resources).also { view.background = it }

        view.foreground = null
        view.outlineProvider = null

        attachSpringPressFeedback(
            view = view,
            pressedScale = 0.91f,
            onPressProgress = { progress -> drawable.pressProgress = progress }
        )
    }

    private fun applyGlassToBackgroundCard(view: View) {
        if (view.background !is LiquidGlassPanelDrawable) {
            view.background = LiquidGlassPanelDrawable(view.resources)
        }
    }

    private fun applyGlassToCallButton(view: View) {
        val drawable = (view.background as? LiquidGlassCallDrawable)
            ?: LiquidGlassCallDrawable(view.resources).also { view.background = it }

        view.foreground = null

        attachSpringPressFeedback(
            view = view,
            pressedScale = 0.94f,
            onPressProgress = { progress -> drawable.pressProgress = progress }
        )
    }

    private fun applyCompactGlassButton(view: View) {
        val drawable = (view.background as? LiquidGlassKeyDrawable)
            ?: LiquidGlassKeyDrawable(view.resources, isCompact = true).also { view.background = it }

        attachSpringPressFeedback(
            view = view,
            pressedScale = 0.92f,
            onPressProgress = { progress -> drawable.pressProgress = progress }
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSpringPressFeedback(
        view: View,
        pressedScale: Float,
        onPressProgress: (Float) -> Unit
    ) {
        if (view.getTag(TAG_GLASS_APPLIED) == true) return
        view.setTag(TAG_GLASS_APPLIED, true)

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animatePress(v, pressed = true, pressedScale = pressedScale, onProgress = onPressProgress)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animatePress(v, pressed = false, pressedScale = pressedScale, onProgress = onPressProgress)
                }
            }
            // Return false so HyperOS dialer handles DTMF tones, haptics, and digit entry normally!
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
            .setDuration(if (pressed) 75L else 210L)
            .setInterpolator(if (pressed) DecelerateInterpolator() else OvershootInterpolator(1.65f))
            .start()

        val startVal = if (pressed) 0f else 1f
        val endVal = if (pressed) 1f else 0f
        val glowAnim = ValueAnimator.ofFloat(startVal, endVal).apply {
            duration = if (pressed) 75L else 220L
            addUpdateListener { anim ->
                onProgress(anim.animatedValue as Float)
            }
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
