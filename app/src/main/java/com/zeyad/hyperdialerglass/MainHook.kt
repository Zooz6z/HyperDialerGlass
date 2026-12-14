package com.zeyad.hyperdialerglass

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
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
 * HyperDialer Liquid Glass v1.1 — Bootloop-Safe LSPosed Module for HyperOS 4.
 *
 * v1.1 Fix:
 * Hooks base android.view.View.onAttachedToWindow and android.app.Activity.onResume
 * instead of subclass-declared methods (preventing NoSuchMethodError on inherited methods).
 */
class MainHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "[HyperDialerGlass]"
        private const val TARGET_PKG = "com.android.contacts"
        private const val CLASS_DIALPAD_BUTTON = "com.android.contacts.dialpad.DialpadImageButton"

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
        if (lpparam.packageName != TARGET_PKG) return

        XposedBridge.log("$TAG v1.1 loaded in ${lpparam.packageName}")

        hookViewAttach()
        hookViewSetBackground()
        hookActivityResume()
    }

    private fun hookViewAttach() {
        runCatching {
            XposedHelpers.findAndHookMethod(
                View::class.java,
                "onAttachedToWindow",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val view = param.thisObject as? View ?: return
                            maybeStyleSingleView(view)
                        }
                    }
                }
            )
        }.onFailure {
            XposedBridge.log("$TAG hookViewAttach error: ${it.message}")
        }
    }

    private fun hookViewSetBackground() {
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
                                        ?: LiquidGlassKeyDrawable(view.resources)
                                }
                            }
                            idName == "dialer_background_view" -> {
                                if (incoming !is LiquidGlassPanelDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassPanelDrawable)
                                        ?: LiquidGlassPanelDrawable(view.resources)
                                }
                            }
                            idName in CALL_BUTTON_IDS -> {
                                if (incoming !is LiquidGlassCallDrawable) {
                                    param.args[0] = (view.background as? LiquidGlassCallDrawable)
                                        ?: LiquidGlassCallDrawable(view.resources)
                                }
                            }
                        }
                    }
                }
            )
        }.onFailure {
            XposedBridge.log("$TAG hookViewSetBackground error: ${it.message}")
        }
    }

    private fun hookActivityResume() {
        runCatching {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            val activity = param.thisObject as? Activity ?: return
                            val decor = activity.window?.decorView ?: return
                            decor.post { styleTree(decor) }
                            decor.postDelayed({ styleTree(decor) }, 350L)
                        }
                    }
                }
            )
        }.onFailure {
            XposedBridge.log("$TAG hookActivityResume error: ${it.message}")
        }
    }

    private fun styleTree(view: View) {
        maybeStyleSingleView(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                styleTree(view.getChildAt(i))
            }
        }
    }

    private fun maybeStyleSingleView(view: View) {
        val cls = view.javaClass.name
        val idName = resolveIdName(view)

        when {
            cls == CLASS_DIALPAD_BUTTON || idName in DIALPAD_KEY_IDS -> {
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
            idName == "dialpad_keys_container" || idName == "dialpad_container" || idName == "double_call_container" -> {
                view.setBackgroundColor(Color.TRANSPARENT)
                if (view is ViewGroup) {
                    view.clipChildren = false
                    view.clipToPadding = false
                }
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
            pressedScale = 0.90f,
            onPressProgress = { progress -> drawable.pressProgress = progress }
        )
    }

    private fun applyGlassToBackgroundCard(view: View) {
        if (view.background !is LiquidGlassPanelDrawable) {
            view.background = LiquidGlassPanelDrawable(view.resources)
        }
        view.foreground = null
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

        val glowAnim = ValueAnimator.ofFloat(if (pressed) 0f else 1f, if (pressed) 1f else 0f).apply {
            duration = if (pressed) 75L else 220L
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
