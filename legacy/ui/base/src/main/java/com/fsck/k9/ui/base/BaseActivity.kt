package com.fsck.k9.ui.base

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.displayCutout
import androidx.core.view.WindowInsetsCompat.Type.ime
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.children
import androidx.core.view.updatePadding
import androidx.lifecycle.asLiveData
import com.fsck.k9.K9
import com.fsck.k9.controller.push.PushController
import com.wanderwildwood.tayori.TurnSideways
import com.wanderwildwood.tayori.TurnWithPhone
import java.util.Locale
import kotlin.math.max
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.manager.ThemeManager
import org.koin.android.ext.android.inject

abstract class BaseActivity(
    private val themeType: ThemeType,
) : AppCompatActivity() {
    constructor() : this(ThemeType.DEFAULT)

    private val pushController: PushController by inject()
    protected val themeManager: ThemeManager by inject()
    private val appLanguageManager: AppLanguageManager by inject()

    private var overrideLocaleOnLaunch: Locale? = null
    private var textScalePercentOnLaunch = K9.DEFAULT_TEXT_SCALE_PERCENT

    // The Kompakt never turns the screen by itself, so every full screen watches the phone and asks
    // (TurnWithPhone). Dialog-styled screens are left alone: a see-through window may not ask.
    private val turner by lazy { TurnWithPhone(this) }
    private val turnsWithPhone: Boolean
        get() = themeType == ThemeType.DEFAULT
    private val turnSwitchListener = TurnSideways.Listener { on -> turner.set(on) }

    override fun attachBaseContext(baseContext: Context) {
        overrideLocaleOnLaunch = appLanguageManager.getOverrideLocale()
        textScalePercentOnLaunch = shownTextScale(baseContext)

        val scaledContext = if (textScalePercentOnLaunch != K9.DEFAULT_TEXT_SCALE_PERCENT) {
            TextScaleContextWrapper(baseContext, textScalePercentOnLaunch / 100f)
        } else {
            baseContext
        }

        val newBaseContext = overrideLocaleOnLaunch?.let { locale ->
            LocaleContextWrapper(scaledContext, locale)
        } ?: scaledContext

        super.attachBaseContext(newBaseContext)
    }

    // KompaktOS (LineageOS) sets the text size for the whole phone; the size chosen here is kept, and not counted.
    private fun shownTextScale(context: Context): Int =
        if (context.packageManager.hasSystemFeature("org.lineageos.android")) {
            K9.DEFAULT_TEXT_SCALE_PERCENT
        } else {
            K9.textScalePercent
        }

    // A screen left open behind the one where the text size was changed picks up the new size on its way back.
    override fun onResume() {
        super.onResume()
        if (shownTextScale(this) != textScalePercentOnLaunch) {
            recreateCompat()
        }
        if (turnsWithPhone) {
            turner.set(TurnSideways.on(this))
            turner.resume()
            TurnSideways.listen(this, turnSwitchListener)
        }
    }

    override fun onPause() {
        if (turnsWithPhone) {
            TurnSideways.unlisten(this, turnSwitchListener)
            turner.pause()
        }
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        initializeTheme()
        initializePushController()

        enableEdgeToEdge()

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = themeManager.appTheme == Theme.LIGHT
        }

        super.onCreate(savedInstanceState)

        // Before anything is drawn, so a window built again after a turn comes up the way it was.
        if (turnsWithPhone) turner.set(TurnSideways.on(this))

        setLayoutDirection()
        listenForAppLanguageChanges()
    }

    // On Android 12+ the layout direction doesn't seem to be updated when recreating the activity. This is a problem
    // when switching from an LTR to an RTL language (or the other way around) using the language picker in the app.
    private fun setLayoutDirection() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.decorView.layoutDirection = resources.configuration.layoutDirection
        }
    }

    private fun listenForAppLanguageChanges() {
        appLanguageManager.overrideLocale.asLiveData().observe(this) { overrideLocale ->
            if (overrideLocale != overrideLocaleOnLaunch) {
                recreateCompat()
            }
        }
    }

    private fun initializeTheme() {
        val theme = when (themeType) {
            ThemeType.DEFAULT -> themeManager.appThemeResourceId
            ThemeType.DIALOG -> themeManager.translucentDialogThemeResourceId
        }
        setTheme(theme)
    }

    private fun initializePushController() {
        pushController.init()
    }

    /**
     * Sets the activity's content view to the specified layout resource and configures
     * the AppBarLayout and Toolbar for edge-to-edge display.
     *
     * It expects the layout to contain the following views with the specified IDs:
     * - A ViewGroup with ID `R.id.coordinator_layout` as the root layout.
     * - An AppBarLayout with ID `R.id.app_bar_layout` for the top app bar.
     * - A Toolbar with ID `R.id.toolbar` to be set as the support action bar.
     * - A ViewGroup with ID `R.id.content_container` to hold the main content of the activity or fragment.
     *
     * @param layoutResId The resource ID of the layout to be set as the content view.
     * @throws IllegalStateException if the required AppBarLayout or Toolbar is not found.
     */
    protected fun setLayout(@LayoutRes layoutResId: Int) {
        setContentView(layoutResId)

        val coordinatorLayout = findViewById<ViewGroup>(R.id.coordinator_layout)
            ?: error("TB layouts must provide a ViewGroup with id='coordinator_layout'.")
        val appBarLayout = findViewById<com.google.android.material.appbar.AppBarLayout>(R.id.app_bar_layout)
            ?: error("TB layouts must provide an AppBarLayout with id='app_bar_layout'.")
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
            ?: error("TB layouts must provide a Toolbar with id='toolbar'.")
        val contentContainer = findViewById<ViewGroup>(R.id.content_container)
            ?: error("TB layouts must provide a FrameLayout with id='content_container'.")

        setSupportActionBar(toolbar)

        ViewCompat.setOnApplyWindowInsetsListener(coordinatorLayout) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                systemBars() or displayCutout(),
            )
            val imeInsets = windowInsets.getInsets(ime())

            appBarLayout.updatePadding(
                top = insets.top,
                left = insets.left,
                right = insets.right,
            )

            contentContainer.updatePadding(
                left = insets.left,
                right = insets.right,
                bottom = max(insets.bottom, imeInsets.bottom),
            )

            hideActionModeStatusGuard()

            WindowInsetsCompat.CONSUMED
        }
    }

    /**
     * Hides the status bar guard AppCompat draws while a contextual action mode is visible.
     *
     * With `windowActionModeOverlay` enabled, AppCompat offsets the contextual action bar below the status bar and
     * fills the space that is left over with an opaque view. It picks the colour of that view from the deprecated
     * `SYSTEM_UI_FLAG_LIGHT_STATUS_BAR` flag. On API 35 and above nothing sets that flag any more, because
     * `WindowInsetsControllerCompat` then applies the appearance only through `setSystemBarsAppearance()` instead of
     * mirroring it onto the old flag, so the guard always ends up black and hides the clock and the status icons.
     * This window is drawn edge-to-edge and the AppBarLayout behind the guard already covers that area, so the guard
     * just needs to get out of the way.
     *
     * AppCompat updates the guard from its own insets listener on the sub decor, which runs before the insets reach the
     * layout installed by [setLayout]. Doing this from there means the guard is cleared again every time AppCompat
     * recolours it.
     */
    private fun hideActionModeStatusGuard() {
        val subDecor = findViewById<View>(android.R.id.content)?.parent as? ViewGroup ?: return

        // AppCompat adds the guard as an id-less, plain View child of the sub decor. The children it puts there
        // otherwise are the content frame and the contextual action bar, which are both ViewGroups with an id.
        // If that ever stops being unambiguous, leave every one of them alone rather than recolour a guess.
        subDecor.children
            .singleOrNull { it.javaClass == View::class.java && it.id == View.NO_ID }
            ?.setBackgroundColor(Color.TRANSPARENT)
    }

    protected fun recreateCompat() {
        ActivityCompat.recreate(this)
    }
}

enum class ThemeType {
    DEFAULT,
    DIALOG,
}
