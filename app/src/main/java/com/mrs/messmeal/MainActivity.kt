package com.mrs.messmeal

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.Outline
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

/**
 * Mess Meal — meal management for a 9-person hostel mess.
 * Same Supabase backend and accounts as the web version.
 *
 * v1.5.0 professional redesign: Mr. S's identity kept (purple, teal, mint,
 * steel-blue, black square check boxes, circular icon-pill nav with
 * unique menu icons and the green U-arc),
 * rebuilt on a card system with proper status-bar insets, a compact type
 * scale and an 8dp spacing grid. Glass layer rebuilt to Liquid Glass rules
 * learned from stormaref/LiquidGlassSkill (MIT; technique adapted to native
 * Android, no code copied): uneven ambient mesh backdrop first, colorless
 * low-alpha tint (colour arrives from the backdrop), three-part rim
 * highlights + dark hairline, no nested glass surfaces, tiered frost
 * (chip / panel / modal). Refraction is simulated at the rim (lens band,
 * corner boost, specular sheen) — Android programmatic Views on minSdk 26
 * have no safe live backdrop displacement, so no backdrop-blur hacks.
 * All logic unchanged.
 *
 * Whole-app typeface: Tiro Bangla (Google Fonts, SIL OFL 1.1), applied
 * at Mr. S's request to every text surface the app draws (helpers,
 * header, cards, tables, auth, bazar dialog, nav labels, dialogs/toasts
 * where reachable; system surfaces like the date picker keep the
 * system font). Delivery: the TTFs ship as base64 text assets
 * (base64 assets under assets/fonts) decoded to cacheDir on first use — the GitHub
 * push route is UTF-8 text only, so binary res/font files cannot be
 * delivered that way. Coverage verified: Latin, digits, Bengali and the taka
 * sign U+09F3 are in the font; check/arrow/emoji glyphs are not and
 * fall back to the system font automatically. Tiro Bangla has no bold
 * weight, so bold is synthetic via Typeface.create(base, BOLD).
 */
class MainActivity : Activity() {

    companion object {
        val PURPLE = Color.parseColor("#5929C6")
        val PURPLE_LIGHT = Color.parseColor("#7A3FF2")
        val TEAL = Color.parseColor("#2FAB83")
        val TEAL_DARK = Color.parseColor("#0B5C43")
        val MINT = Color.parseColor("#1FE0B0")
        val BLUE = Color.parseColor("#2060A0")
        val GREEN = Color.parseColor("#00D400")
        val PAGE = Color.parseColor("#E8EAF2")
        val CARD = Color.argb(34, 255, 255, 255) // colorless glass tint ~13%
        val BORDER = Color.argb(31, 30, 33, 45) // dark hairline rgba(30,33,45,0.12)
        val INK = Color.parseColor("#17233B")
        val MUTED = Color.parseColor("#46536B")
        val SOFT_PURPLE = Color.argb(36, 122, 63, 242)
        val SOFT_TEAL = Color.argb(36, 47, 171, 131)
        val AMBER_BG = Color.argb(48, 240, 199, 94)
        val AMBER_BORDER = Color.argb(90, 180, 130, 20)
        val AMBER_TEXT = Color.parseColor("#7A5A00")
        val RED = Color.parseColor("#C0392B")
        val SOFT_RED = Color.argb(44, 220, 80, 70)
        val SOFT_GREEN = Color.argb(44, 47, 171, 131)
        const val EXTRA_TOTAL = 3680.0          // fixed every month: 3500 + 180
        const val EXTRA_SHARE = EXTRA_TOTAL / 9 // 408.888..., same for everyone
        const val MAX_MEMBERS = 9
        const val APP_VERSION = "1.5.0"
        const val GITHUB_LATEST_RELEASE =
            "https://api.github.com/repos/Ibrahimdalxa/Mess-Meal/releases/latest"
        val DHAKA: ZoneId = ZoneId.of("Asia/Dhaka")

        // ---- Tiro Bangla delivery: base64 text assets, decoded once ----
        // The GitHub push route is UTF-8 text only, so the binary TTFs
        // cannot ship in res/font/. They ship as base64 in
        // assets/fonts/ and are decoded to cacheDir on first use.
        // Any failure falls back to the system font — never a crash.
        @Volatile private var tiroRegularCache: Typeface? = null
        @Volatile private var tiroItalicCache: Typeface? = null

        fun loadTiro(context: Context, italic: Boolean): Typeface {
            val cached = if (italic) tiroItalicCache else tiroRegularCache
            if (cached != null) return cached
            synchronized(this) {
                val again = if (italic) tiroItalicCache else tiroRegularCache
                if (again != null) return again
                val loaded = try {
                    val name =
                        if (italic) "tiro_bangla_italic" else "tiro_bangla"
                    val expectedBytes = if (italic) 293988L else 288232L
                    val dir = File(context.cacheDir, "fonts")
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, "$name.ttf")
                    if (!file.exists() || file.length() != expectedBytes) {
                        val text = context.assets
                            .open("fonts/$name.b64")
                            .bufferedReader()
                            .use { it.readText() }
                        val bytes = Base64.decode(text, Base64.DEFAULT)
                        val tmp = File(dir, "$name.ttf.tmp")
                        tmp.writeBytes(bytes)
                        if (file.exists()) file.delete()
                        if (!tmp.renameTo(file)) {
                            tmp.copyTo(file, overwrite = true)
                            tmp.delete()
                        }
                    }
                    Typeface.createFromFile(file) ?: Typeface.DEFAULT
                } catch (_: Exception) {
                    Typeface.DEFAULT
                }
                if (italic) tiroItalicCache = loaded
                else tiroRegularCache = loaded
                return loaded
            }
        }
    }

    /** Today in Bangladesh time — the lock rules follow Dhaka dates. */
    private fun todayDhaka(): LocalDate = LocalDate.now(DHAKA)

    data class Member(val id: String, val name: String)
    data class MonthData(
        val members: List<Member>,
        val mealsByMember: Map<String, Double>,
        val bazarByMember: Map<String, Double>,
        val totalMeals: Double,
        val totalBazar: Double,
        val mealRate: Double
    )

    private lateinit var content: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var nav: BottomNavView
    private var screen = 0

    private var memberId: String? = null
    private var memberName: String? = null
    private var pinHash: String? = null

    private var myDate: LocalDate = LocalDate.now(DHAKA)
    private var dashDate: LocalDate = LocalDate.now(DHAKA)
    private var fullMonth: YearMonth = YearMonth.now(DHAKA)
    private var sumMonth: YearMonth = YearMonth.now(DHAKA)

    private var myMorning = false
    private var myLunch = false
    private var myDinner = false
    private var savingMeal = false
    private var mealLockedNow = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---- Tiro Bangla whole-app typeface (loaded once) ----
    // Regular + real italic ship as base64 assets, decoded by loadTiro;
    // bold is synthetic (no bold weight exists). Missing glyphs
    // (✓, ◀ ▶, emoji) fall back to the system font automatically;
    // ৳ U+09F3 is in Tiro Bangla itself.
    private val tiroRegular: Typeface by lazy { loadTiro(this, italic = false) }
    private val tiroItalic: Typeface by lazy { loadTiro(this, italic = true) }
    private val tiroBold: Typeface by lazy {
        Typeface.create(tiroRegular, Typeface.BOLD)
    }
    private val tiroBoldItalic: Typeface by lazy {
        Typeface.create(tiroItalic, Typeface.BOLD)
    }

    private fun tiro(bold: Boolean = false, italic: Boolean = false): Typeface =
        when {
            bold && italic -> tiroBoldItalic
            bold -> tiroBold
            italic -> tiroItalic
            else -> tiroRegular
        }

    /** Apply Tiro Bangla to a dialog's title/message/buttons after show. */
    private fun styleDialog(dialog: AlertDialog) {
        fun walk(view: View) {
            if (view is TextView) {
                val wasBold = view.typeface?.isBold == true
                view.typeface = tiro(bold = wasBold)
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i))
            }
        }
        dialog.window?.decorView?.let { walk(it) }
    }

    private fun toast(msg: String) {
        val toast = Toast.makeText(this, msg, Toast.LENGTH_LONG)
        // Best effort: on Android 11+ a text toast's view may not be
        // reachable; then the theme/system font shows instead.
        try {
            @Suppress("DEPRECATION")
            val view = toast.view
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    val child = view.getChildAt(i)
                    if (child is TextView) child.typeface = tiroRegular
                }
            } else if (view is TextView) {
                view.typeface = tiroRegular
            }
        } catch (_: Exception) {
            // Toast still shows with the system font.
        }
        toast.show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("session", Context.MODE_PRIVATE)
        memberId = prefs.getString("id", null)
        memberName = prefs.getString("name", null)
        pinHash = prefs.getString("pinHash", null)

        // Light page background in the status bar, dark readable icons,
        // content padded below it — header never overlaps the clock.
        window.statusBarColor = PAGE
        window.navigationBarColor = PAGE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = FrameLayout(this)
        root.setBackgroundColor(PAGE)
        root.addView(
            GlassBackgroundView(this),
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val scroll = ScrollView(this)
        scrollView = scroll
        scroll.isFillViewport = true
        scroll.clipChildren = false
        scroll.clipToPadding = false
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.clipChildren = false
        content.clipToPadding = false
        // Top/bottom padding set from real window insets below (edge-to-edge
        // on Android 15, fitted window on older versions — no double count).
        content.setPadding(dp(20), dp(12), dp(20), dp(140))
        scroll.addView(
            content,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        nav = BottomNavView(this) { index -> showScreen(index) }
        nav.elevation = 0f // shadow drawn in the notch bar path
        val navParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(96), Gravity.BOTTOM
        )
        navParams.setMargins(dp(16), 0, dp(16), dp(12))
        root.addView(nav, navParams)
        root.setOnApplyWindowInsetsListener { _, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                top = bars.top; bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            content.setPadding(dp(20), top + dp(12), dp(20), bottom + dp(140))
            navParams.bottomMargin = bottom + dp(12)
            nav.layoutParams = navParams
            insets
        }

        setContentView(root)

        if (memberId != null && pinHash != null) showScreen(0) else showAuth()
    }

    private fun saveSession() {
        getSharedPreferences("session", Context.MODE_PRIVATE).edit()
            .putString("id", memberId)
            .putString("name", memberName)
            .putString("pinHash", pinHash)
            .apply()
    }

    private fun logout() {
        memberId = null; memberName = null; pinHash = null
        getSharedPreferences("session", Context.MODE_PRIVATE).edit().clear().apply()
        showAuth()
    }

    /**
     * Run network work off the UI thread. The loading dialog only appears
     * if work takes >400ms, so fast loads don't flicker and the bottom-nav
     * glide animation stays visible on screen switches.
     */
    private fun async(
        loadingText: String = "Loading…",
        work: () -> Unit,
        done: () -> Unit,
        fail: (String) -> Unit = { toast(it) }
    ) {
        val dialog = AlertDialog.Builder(this)
            .setView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(24), dp(20), dp(24), dp(20))
                addView(ProgressBar(this@MainActivity))
                addView(TextView(this@MainActivity).apply {
                    text = loadingText
                    textSize = 15f
                    setTextColor(INK)
                    typeface = tiroBold
                    setPadding(dp(16), 0, 0, 0)
                })
            })
            .setCancelable(false)
            .create()
        var finished = false
        val handler = Handler(Looper.getMainLooper())
        val showDialog = Runnable {
            if (!finished && !isFinishing && !isDestroyed) { dialog.show(); styleDialog(dialog) }
        }
        handler.postDelayed(showDialog, 400)
        Thread {
            try {
                work()
                runOnUiThread {
                    finished = true
                    handler.removeCallbacks(showDialog)
                    if (dialog.isShowing) dialog.dismiss()
                    if (!isFinishing && !isDestroyed) done()
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Something went wrong."
                runOnUiThread {
                    finished = true
                    handler.removeCallbacks(showDialog)
                    if (dialog.isShowing) dialog.dismiss()
                    if (!isFinishing && !isDestroyed) fail(msg)
                }
            }
        }.start()
    }

    // ---------------- Design system ----------------

    private fun roundedBg(
        color: Int, radiusDp: Int, strokeDp: Int = 0, strokeColor: Int = BORDER
    ): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
        }

    private fun gradientBg(
        from: Int, to: Int, radiusDp: Int,
        strokeDp: Int = 0, strokeColor: Int = BORDER
    ): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(from, to)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
        }

    /**
     * Liquid Glass surface (adapted from stormaref/LiquidGlassSkill, MIT).
     * Tiers: 0 = chip (low alpha, rim top), 1 = panel/card/header/nav
     * (colorless tint ~13% so backdrop hue shows through), 2 = modal
     * (frost wash ~44% white over tint for readability), 3 = branded
     * override (purple/teal tint 55%->42%, rim kept).
     * Android note: alpha is a little above the skill's ~6% because there
     * is no live backdrop blur/displacement on minSdk 26 programmatic
     * Views; 10-18% keeps dark text legible over the busiest mesh while
     * staying far below the old milky 65-78%.
     */
    private fun glassBg(radiusDp: Int = 20, tier: Int = 1): GlassDrawable =
        GlassDrawable(resources.displayMetrics.density, radiusDp, tier)

    private fun brandedGlassBg(
        from: Int, to: Int, radiusDp: Int = 18
    ): GlassDrawable = GlassDrawable(
        resources.displayMetrics.density, radiusDp, 3, from, to
    )

    private fun chipGlassBg(radiusDp: Int = 999): GlassDrawable =
        glassBg(radiusDp, tier = 0)

    /** Pressed-state ripple foreground so glass controls feel responsive. */
    private fun rippleFg(radiusDp: Int): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(Color.argb(46, 89, 41, 198)),
        null,
        roundedBg(Color.WHITE, radiusDp)
    )

    private fun card(paddingDp: Int = 18): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = glassBg(20)
        elevation = dp(3).toFloat()
        setPadding(dp(paddingDp), dp(paddingDp), dp(paddingDp), dp(paddingDp))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun header(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = brandedGlassBg(Color.argb(175, 58, 20, 140), Color.argb(150, 89, 41, 198), 20)
            elevation = dp(3).toFloat()
            setPadding(dp(20), dp(16), dp(20), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 22f
                typeface = tiroBold
                setTextColor(MINT)
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 13f
                typeface = tiroRegular
                setTextColor(Color.argb(235, 255, 255, 255))
                setPadding(0, dp(2), 0, 0)
            })
        }

    private fun text(
        value: String, size: Float, color: Int = INK, bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = tiro(bold = bold)
        // Font padding kept: Bangla matra/conjuncts clip without it.
        includeFontPadding = true
    }

    private fun caption(value: String): TextView = text(value, 13f, MUTED)

    private fun sectionLabel(value: String): TextView = text(value, 12f, MUTED, bold = true).apply {
        letterSpacing = 0.08f
        setPadding(dp(2), dp(6), 0, dp(8))
    }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun chip(value: String, bg: Int, fg: Int): TextView = TextView(this).apply {
        text = value
        textSize = 12f
        typeface = tiroBold
        setTextColor(fg)
        gravity = Gravity.CENTER
        background = if (bg == TEAL) {
            brandedGlassBg(
                Color.argb(175, 8, 92, 67), Color.argb(150, 11, 107, 79), 999
            )
        } else {
            GlassDrawable(
                resources.displayMetrics.density, 999, 0,
                Color.argb(46, Color.red(bg), Color.green(bg), Color.blue(bg)),
                Color.argb(30, Color.red(bg), Color.green(bg), Color.blue(bg))
            )
        }
        setPadding(dp(10), dp(4), dp(10), dp(4))
        includeFontPadding = false
    }

    private fun primaryButton(value: String, bg: Int = PURPLE, fg: Int = Color.WHITE): Button =
        Button(this).apply {
            text = value
            textSize = 16f
            typeface = tiroBold
            setTextColor(fg)
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            background = when (bg) {
                Color.parseColor("#E8EBF2") -> chipGlassBg(14)
                TEAL -> brandedGlassBg(
                    Color.argb(175, 8, 92, 67), Color.argb(150, 11, 107, 79), 14
                )
                else -> brandedGlassBg(
                    Color.argb(175, 58, 20, 140), Color.argb(150, 89, 41, 198), 14
                )
            }
            elevation = dp(2).toFloat()
            foreground = rippleFg(14)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
            )
            setPadding(dp(16), 0, dp(16), 0)
        }

    private fun outlineButton(value: String, fg: Int = BLUE): Button = Button(this).apply {
        text = value
        textSize = 15f
        typeface = tiroBold
        setTextColor(fg)
        isAllCaps = false
        minWidth = 0
        minHeight = 0
        stateListAnimator = null
        background = chipGlassBg(14)
        foreground = rippleFg(14)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        )
        setPadding(dp(16), 0, dp(16), 0)
    }

    private fun field(
        hint: String, numeric: Boolean = false, password: Boolean = false
    ): EditText = EditText(this).apply {
        this.hint = hint
        textSize = 16f
        typeface = tiroRegular
        setTextColor(INK)
        setHintTextColor(Color.parseColor("#9AA4B8"))
        background = chipGlassBg(12)
        isSingleLine = true
        imeOptions = EditorInfo.IME_ACTION_NEXT
        setPadding(dp(14), dp(12), dp(14), dp(12))
        inputType = when {
            password -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            numeric -> InputType.TYPE_CLASS_NUMBER
            else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6); bottomMargin = dp(14) }
    }

    private fun infoBanner(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 13f
        typeface = tiroRegular
        setTextColor(AMBER_TEXT)
        background = GlassDrawable(
            resources.displayMetrics.density, 12, 0,
            Color.argb(52, 240, 199, 94), Color.argb(34, 240, 199, 94)
        )
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    /**
     * Date selector card: formatted date + small DD/MM/YYYY boxes (signature
     * element, refined), tap opens calendar picker, ◀ ▶ step one day.
     * Everything stays inside the card width.
     */
    private fun dateCard(initial: LocalDate, onChange: (LocalDate) -> Unit): LinearLayout {
        var current = initial
        val card = card(16)
        val top = row()
        top.addView(
            text("📅  Date", 15f, INK, bold = true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val stateChip = chip("", SOFT_TEAL, TEAL_DARK)
        top.addView(stateChip)
        card.addView(top)

        val formatted = text("", 18f, INK, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(10))
            isClickable = true
            isFocusable = true
        }
        card.addView(formatted)

        val controls = row()
        controls.gravity = Gravity.CENTER
        fun box(widthDp: Int): TextView = TextView(this).apply {
            textSize = 15f
            typeface = tiroBold
            setTextColor(INK)
            gravity = Gravity.CENTER
            background = roundedBg(Color.argb(46, 255, 255, 255), 8, 2, Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(40))
            includeFontPadding = false
            isClickable = true
            isFocusable = true
        }
        val dd = box(40)
        val mm = box(40)
        val yyyy = box(56)
        fun paint() {
            dd.text = "%02d".format(current.dayOfMonth)
            mm.text = "%02d".format(current.monthValue)
            yyyy.text = current.year.toString()
            formatted.text = current.format(
                DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
            )
            val today = todayDhaka()
            stateChip.text = when {
                current.isEqual(today) -> "Today"
                current.isBefore(today) -> "Past day"
                else -> "Future day"
            }
            stateChip.background = GlassDrawable(
                resources.displayMetrics.density, 999, 0,
                if (current.isBefore(today)) Color.argb(52, 240, 199, 94)
                else Color.argb(46, 47, 171, 131),
                if (current.isBefore(today)) Color.argb(34, 240, 199, 94)
                else Color.argb(30, 47, 171, 131)
            )
            stateChip.setTextColor(
                if (current.isBefore(today)) AMBER_TEXT else TEAL_DARK
            )
        }
        fun select(date: LocalDate) {
            if (date != current) {
                current = date
                paint()
                onChange(date)
            }
        }
        fun openPicker() {
            DatePickerDialog(
                this,
                { _, year, month, day -> select(LocalDate.of(year, month + 1, day)) },
                current.year, current.monthValue - 1, current.dayOfMonth
            ).show()
        }
        formatted.setOnClickListener { openPicker() }
        dd.setOnClickListener { openPicker() }
        mm.setOnClickListener { openPicker() }
        yyyy.setOnClickListener { openPicker() }

        fun arrow(value: String, delta: Long): Button = Button(this).apply {
            text = value
            textSize = 15f
            typeface = tiroBold
            setTextColor(BLUE)
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            background = chipGlassBg(12)
            foreground = rippleFg(12)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setPadding(0, 0, 0, 0)
            setOnClickListener { select(current.plusDays(delta)) }
        }
        val boxes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(4), 0)
        }
        boxes.addView(dd)
        boxes.addView(mm.apply {
            (layoutParams as LinearLayout.LayoutParams).leftMargin = dp(6)
        })
        boxes.addView(yyyy.apply {
            (layoutParams as LinearLayout.LayoutParams).leftMargin = dp(6)
        })
        controls.addView(arrow("◀", -1))
        controls.addView(boxes)
        controls.addView(arrow("▶", 1))
        card.addView(controls)
        paint()
        return card
    }

    private fun money(v: Double): String =
        "৳" + String.format(Locale.US, "%,.2f", v)

    private fun mealFmt(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.1f", v)

    // ---------------- Auth ----------------

    private fun showAuth() {
        nav.visibility = View.GONE
        scrollView.scrollTo(0, 0)
        content.removeAllViews()
        content.addView(
            header("Mess Meal", "Meal management for our 9-person hostel mess")
        )

        val form = card(20)
        var tab = "login"
        val segmented = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = null // no nested glass: tabs sit directly on the panel
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(18) }
        }
        val loginTab = Button(this)
        val registerTab = Button(this)
        val nameField = field("Your name")
        val pinField = field("4–8 digit PIN", password = true)
        val pin2Field = field("Type PIN again", password = true)
        val pin2Label = text("Confirm PIN", 14f, INK, bold = true)
        val memberCount = caption("")
        val submit = primaryButton("Log in")

        fun styleTabs() {
            for ((btn, key, value) in listOf(
                Triple(loginTab, "login", "Log in"),
                Triple(registerTab, "register", "Register")
            )) {
                btn.text = value
                btn.textSize = 15f
                btn.typeface = tiroBold
                btn.isAllCaps = false
                btn.minWidth = 0
                btn.minHeight = 0
                btn.stateListAnimator = null
                val selected = tab == key
                btn.setTextColor(if (selected) TEAL_DARK else MUTED)
                btn.background = if (selected) {
                    GlassDrawable(
                        resources.displayMetrics.density, 11, 0,
                        Color.argb(52, 47, 171, 131), Color.argb(34, 47, 171, 131)
                    )
                } else null
                btn.foreground = rippleFg(11)
                btn.layoutParams =
                    LinearLayout.LayoutParams(0, dp(48), 1f)
            }
            val registering = tab == "register"
            pin2Label.visibility = if (registering) View.VISIBLE else View.GONE
            pin2Field.visibility = if (registering) View.VISIBLE else View.GONE
            submit.text = if (registering) "Create account" else "Log in"
        }
        loginTab.setOnClickListener { tab = "login"; styleTabs() }
        registerTab.setOnClickListener { tab = "register"; styleTabs() }
        segmented.addView(loginTab)
        segmented.addView(registerTab)
        form.addView(segmented)

        form.addView(text("Name", 14f, INK, bold = true))
        form.addView(nameField)
        form.addView(text("PIN", 14f, INK, bold = true))
        form.addView(pinField)
        form.addView(pin2Label)
        form.addView(pin2Field)
        form.addView(submit)
        memberCount.setPadding(0, dp(12), 0, 0)
        memberCount.gravity = Gravity.CENTER
        form.addView(memberCount)
        content.addView(form)
        content.addView(
            caption(
                "Register once with your name and a PIN, then log in with the " +
                    "same name and PIN on any phone. The same account works " +
                    "in the web version too."
            ).apply { setPadding(dp(4), 0, dp(4), 0) }
        )
        styleTabs()

        var count = -1
        async("Connecting…", work = {
            count = Supabase.rpcArray("list_members").length()
        }, done = {
            if (count >= 0) memberCount.text = "$count / $MAX_MEMBERS members registered"
        }, fail = {
            memberCount.text = "Could not connect — check internet."
        })

        submit.setOnClickListener {
            val name = nameField.text.toString().trim()
            val pin = pinField.text.toString().trim()
            if (name.length < 2) { toast("Please enter your name."); return@setOnClickListener }
            if (!pin.matches(Regex("\\d{4,8}"))) {
                toast("PIN must be 4–8 digits."); return@setOnClickListener
            }
            if (tab == "register" && pin2Field.text.toString().trim() != pin) {
                toast("PINs do not match — type the same PIN twice.")
                return@setOnClickListener
            }
            val hash = Supabase.pinHash(name, pin)
            var result: JSONObject? = null
            async(if (tab == "register") "Registering…" else "Logging in…", work = {
                result = if (tab == "register") {
                    Supabase.rpcObject(
                        "register_member",
                        JSONObject().put("p_name", name).put("p_pin_hash", hash)
                    )
                } else {
                    Supabase.rpcObject(
                        "login_member",
                        JSONObject().put("p_name", name).put("p_pin_hash", hash)
                    )
                }
            }, done = {
                val r = result
                if (r == null) {
                    toast("Name or PIN is wrong — check and try again.")
                } else {
                    memberId = r.optString("id")
                    memberName = r.optString("name", name)
                    pinHash = hash
                    saveSession()
                    toast(
                        if (tab == "register") "Welcome, $memberName ✓ Registered."
                        else "Welcome back, $memberName ✓"
                    )
                    showScreen(0)
                }
            }, fail = { msg ->
                toast(
                    when {
                        msg.contains("FULL") -> "All 9 member seats are full."
                        msg.contains("DUPLICATE") ->
                            "This name is already registered — log in instead."
                        else -> msg
                    }
                )
            })
        }
    }

    // ---------------- Screen dispatch ----------------

    private fun showScreen(index: Int) {
        if (index == screen && nav.visibility == View.VISIBLE &&
            content.childCount > 0
        ) return // re-tapping active menu: no rebuild, no loading flicker
        screen = index
        scrollView.scrollTo(0, 0)
        nav.visibility = View.VISIBLE
        nav.active = index
        nav.invalidate()
        when (index) {
            0 -> showMySheet()
            1 -> showDashboard()
            2 -> showFullSheet()
            else -> showSummary()
        }
    }

    // ---------------- My Sheet ----------------

    private fun profileCard(): LinearLayout {
        val card = card()
        val r = row()
        val initial = (memberName?.trim()?.firstOrNull()?.uppercase() ?: "M")
        r.addView(TextView(this).apply {
            text = initial
            textSize = 18f
            typeface = tiroBold
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundedBg(PURPLE, 999)
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        })
        val names = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        names.addView(text(memberName ?: "", 17f, INK, bold = true))
        names.addView(caption("Mess member"))
        r.addView(
            names,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        r.addView(Button(this).apply {
            text = "Log out"
            textSize = 15f
            typeface = tiroBold
            setTextColor(PURPLE)
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            background = null
            foreground = rippleFg(12)
            setPadding(dp(10), dp(12), dp(6), dp(12))
            setOnClickListener { logout() }
        })
        card.addView(r)
        return card
    }

    /** Refined signature square checkbox. */
    private fun checkBox(locked: Boolean): TextView = TextView(this).apply {
        textSize = 24f
        typeface = tiroBold
        gravity = Gravity.CENTER
        includeFontPadding = false
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        paintCheck(this, checked = false, locked = locked)
    }

    private fun paintCheck(box: TextView, checked: Boolean, locked: Boolean) {
        when {
            locked -> {
                box.text = if (checked) "✓" else "🔒"
                box.textSize = if (checked) 22f else 15f
                box.setTextColor(Color.parseColor("#8A93A6"))
                box.background = roundedBg(
                    Color.argb(36, 255, 255, 255), 8, 2, Color.parseColor("#8A93A6")
                )
            }
            checked -> {
                box.text = "✓"
                box.textSize = 24f
                box.setTextColor(Color.WHITE)
                box.background = brandedGlassBg(Color.argb(200, 8, 92, 67), Color.argb(185, 11, 107, 79), 8)
            }
            else -> {
                box.text = ""
                box.background = roundedBg(Color.argb(40, 255, 255, 255), 8, 2, Color.BLACK)
            }
        }
    }

    private fun mealCard(
        emoji: String, name: String, subtitle: String, locked: Boolean,
        onTap: () -> Unit
    ): Pair<LinearLayout, TextView> {
        val card = card()
        (card.layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(10)
        card.isClickable = true
        card.isFocusable = true
        card.foreground = rippleFg(20)
        val r = row()
        r.addView(TextView(this).apply {
            text = emoji
            textSize = 20f
            typeface = tiroRegular // emoji glyph falls back to system font
            gravity = Gravity.CENTER
            // No nested surface: emoji sits directly on the glass panel.
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        })
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        labels.addView(text(name, 17f, INK, bold = true))
        labels.addView(caption(subtitle))
        r.addView(
            labels,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val box = checkBox(locked)
        r.addView(box)
        card.addView(r)
        card.setOnClickListener { onTap() }
        box.setOnClickListener { onTap() }
        return card to box
    }

    private fun showMySheet() {
        content.removeAllViews()
        content.addView(header("My Sheet", "Your daily meals and bazar"))
        content.addView(profileCard())
        content.addView(updateCard())
        content.addView(dateCard(myDate) { date ->
            myDate = date
            showMySheet()
        })

        // Meal lock: past days are read-only (already saved in the table).
        val mealLocked = myDate.isBefore(todayDhaka())
        mealLockedNow = mealLocked
        // Bazar lock: past months are read-only; running/future months open.
        val bazarLocked = YearMonth.from(myDate).isBefore(YearMonth.now(DHAKA))

        content.addView(sectionLabel("MEALS"))
        val boxes = HashMap<String, TextView>()
        for ((key, emoji, name, subtitle) in listOf(
            listOf("morning", "🌅", "Morning", "0.5 meal"),
            listOf("lunch", "🍛", "Lunch", "1 meal"),
            listOf("dinner", "🌙", "Dinner", "1 meal")
        )) {
            val (cardView, box) = mealCard(emoji, name, subtitle, mealLocked) {
                if (mealLocked) {
                    toast("🔒 Previous day locked — meals can be changed for today and future days only.")
                } else {
                    toggleMeal(key, boxes)
                }
            }
            boxes[key] = box
            content.addView(cardView)
        }
        if (mealLocked) {
            content.addView(
                infoBanner(
                    "🔒 Previous day locked. This day is already saved — meals " +
                        "can be checked or unchecked for today and future days only."
                )
            )
        } else {
            content.addView(
                caption("Tap a meal card to check or uncheck. It saves automatically.")
                    .apply { setPadding(dp(2), 0, dp(2), dp(12)) }
            )
        }

        val bazarBtn = if (bazarLocked) {
            primaryButton(
                "🧺  Submit bazar list 🔒",
                Color.parseColor("#E8EBF2"), MUTED
            )
        } else {
            primaryButton("🧺  Submit bazar list", TEAL, Color.WHITE)
        }
        (bazarBtn.layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(12)
        bazarBtn.setOnClickListener {
            if (bazarLocked) {
                toast("🔒 Previous month locked — bazar can be submitted for the running month and future months only.")
            } else {
                openBazarSheet()
            }
        }
        content.addView(bazarBtn)
        if (bazarLocked) {
            content.addView(
                infoBanner(
                    "🔒 Previous month locked. Bazar submission is open for " +
                        "the running month and future months."
                )
            )
        }

        val bazarTitle = sectionLabel("")
        val bazarList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(bazarTitle)
        content.addView(bazarList)

        // Load my meals + my bazar for the selected date.
        val dateStr = myDate.toString()
        var mealRow: JSONObject? = null
        var bazarRows = JSONArray()
        async("Loading…", work = {
            val meals = Supabase.getArray(
                "meals?select=*&member_id=eq.$memberId&meal_date=eq.$dateStr"
            )
            if (meals.length() > 0) mealRow = meals.getJSONObject(0)
            bazarRows = Supabase.getArray(
                "bazar_entries?select=*&member_id=eq.$memberId" +
                    "&bazar_date=eq.$dateStr&order=created_at.asc"
            )
        }, done = {
            myMorning = mealRow?.optBoolean("morning") ?: false
            myLunch = mealRow?.optBoolean("lunch") ?: false
            myDinner = mealRow?.optBoolean("dinner") ?: false
            paintMealBoxes(boxes)

            var total = 0.0
            bazarList.removeAllViews()
            for (i in 0 until bazarRows.length()) {
                val entry = bazarRows.getJSONObject(i)
                val entryTotal = entry.optDouble("total", 0.0)
                total += entryTotal
                val items = entry.optJSONArray("items") ?: JSONArray()
                val names = (0 until items.length()).joinToString(", ") { j ->
                    val item = items.getJSONObject(j)
                    "${item.optString("name")} ${money(item.optDouble("price", 0.0))}"
                }
                val entryCard = card()
                (entryCard.layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(10)
                val entryRow = row()
                val texts = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                }
                texts.addView(text(names, 15f, INK))
                texts.addView(
                    text(money(entryTotal), 16f, TEAL_DARK, bold = true)
                        .apply { setPadding(0, dp(4), 0, 0) }
                )
                entryRow.addView(
                    texts,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                val entryId = entry.optString("id")
                if (bazarLocked) {
                    entryRow.addView(text("🔒", 15f, MUTED))
                } else {
                    entryRow.addView(Button(this).apply {
                        text = "Delete"
                        textSize = 14f
                        typeface = tiroBold
                        setTextColor(RED)
                        isAllCaps = false
                        minWidth = 0
                        minHeight = 0
                        stateListAnimator = null
                        background = null
                        foreground = rippleFg(12)
                        setPadding(dp(12), dp(12), dp(4), dp(12))
                        setOnClickListener { deleteBazar(entryId) }
                    })
                }
                entryCard.addView(entryRow)
                bazarList.addView(entryCard)
            }
            bazarTitle.text =
                if (bazarRows.length() > 0) "MY BAZAR THIS DAY — ${money(total)}" else ""
            bazarTitle.visibility =
                if (bazarRows.length() > 0) View.VISIBLE else View.GONE
        })
    }

    private fun paintMealBoxes(boxes: Map<String, TextView>) {
        boxes["morning"]?.let { paintCheck(it, myMorning, mealLockedNow) }
        boxes["lunch"]?.let { paintCheck(it, myLunch, mealLockedNow) }
        boxes["dinner"]?.let { paintCheck(it, myDinner, mealLockedNow) }
    }

    private fun toggleMeal(key: String, boxes: Map<String, TextView>) {
        if (myDate.isBefore(todayDhaka())) {
            toast("🔒 Previous day locked — meals can be changed for today and future days only.")
            return
        }
        if (savingMeal) return
        when (key) {
            "morning" -> myMorning = !myMorning
            "lunch" -> myLunch = !myLunch
            else -> myDinner = !myDinner
        }
        paintMealBoxes(boxes)
        savingMeal = true
        val params = JSONObject()
            .put("p_member_id", memberId)
            .put("p_pin_hash", pinHash)
            .put("p_meal_date", myDate.toString())
            .put("p_morning", myMorning)
            .put("p_lunch", myLunch)
            .put("p_dinner", myDinner)
        async("Saving…", work = {
            Supabase.rpc("upsert_meal", params)
        }, done = {
            savingMeal = false
        }, fail = { msg ->
            savingMeal = false
            if (msg.contains("LOCKED_PAST_DAY")) {
                toast("🔒 Previous day locked — that date can no longer be changed.")
            } else {
                toast("Could not save meal: $msg")
            }
            showMySheet()
        })
    }

    private fun deleteBazar(entryId: String) {
        AlertDialog.Builder(this)
            .setTitle("Delete bazar entry?")
            .setMessage("This bazar submission will be removed.")
            .setPositiveButton("Delete") { _, _ ->
                async("Deleting…", work = {
                    Supabase.rpc(
                        "delete_bazar",
                        JSONObject()
                            .put("p_entry_id", entryId)
                            .put("p_member_id", memberId)
                            .put("p_pin_hash", pinHash)
                    )
                }, done = {
                    toast("Bazar entry deleted.")
                    showMySheet()
                }, fail = { msg ->
                    if (msg.contains("LOCKED_PAST_MONTH")) {
                        toast("🔒 Previous month locked — that bazar entry can no longer be deleted.")
                        showMySheet()
                    } else {
                        toast(msg)
                    }
                })
            }
            .setNegativeButton("Cancel", null)
            .show()
            .also { styleDialog(it) }
    }

    /** Bottom-sheet-style bazar dialog: item cards, live total, submit. */
    private fun openBazarSheet() {
        if (YearMonth.from(myDate).isBefore(YearMonth.now(DHAKA))) {
            toast("🔒 Previous month locked — bazar can be submitted for the running month and future months only.")
            return
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassBg(20, tier = 2) // modal frost tier
            setPadding(dp(20), dp(20), dp(20), dp(16))
        }
        container.addView(text("🧺 Bazar List", 20f, INK, bold = true))
        container.addView(
            caption(
                myDate.format(
                    DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
                ) + " — items you bought for the mess"
            ).apply { setPadding(0, dp(4), 0, dp(14)) }
        )
        val rowsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(rowsBox)

        val totalCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = null // no nested glass inside modal
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4); bottomMargin = dp(14) }
        }
        totalCard.addView(
            text("Total cost", 15f, TEAL_DARK, bold = true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val totalValue = text(money(0.0), 20f, TEAL_DARK, bold = true)
        totalCard.addView(totalValue)

        val itemFields = ArrayList<Pair<EditText, EditText>>()
        fun recalc() {
            var total = 0.0
            for ((_, price) in itemFields) {
                total += price.text.toString().toDoubleOrNull() ?: 0.0
            }
            totalValue.text = money(total)
        }

        fun itemField(hint: String, numeric: Boolean): EditText = EditText(this).apply {
            this.hint = hint
            textSize = 15f
            typeface = tiroRegular
            setTextColor(INK)
            setHintTextColor(Color.parseColor("#9AA4B8"))
background = chipGlassBg(12)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_NEXT
            setPadding(dp(12), dp(10), dp(12), dp(10))
            inputType = if (numeric) {
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            }
        }

        fun addItemRow() {
            val itemCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = null // rows separated by spacing, not surfaces
                elevation = 0f
                setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }
            val name = itemField("Item name", numeric = false)
            val price = itemField("Price", numeric = true)
            val pair = name to price
            itemFields.add(pair)
            price.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = recalc()
            })
            itemCard.addView(
                name,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f)
                    .apply { rightMargin = dp(8) }
            )
            itemCard.addView(
                price,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { rightMargin = dp(4) }
            )
            itemCard.addView(Button(this).apply {
                text = "✕"
                textSize = 15f
                typeface = tiroBold
                setTextColor(RED)
                isAllCaps = false
                minWidth = 0
                minHeight = 0
                stateListAnimator = null
                background = null
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(48))
                setPadding(0, 0, 0, 0)
                setOnClickListener {
                    rowsBox.removeView(itemCard)
                    itemFields.remove(pair)
                    recalc()
                }
            })
            rowsBox.addView(itemCard)
        }
        addItemRow()
        addItemRow()
        addItemRow()

        container.addView(outlineButton("+ Add item").apply {
            (layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(12)
            setOnClickListener { addItemRow() }
        })
        container.addView(totalCard)

        val scroll = ScrollView(this)
        scroll.addView(container)
        val dialog = AlertDialog.Builder(this).setView(scroll).create()
        val submit = primaryButton("Submit bazar", TEAL, Color.WHITE)
        val cancel = outlineButton("Cancel", MUTED).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(10)
            setOnClickListener { dialog.dismiss() }
        }
        container.addView(submit)
        container.addView(cancel)
        submit.setOnClickListener {
            val items = JSONArray()
            var total = 0.0
            for ((name, price) in itemFields) {
                val n = name.text.toString().trim()
                val p = price.text.toString().toDoubleOrNull() ?: 0.0
                if (n.isNotEmpty() && p > 0) {
                    items.put(JSONObject().put("name", n).put("price", p))
                    total += p
                }
            }
            if (items.length() == 0) {
                toast("Add at least one item with a price.")
                return@setOnClickListener
            }
            dialog.dismiss()
            async("Submitting bazar…", work = {
                Supabase.rpc(
                    "add_bazar",
                    JSONObject()
                        .put("p_member_id", memberId)
                        .put("p_pin_hash", pinHash)
                        .put("p_bazar_date", myDate.toString())
                        .put("p_items", items)
                        .put("p_total", total)
                )
            }, done = {
                toast("Bazar submitted ✓ Total ${money(total)}")
                showMySheet()
            }, fail = { msg ->
                if (msg.contains("LOCKED_PAST_MONTH")) {
                    toast("🔒 Previous month locked — bazar can be submitted for the running month and future months only.")
                    showMySheet()
                } else {
                    toast(msg)
                }
            })
        }
        dialog.show()
        styleDialog(dialog)
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        dialog.window?.setBackgroundDrawable(
            roundedBg(Color.TRANSPARENT, 24)
        )
    }

    // ---------------- In-app update check (GitHub Releases) ----------------

    /** Compact settings card: version left, Check for update right. */
    private fun updateCard(): LinearLayout {
        val card = card()
        val r = row()
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(caption("Version"))
        labels.addView(
            text(APP_VERSION, 16f, INK, bold = true)
                .apply { setPadding(0, dp(2), 0, 0) }
        )
        r.addView(
            labels,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        r.addView(Button(this).apply {
            text = "Check for update"
            textSize = 14f
            typeface = tiroBold
            setTextColor(Color.WHITE)
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            background = brandedGlassBg(Color.argb(175, 8, 92, 67), Color.argb(150, 11, 107, 79), 999)
            foreground = rippleFg(999)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)
            )
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { checkForUpdate() }
        })
        card.addView(r)
        return card
    }

    /** Compare dotted versions; returns >0 if a is newer than b. */
    private fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): List<Int> = v.trim().removePrefix("v").removePrefix("V")
            .split(".").map { part ->
                part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until max(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }

    private fun checkForUpdate() {
        var noRelease = false
        var latestTag = ""
        var releaseNotes = ""
        var downloadUrl = ""
        async("Checking for update…", work = {
            val conn = URL(GITHUB_LATEST_RELEASE).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "GET"
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                conn.setRequestProperty("User-Agent", "Mess-Meal-Android/$APP_VERSION")
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val code = conn.responseCode
                if (code == 404) {
                    noRelease = true
                    return@async
                }
                if (code !in 200..299) {
                    throw Exception("Update check failed (server $code). Try again later.")
                }
                val text = BufferedReader(
                    InputStreamReader(conn.inputStream, Charsets.UTF_8)
                ).use { it.readText() }
                val json = JSONObject(text)
                latestTag = json.optString("tag_name")
                releaseNotes = json.optString("body")
                downloadUrl = json.optString("html_url")
                val assets = json.optJSONArray("assets") ?: JSONArray()
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").lowercase().endsWith(".apk")) {
                        downloadUrl = asset.optString("browser_download_url")
                        break
                    }
                }
            } catch (e: Exception) {
                if (e.message?.startsWith("Update check failed") == true) throw e
                throw Exception("No connection. Check internet and try again.")
            } finally {
                conn.disconnect()
            }
        }, done = {
            when {
                noRelease || latestTag.isBlank() ->
                    toast("No update published yet. You are on version $APP_VERSION.")
                compareVersions(latestTag, APP_VERSION) > 0 -> {
                    val newVersion = latestTag.removePrefix("v").removePrefix("V")
                    val notes = releaseNotes.trim().take(600)
                    AlertDialog.Builder(this)
                        .setTitle("Update available 🎉")
                        .setMessage(
                            "Version $newVersion is available " +
                                "(you have $APP_VERSION)." +
                                if (notes.isNotEmpty()) "\n\n$notes" else ""
                        )
                        .setPositiveButton("Download") { _, _ ->
                            if (downloadUrl.isNotBlank()) {
                                startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
                                )
                            }
                        }
                        .setNegativeButton("Later", null)
                        .show()
                        .also { styleDialog(it) }
                }
                else -> toast("You are on the latest version ✓ ($APP_VERSION)")
            }
        })
    }

    // ---------------- Dashboard ----------------

    private fun statCard(
        emoji: String, name: String, accent: Int
    ): Pair<LinearLayout, TextView> {
        val card = card(12)
        (card.layoutParams as LinearLayout.LayoutParams).bottomMargin = 0
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.addView(text(emoji, 20f, INK).apply { gravity = Gravity.CENTER })
        val count = text("0", 28f, accent, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(2))
        }
        card.addView(count)
        card.addView(caption(name).apply { gravity = Gravity.CENTER })
        card.addView(caption("of $MAX_MEMBERS").apply { gravity = Gravity.CENTER })
        return card to count
    }

    private fun showDashboard() {
        content.removeAllViews()
        content.addView(header("Dashboard", "All 9 members, one day at a glance"))
        content.addView(dateCard(dashDate) { date ->
            dashDate = date
            showDashboard()
        })

        content.addView(sectionLabel("TOTAL MEALS"))
        val stats = row()
        stats.gravity = Gravity.TOP
        val counts = HashMap<String, TextView>()
        val specs = listOf(
            Triple("morning", "🌅", "Morning"),
            Triple("lunch", "🍛", "Lunch"),
            Triple("dinner", "🌙", "Dinner")
        )
        for ((index, spec) in specs.withIndex()) {
            val (cardView, count) = statCard(
                spec.second, spec.third, if (index == 1) TEAL_DARK else PURPLE
            )
            counts[spec.first] = count
            val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (index > 0) params.leftMargin = dp(10)
            stats.addView(cardView, params)
        }
        stats.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
        content.addView(stats)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = brandedGlassBg(Color.argb(175, 8, 92, 67), Color.argb(150, 11, 107, 79), 20)
            elevation = dp(2).toFloat()
            setPadding(dp(20), dp(18), dp(20), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        hero.addView(text("🧺  Total Bazar", 14f, Color.WHITE, bold = true))
        val bazarValue = text(money(0.0), 30f, Color.WHITE, bold = true)
            .apply { setPadding(0, dp(6), 0, dp(2)) }
        hero.addView(bazarValue)
        hero.addView(
            text(
                "Submitted by all members on this date",
                13f, Color.argb(235, 255, 255, 255)
            )
        )
        content.addView(hero)

        val dateStr = dashDate.toString()
        var morning = 0; var lunch = 0; var dinner = 0; var bazarTotal = 0.0
        async("Loading…", work = {
            val meals = Supabase.getArray("meals?select=*&meal_date=eq.$dateStr")
            for (i in 0 until meals.length()) {
                val m = meals.getJSONObject(i)
                if (m.optBoolean("morning")) morning++
                if (m.optBoolean("lunch")) lunch++
                if (m.optBoolean("dinner")) dinner++
            }
            val bazar = Supabase.getArray("bazar_entries?select=total&bazar_date=eq.$dateStr")
            for (i in 0 until bazar.length()) {
                bazarTotal += bazar.getJSONObject(i).optDouble("total", 0.0)
            }
        }, done = {
            counts["morning"]?.text = morning.toString()
            counts["lunch"]?.text = lunch.toString()
            counts["dinner"]?.text = dinner.toString()
            bazarValue.text = money(bazarTotal)
        })
    }

    // ---------------- Monthly data + calculations ----------------

    private fun fetchMonth(month: YearMonth): MonthData {
        val start = month.atDay(1).toString()
        val end = month.plusMonths(1).atDay(1).toString()

        val membersJson = Supabase.rpcArray("list_members")
        val members = (0 until membersJson.length()).map { i ->
            val m = membersJson.getJSONObject(i)
            Member(m.optString("id"), m.optString("name"))
        }

        val mealsBy = HashMap<String, Double>()
        val meals = Supabase.getArray(
            "meals?select=*&meal_date=gte.$start&meal_date=lt.$end"
        )
        for (i in 0 until meals.length()) {
            val m = meals.getJSONObject(i)
            var v = 0.0
            if (m.optBoolean("morning")) v += 0.5
            if (m.optBoolean("lunch")) v += 1.0
            if (m.optBoolean("dinner")) v += 1.0
            val id = m.optString("member_id")
            mealsBy[id] = (mealsBy[id] ?: 0.0) + v
        }

        val bazarBy = HashMap<String, Double>()
        val bazar = Supabase.getArray(
            "bazar_entries?select=member_id,total&bazar_date=gte.$start&bazar_date=lt.$end"
        )
        for (i in 0 until bazar.length()) {
            val b = bazar.getJSONObject(i)
            val id = b.optString("member_id")
            bazarBy[id] = (bazarBy[id] ?: 0.0) + b.optDouble("total", 0.0)
        }

        val totalMeals = mealsBy.values.sum()
        val totalBazar = bazarBy.values.sum()
        val rate = if (totalMeals > 0) totalBazar / totalMeals else 0.0
        return MonthData(members, mealsBy, bazarBy, totalMeals, totalBazar, rate)
    }

    /** Month picker card: Monthly chip + ◀ Month Year ▶. */
    private fun monthCard(month: YearMonth, onChange: (YearMonth) -> Unit): LinearLayout {
        val card = card()
        val r = row()
        r.addView(chip("Monthly", TEAL, Color.WHITE))
        val picker = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun arrow(value: String, delta: Long): Button = Button(this).apply {
            text = value
            textSize = 15f
            typeface = tiroBold
            setTextColor(BLUE)
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            background = chipGlassBg(12)
            foreground = rippleFg(12)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setPadding(0, 0, 0, 0)
            setOnClickListener { onChange(month.plusMonths(delta)) }
        }
        picker.addView(arrow("◀", -1))
        picker.addView(text(
            month.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)),
            16f, INK, bold = true
        ).apply {
            gravity = Gravity.CENTER
            setPadding(dp(6), 0, dp(6), 0)
            minWidth = dp(80)
        })
        picker.addView(arrow("▶", 1))
        r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        r.addView(picker)
        card.addView(r)
        return card
    }

    private fun cell(
        value: String, bold: Boolean = false, header: Boolean = false,
        alignEnd: Boolean = false, zebra: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = 14f
        typeface = tiro(bold = bold || header)
        setTextColor(
            when {
                header -> PURPLE
                bold -> INK
                else -> Color.parseColor("#33415C")
            }
        )
        gravity = if (alignEnd) Gravity.END else Gravity.START
        setPadding(dp(10), dp(9), dp(10), dp(9))
        includeFontPadding = true // Bangla matra/conjuncts clip without it
        if (header) setBackgroundColor(Color.argb(26, 122, 63, 242))
        else if (zebra) setBackgroundColor(Color.argb(18, 255, 255, 255))
    }

    private fun tableCard(table: TableLayout, scrollable: Boolean = false): LinearLayout {
        val card = card(8)
        if (scrollable) {
            val scroll = HorizontalScrollView(this)
            scroll.isHorizontalScrollBarEnabled = false
            scroll.isHorizontalFadingEdgeEnabled = true
            scroll.setFadingEdgeLength(dp(24))
            scroll.addView(table)
            card.addView(scroll)
        } else {
            table.isStretchAllColumns = true
            card.addView(table)
        }
        return card
    }

    // ---------------- Full Sheet ----------------

    private fun showFullSheet() {
        content.removeAllViews()
        content.addView(header("Full Sheet", "Monthly meals and the full report"))
        content.addView(monthCard(fullMonth) { month ->
            fullMonth = month
            showFullSheet()
        })

        content.addView(sectionLabel("MEALS BY MEMBER"))
        val mainTable = TableLayout(this)
        content.addView(tableCard(mainTable))
        content.addView(sectionLabel("MONTHLY REPORT"))
        val reportTable = TableLayout(this)
        content.addView(tableCard(reportTable, scrollable = true))
        val reportNote = caption("")
        reportNote.setPadding(dp(2), 0, dp(2), 0)
        content.addView(reportNote)

        var data: MonthData? = null
        async("Loading…", work = {
            data = fetchMonth(fullMonth)
        }, done = {
            val d = data ?: return@async
            // Main table: 9 rows x 2 columns, left-aligned (per UI sheet).
            mainTable.removeAllViews()
            mainTable.addView(TableRow(this).apply {
                addView(cell("Name", header = true))
                addView(cell("Meal", header = true, alignEnd = true))
            })
            for (i in 0 until MAX_MEMBERS) {
                val member = d.members.getOrNull(i)
                val zebra = i % 2 == 1
                mainTable.addView(TableRow(this).apply {
                    addView(cell(member?.name ?: "—", bold = true, zebra = zebra))
                    addView(
                        cell(
                            if (member != null)
                                mealFmt(d.mealsByMember[member.id] ?: 0.0)
                            else "—",
                            alignEnd = true, zebra = zebra
                        )
                    )
                })
            }
            mainTable.addView(TableRow(this).apply {
                addView(cell("মোট (Total)", bold = true, header = true))
                addView(
                    cell(mealFmt(d.totalMeals), bold = true, header = true, alignEnd = true)
                )
            })

            // Monthly report following No.xlsx (Bangla, 7 columns).
            reportTable.removeAllViews()
            val headers = listOf(
                "নাম", "মিল", "বাজার", "খাবার খরচ",
                "অতিরিক্ত সহ খাবার খরচ", "মেস থেকে পাবে", "মেসকে দিবে"
            )
            reportTable.addView(TableRow(this).apply {
                headers.forEachIndexed { index, h ->
                    addView(cell(h, header = true, alignEnd = index > 0))
                }
            })
            for ((index, member) in d.members.withIndex()) {
                val meals = d.mealsByMember[member.id] ?: 0.0
                val bazar = d.bazarByMember[member.id] ?: 0.0
                val food = meals * d.mealRate
                val foodExtra = food + EXTRA_SHARE
                val balance = bazar - foodExtra
                val zebra = index % 2 == 1
                reportTable.addView(TableRow(this).apply {
                    addView(cell(member.name, bold = true, zebra = zebra))
                    addView(cell(mealFmt(meals), alignEnd = true, zebra = zebra))
                    addView(cell(money(bazar), alignEnd = true, zebra = zebra))
                    addView(cell(money(food), alignEnd = true, zebra = zebra))
                    addView(cell(money(foodExtra), alignEnd = true, zebra = zebra))
                    addView(
                        cell(
                            if (balance > 0) money(balance) else "",
                            alignEnd = true, zebra = zebra
                        )
                    )
                    addView(
                        cell(
                            if (balance < 0) money(-balance) else "",
                            alignEnd = true, zebra = zebra
                        )
                    )
                })
            }
            reportTable.addView(TableRow(this).apply {
                addView(cell("মোট", bold = true, header = true))
                addView(cell(mealFmt(d.totalMeals), bold = true, header = true, alignEnd = true))
                addView(cell(money(d.totalBazar), bold = true, header = true, alignEnd = true))
                addView(cell("", header = true)); addView(cell("", header = true))
                addView(cell("", header = true)); addView(cell("", header = true))
            })
            reportNote.text =
                "মিল রেট (meal rate) = ${money(d.mealRate)}  •  " +
                    "অতিরিক্ত (extra) fixed ${money(EXTRA_TOTAL)}/month, " +
                    "${money(EXTRA_SHARE)} per member."
        })
    }

    // ---------------- Summary ----------------

    private fun summaryStat(
        emoji: String, name: String, accent: Int
    ): Pair<LinearLayout, TextView> {
        val card = card()
        (card.layoutParams as LinearLayout.LayoutParams).bottomMargin = 0
        card.addView(caption("$emoji  $name"))
        val value = text("0", 24f, accent, bold = true)
            .apply { setPadding(0, dp(6), 0, 0) }
        card.addView(value)
        return card to value
    }

    private fun showSummary() {
        content.removeAllViews()
        content.addView(header("Summary", "Your month, settled clearly"))
        content.addView(monthCard(sumMonth) { month ->
            sumMonth = month
            showSummary()
        })

        val grid = row()
        grid.gravity = Gravity.TOP
        val (mealCard, mealValue) = summaryStat("🍽", "Total meal", PURPLE)
        val (rateCard, rateValue) = summaryStat("⚖", "Meal rate", TEAL_DARK)
        grid.addView(
            mealCard,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        grid.addView(
            rateCard,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = dp(10) }
        )
        grid.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
        content.addView(grid)

        val (bazarCard, bazarValue) = summaryStat("🧺", "Total Bazar (mine)", INK)
        (bazarCard.layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(12)
        content.addView(bazarCard)

        // Due hero: red when I owe the mess, green when the mess owes me.
        val dueHero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassBg(20)
            elevation = dp(3).toFloat()
            setPadding(dp(20), dp(18), dp(20), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val dueTitle = text("My Due", 14f, MUTED, bold = true)
        val dueAmount = text(money(0.0), 32f, INK, bold = true)
            .apply { setPadding(0, dp(6), 0, dp(2)) }
        val dueSub = caption("Settling this month…")
        dueHero.addView(dueTitle)
        dueHero.addView(dueAmount)
        dueHero.addView(dueSub)
        content.addView(dueHero)

        val sumNote = caption("")
        sumNote.setPadding(dp(2), 0, dp(2), dp(12))
        content.addView(sumNote)
        content.addView(updateCard())

        var data: MonthData? = null
        async("Loading…", work = {
            data = fetchMonth(sumMonth)
        }, done = {
            val d = data ?: return@async
            val myMeals = d.mealsByMember[memberId] ?: 0.0
            val myBazar = d.bazarByMember[memberId] ?: 0.0
            val myCost = myMeals * d.mealRate + EXTRA_SHARE
            val balance = myBazar - myCost
            mealValue.text = mealFmt(myMeals)
            rateValue.text = money(d.mealRate)
            bazarValue.text = money(myBazar)
            when {
                balance < 0 -> {
                    dueHero.background = GlassDrawable(
                        resources.displayMetrics.density, 20, 1,
                        Color.argb(52, 220, 80, 70), Color.argb(34, 220, 80, 70)
                    )
                    dueTitle.text = "🔴  My Due — pay to mess"
                    dueTitle.setTextColor(RED)
                    dueAmount.text = money(-balance)
                    dueAmount.setTextColor(RED)
                    dueSub.text = "Due to Me: ${money(0.0)}"
                }
                balance > 0 -> {
                    dueHero.background = GlassDrawable(
                        resources.displayMetrics.density, 20, 1,
                        Color.argb(52, 47, 171, 131), Color.argb(34, 47, 171, 131)
                    )
                    dueTitle.text = "🟢  Due to Me — mess pays you"
                    dueTitle.setTextColor(TEAL_DARK)
                    dueAmount.text = money(balance)
                    dueAmount.setTextColor(TEAL_DARK)
                    dueSub.text = "My Due: ${money(0.0)}"
                }
                else -> {
                    dueHero.background = glassBg(20)
                    dueTitle.text = "✓  Settled — nothing due"
                    dueTitle.setTextColor(PURPLE)
                    dueAmount.text = money(0.0)
                    dueAmount.setTextColor(INK)
                    dueSub.text = "My Due: ${money(0.0)}  •  Due to Me: ${money(0.0)}"
                }
            }
            sumNote.text =
                "Your cost this month: ${mealFmt(myMeals)} meals × ${money(d.mealRate)} " +
                    "+ extra share ${money(EXTRA_SHARE)} = ${money(myCost)}. " +
                    "Extra is fixed ${money(EXTRA_TOTAL)}/month for the mess, " +
                    "same share for everyone."
        })
    }

    /**
     * Liquid Glass drawable — technique adapted from
     * stormaref/LiquidGlassSkill (MIT), no code copied. Two-layer model:
     * this drawable is only tint + rim over the ambient mesh backdrop;
     * colour arrives from behind, the tint itself stays colorless.
     *
     * Rim = three inset highlights (top white 55%, hairline white 12%,
     * bottom white 6%) + dark hairline border rgba(30,33,45,0.12).
     * Refraction is simulated: a bright 1-2dp lens band just inside the
     * rim with a violet->cyan fringe, corner-boost brightening, a
     * diagonal specular sheen, and a faint inner shadow opposite the
     * light. There is no live backdrop displacement (not safely available
     * to programmatic Views on minSdk 26) — stated honestly, no hacks.
     */
    class GlassDrawable(
        private val density: Float,
        radiusDp: Int,
        private val tier: Int,
        private val tintFrom: Int? = null,
        private val tintTo: Int? = null
    ) : Drawable() {
        private val radius = radiusDp * density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var alphaScale = 255
        private var tintFilter: android.graphics.ColorFilter? = null
        // Cached shaders: recreated only when bounds/alpha change, not per draw.
        private var cachedW = -1
        private var cachedH = -1
        private var cachedAlpha = -1
        private var tintShader: LinearGradient? = null
        private var sheenShader: LinearGradient? = null
        private var innerShadowShader: LinearGradient? = null
        private var lensShader: LinearGradient? = null

        private fun scaled(color: Int): Int =
            Color.argb(
                Color.alpha(color) * alphaScale / 255,
                Color.red(color), Color.green(color), Color.blue(color)
            )

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() == 0 || b.height() == 0) return
            val rect = RectF(
                b.left + 0.5f * density, b.top + 0.5f * density,
                b.right - 0.5f * density, b.bottom - 0.5f * density
            )
            val r = minOf(radius, minOf(rect.width(), rect.height()) / 2f)
            val path = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }

            // --- Tint layer (colorless unless branded override) ---
            val from: Int
            val to: Int
            when {
                tintFrom != null && tintTo != null -> { from = tintFrom; to = tintTo }
                tier == 2 -> { // modal: frost wash ~44% white over tint
                    from = Color.argb(150, 255, 255, 255)
                    to = Color.argb(128, 242, 243, 247)
                }
                tier == 0 -> { // chip: low alpha, rim top only
                    from = Color.argb(40, 255, 255, 255)
                    to = Color.argb(26, 242, 243, 247)
                }
                else -> { // panel: white -> 70% gray at ~13% (see glassBg note)
                    from = Color.argb(34, 255, 255, 255)
                    to = Color.argb(24, 178, 182, 191)
                }
            }
            if (cachedW != b.width() || cachedH != b.height() ||
                cachedAlpha != alphaScale
            ) {
                cachedW = b.width(); cachedH = b.height(); cachedAlpha = alphaScale
                tintShader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    scaled(from), scaled(to), Shader.TileMode.CLAMP
                )
                // Very faint top light only — no diagonal sheen stripes.
                sheenShader = LinearGradient(
                    rect.left, rect.top, rect.left, rect.top + rect.height() * 0.45f,
                    intArrayOf(
                        scaled(Color.argb(18, 255, 255, 255)),
                        scaled(Color.argb(0, 255, 255, 255))
                    ),
                    null, Shader.TileMode.CLAMP
                )
                innerShadowShader = LinearGradient(
                    rect.left, rect.bottom - 10f * density,
                    rect.left, rect.bottom,
                    intArrayOf(
                        scaled(Color.argb(0, 30, 33, 45)),
                        scaled(Color.argb(14, 30, 33, 45))
                    ),
                    null, Shader.TileMode.CLAMP
                )
                lensShader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(
                        scaled(Color.argb(36, 167, 139, 250)),
                        scaled(Color.argb(30, 255, 255, 255)),
                        scaled(Color.argb(36, 103, 232, 249))
                    ),
                    null, Shader.TileMode.CLAMP
                )
            }
            paint.colorFilter = tintFilter
            paint.style = Paint.Style.FILL
            paint.shader = tintShader
            canvas.drawPath(path, paint)
            paint.shader = null

            canvas.save()
            canvas.clipPath(path)
            paint.shader = sheenShader
            canvas.drawRect(rect, paint)
            paint.shader = innerShadowShader
            canvas.drawRect(rect, paint)
            paint.shader = null
            canvas.restore()

            // --- Simulated refraction lens band inside the rim ---
            val bandInset = 2.2f * density
            val bandRect = RectF(
                rect.left + bandInset, rect.top + bandInset,
                rect.right - bandInset, rect.bottom - bandInset
            )
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * density
            paint.shader = lensShader
            canvas.drawRoundRect(
                bandRect, maxOf(0f, r - bandInset), maxOf(0f, r - bandInset), paint
            )
            paint.shader = null

            // Corner boost: brighter lensing where curvature is highest.
            paint.color = scaled(Color.argb(70, 255, 255, 255))
            paint.strokeWidth = 1.6f * density
            paint.strokeCap = Paint.Cap.ROUND
            val cr = r
            if (cr > 4f * density) {
                canvas.drawArc(
                    RectF(rect.left, rect.top, rect.left + 2 * cr, rect.top + 2 * cr),
                    180f, 70f, false, paint
                )
                canvas.drawArc(
                    RectF(rect.right - 2 * cr, rect.top, rect.right, rect.top + 2 * cr),
                    290f, 70f, false, paint
                )
            }
            paint.strokeCap = Paint.Cap.BUTT

            // --- Three-part rim highlights ---
            // 1) Top inset highlight, white 55%.
            paint.color = scaled(Color.argb(115, 255, 255, 255))
            paint.strokeWidth = 1f * density
            val topInset = 1f * density
            if (r > topInset) {
                canvas.drawArc(
                    RectF(
                        rect.left + topInset, rect.top + topInset,
                        rect.left + topInset + 2 * (r - topInset),
                        rect.top + topInset + 2 * (r - topInset)
                    ),
                    180f, 90f, false, paint
                )
                canvas.drawArc(
                    RectF(
                        rect.right - topInset - 2 * (r - topInset),
                        rect.top + topInset,
                        rect.right - topInset,
                        rect.top + topInset + 2 * (r - topInset)
                    ),
                    270f, 90f, false, paint
                )
            }
            canvas.drawLine(
                rect.left + r, rect.top + topInset,
                rect.right - r, rect.top + topInset, paint
            )
            // 2) Hairline inset, white 12%, all around.
            paint.color = scaled(Color.argb(31, 255, 255, 255))
            val hairInset = 1.8f * density
            canvas.drawRoundRect(
                RectF(
                    rect.left + hairInset, rect.top + hairInset,
                    rect.right - hairInset, rect.bottom - hairInset
                ),
                maxOf(0f, r - hairInset), maxOf(0f, r - hairInset), paint
            )
            // 3) Bottom inset highlight, white 6%.
            paint.color = scaled(Color.argb(15, 255, 255, 255))
            if (r > topInset) {
                canvas.drawArc(
                    RectF(
                        rect.left + topInset,
                        rect.bottom - topInset - 2 * (r - topInset),
                        rect.left + topInset + 2 * (r - topInset),
                        rect.bottom - topInset
                    ),
                    90f, 90f, false, paint
                )
                canvas.drawArc(
                    RectF(
                        rect.right - topInset - 2 * (r - topInset),
                        rect.bottom - topInset - 2 * (r - topInset),
                        rect.right - topInset, rect.bottom - topInset
                    ),
                    0f, 90f, false, paint
                )
            }
            canvas.drawLine(
                rect.left + r, rect.bottom - topInset,
                rect.right - r, rect.bottom - topInset, paint
            )

            // Dark hairline border rgba(30,33,45,0.12).
            paint.color = scaled(Color.argb(31, 30, 33, 45))
            paint.strokeWidth = 1f * density
            canvas.drawRoundRect(rect, r, r, paint)
            paint.style = Paint.Style.FILL
            paint.colorFilter = null
        }

        override fun setAlpha(alpha: Int) { alphaScale = alpha; invalidateSelf() }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            tintFilter = colorFilter; invalidateSelf()
        }
        /** Rounded outline so elevation shadows follow the glass corners. */
        override fun getOutline(outline: Outline) {
            val b = bounds
            if (b.width() == 0 || b.height() == 0) return
            val r = minOf(radius, minOf(b.width(), b.height()) / 2f)
            outline.setRoundRect(b, r)
            outline.alpha = 1f
        }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * Ambient mesh backdrop — built FIRST, before any glass (Liquid Glass
     * rule 1). Uneven, off-centre violet/pink/cyan/teal radial glows over a
     * light lavender-gray page, strong enough that colorless panels pick
     * up hue from behind. With no panels it must still look deliberate.
     */
    class GlassBackgroundView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var cachedW = 0
        private var cachedH = 0
        private var shaders: List<Shader> = emptyList()
        private var circles: List<FloatArray> = emptyList()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            cachedW = w; cachedH = h
            if (w == 0 || h == 0) { shaders = emptyList(); return }
            val wf = w.toFloat(); val hf = h.toFloat()
            fun glow(cx: Float, cy: Float, r: Float, color: Int): Pair<Shader, FloatArray> =
                RadialGradient(
                    cx, cy, r,
                    intArrayOf(
                        color,
                        Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))
                    ),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                ) to floatArrayOf(cx, cy, r)
            // Reference-level subtlety: violet ~20%, pink ~16%, cyan ~14%
            // over light gray-lavender — calm pastel, uneven but quiet.
            val glows = listOf(
                glow(wf * 0.05f, hf * 0.04f, wf * 1.15f, Color.argb(51, 139, 92, 246)),
                glow(wf * 1.05f, hf * 0.26f, wf * 0.95f, Color.argb(41, 236, 72, 153)),
                glow(wf * 0.85f, hf * 0.58f, wf * 0.85f, Color.argb(36, 6, 182, 212)),
                glow(wf * 0.0f, hf * 0.78f, wf * 1.0f, Color.argb(36, 20, 184, 166)),
                glow(wf * 0.75f, hf * 1.05f, wf * 1.0f, Color.argb(31, 99, 102, 241))
            )
            shaders = listOf(
                LinearGradient(
                    0f, 0f, wf * 0.7f, hf,
                    intArrayOf(
                        Color.parseColor("#E8EAF2"),
                        Color.parseColor("#EDEAF4"),
                        Color.parseColor("#E7F0EE")
                    ),
                    null, Shader.TileMode.CLAMP
                )
            ) + glows.map { it.first }
            circles = glows.map { it.second }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width == 0 || height == 0 || shaders.isEmpty()) return
            paint.shader = shaders[0]
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            for (i in circles.indices) {
                paint.shader = shaders[i + 1]
                val c = circles[i]
                canvas.drawCircle(c[0], c[1], c[2], paint)
            }
            paint.shader = null
        }
    }

    // ---------- Bottom nav: reference-style travelling notch ----------
    // White bar whose top edge dips in a smooth concave semicircular notch
    // at the active menu. The purple active circle sits raised inside the
    // notch (white icon, green U-arc segment underneath — Mr. S's signature
    // half-circle check). Inactive menus are simple steel-blue outline icons
    // on the white bar. On switching, notch + circle glide horizontally to
    // the new menu with a soft overshoot settle.

    class BottomNavView(
        context: Context,
        private val onSelect: (Int) -> Unit
    ) : View(context) {
        private val labels = listOf("My Sheet", "Dashboard", "Full Sheet", "Summary")
        private val iconRes = listOf(
            R.drawable.ic_nav_my_sheet,
            R.drawable.ic_nav_dashboard,
            R.drawable.ic_nav_full_sheet,
            R.drawable.ic_nav_summary
        )
        private val icons = iconRes.map { context.getDrawable(it)?.mutate() }
        // Tiro Bangla labels (whole-app typeface); bold is synthetic.
        private val tiroRegular: Typeface =
            MainActivity.loadTiro(context, italic = false)
        private val tiroBold: Typeface =
            Typeface.create(tiroRegular, Typeface.BOLD)

        var active: Int = 0
            set(value) {
                contentDescription = "Bottom navigation, ${labels[value]} selected"
                if (field == value && animator == null) return
                field = value
                if (width == 0) {
                    activeFraction = value.toFloat()
                    return
                }
                // Retarget from wherever the notch currently is, so rapid
                // taps glide smoothly instead of jumping. Listeners are
                // removed BEFORE cancel: cancel() fires onAnimationEnd,
                // whose snap-to-target would otherwise jump the notch.
                animator?.removeAllUpdateListeners()
                animator?.removeAllListeners()
                animator?.cancel()
                val generation = ++animGeneration
                animator = ValueAnimator.ofFloat(activeFraction, value.toFloat()).apply {
                    duration = 380
                    interpolator = OvershootInterpolator(0.6f)
                    addUpdateListener {
                        activeFraction = it.animatedValue as Float
                        invalidate()
                    }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            if (generation != animGeneration) return
                            activeFraction = value.toFloat()
                            animator = null
                            invalidate()
                        }
                    })
                    start()
                }
                invalidate()
            }

        /** Animated notch/circle position in item units (0f..3f). */
        private var activeFraction: Float = 0f
        private var animator: ValueAnimator? = null
        private var animGeneration = 0
        private var pressedIndex = -1

        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            // Menu-tier frost: heavier white wash so scrolling content
            // under the bar never fights the icons/labels.
            color = Color.argb(178, 250, 251, 253)
        }
        private val barBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(31, 30, 33, 45) // dark hairline
            style = Paint.Style.STROKE
        }
        private val barRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255) // bright top rim on frost
            style = Paint.Style.STROKE
        }
        private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            setShadowLayer(10f, 0f, 4f, Color.argb(70, 89, 41, 198))
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GREEN
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        private val barPath = Path()
        private val barClipPath = Path()
        private val barShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(178, 250, 251, 253)
            setShadowLayer(18f, 0f, 6f, Color.argb(26, 30, 33, 45))
        }

        init {
            isClickable = true
            isFocusable = true
            // Shadow layers on paths need a software layer.
            setLayerType(LAYER_TYPE_SOFTWARE, null)
            contentDescription = "Bottom navigation, My Sheet selected"
        }

        private fun dp(v: Int): Float = v * resources.displayMetrics.density
        private fun dpF(v: Float): Float = v * resources.displayMetrics.density

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (animator == null) activeFraction = active.toFloat()
        }

        override fun onDetachedFromWindow() {
            animator?.removeAllUpdateListeners()
            animator?.removeAllListeners()
            animator?.cancel()
            animator = null
            animGeneration++
            activeFraction = active.toFloat()
            pressedIndex = -1
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w == 0f) return
            val cellW = w / 4f
            // Clamp overshoot at edge menus so notch/circle never leave bar.
            val drawnFraction = activeFraction.coerceIn(0f, 3f)
            val activeX = cellW * (drawnFraction + 0.5f)

            // Geometry: bar inset 6dp so its shadow isn't clipped by the
            // view bounds; raised circle (r 26dp, centre 31dp) in notch.
            // Notch half-width fits the cell: at 320dp wide the old fixed
            // 48dp overflowed the bar edge by 12dp at edge menus.
            val barLeft = dp(6)
            val barRight = w - dp(6)
            val barBottom = h - dp(6)
            val barTop = dp(29)
            val corner = dp(24)
            val notchHalf = minOf(dp(46), cellW / 2f - dp(3))
            val notchDepth = dp(24)

            // Bar outline with smooth concave bezier notch at activeX.
            // Bar shape clipped to its rounded rect: at edge menus the
            // notch merges into the corner instead of folding the path.
            barPath.reset()
            barPath.moveTo(barLeft, barBottom)
            barPath.lineTo(barLeft, barTop)
            barPath.lineTo(activeX - notchHalf, barTop)
            barPath.cubicTo(
                activeX - notchHalf * 0.58f, barTop,
                activeX - notchHalf * 0.42f, barTop + notchDepth,
                activeX, barTop + notchDepth
            )
            barPath.cubicTo(
                activeX + notchHalf * 0.42f, barTop + notchDepth,
                activeX + notchHalf * 0.58f, barTop,
                activeX + notchHalf, barTop
            )
            barPath.lineTo(barRight, barTop)
            barPath.lineTo(barRight, barBottom)
            barPath.close()
            barClipPath.reset()
            barClipPath.addRoundRect(
                RectF(barLeft, barTop, barRight, barBottom),
                corner, corner, Path.Direction.CW
            )
            canvas.drawPath(barPath, barShadowPaint) // shadow, unclipped
            canvas.save()
            canvas.clipPath(barClipPath)
            canvas.drawPath(barPath, barPaint)
            // Rim highlight along the top/notch edge, then hairline border.
            canvas.save()
            canvas.clipRect(0f, barTop, w, barTop + dp(30))
            barRimPaint.strokeWidth = dp(1)
            canvas.drawPath(barPath, barRimPaint)
            canvas.restore()
            barBorderPaint.strokeWidth = dp(1)
            canvas.drawPath(barPath, barBorderPaint)
            canvas.restore()

            val iconY = barTop + dp(24)
            if (pressedIndex in 0..3) {
                val px = cellW * (pressedIndex + 0.5f)
                val pressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(26, 89, 41, 198)
                }
                canvas.drawCircle(px, iconY, dp(22), pressPaint)
            }
            // Inactive outline icons + labels. An icon fades out as the
            // travelling circle approaches it and fades back as it leaves.
            for (i in 0 until 4) {
                val cx = cellW * (i + 0.5f)
                val dist = kotlin.math.abs(i - drawnFraction)
                val iconAlpha = (dist * 1.5f).coerceIn(0f, 1f)
                if (iconAlpha > 0.03f) {
                    val icon = icons[i]
                    if (icon != null) {
                        val half = dp(11).toInt()
                        icon.setTint(BLUE)
                        icon.alpha = (255 * iconAlpha).toInt()
                        icon.setBounds(
                            (cx - half).toInt(), (iconY - half).toInt(),
                            (cx + half).toInt(), (iconY + half).toInt()
                        )
                        icon.draw(canvas)
                        icon.alpha = 255
                    }
                }
                val isActive = i == active
                // Labels in sp (respect font scale), shrunk to fit the cell.
                labelPaint.textSize = 10f * resources.displayMetrics.scaledDensity
                labelPaint.typeface = if (isActive) tiroBold else tiroRegular
                val labelW = labelPaint.measureText(labels[i])
                val maxLabelW = cellW - dp(6)
                if (labelW > maxLabelW) {
                    labelPaint.textSize *= maxLabelW / labelW
                }
                labelPaint.color = if (isActive) PURPLE else MUTED
                canvas.drawText(labels[i], cx, barBottom - dp(9), labelPaint)
            }

            // Raised active circle travelling with the notch.
            val cy = dp(31)
            // Pop from distance-to-target: smooth even on rapid retarget.
            val settle = 1f - minOf(1f, kotlin.math.abs(active - drawnFraction))
            val pop = 0.94f + 0.06f * settle
            val radius = dpF(26f * pop)
            circlePaint.shader = LinearGradient(
                activeX - radius, cy - radius, activeX + radius, cy + radius,
                Color.argb(235, 106, 54, 214), Color.argb(235, 74, 31, 168),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(activeX, cy, radius, circlePaint)
            circlePaint.shader = null
            // Glossy glass highlight on the active circle.
            val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(56, 255, 255, 255)
            }
            canvas.drawOval(
                RectF(
                    activeX - radius * 0.62f, cy - radius * 0.88f,
                    activeX + radius * 0.30f, cy - radius * 0.18f
                ),
                glossPaint
            )

            // Green U-arc segment under the circle, inside the notch —
            // the half-circular check from Mr. S's original sheet.
            arcPaint.strokeWidth = dp(4)
            val arcR = radius + dp(5)
            canvas.drawArc(
                RectF(activeX - arcR, cy - arcR, activeX + arcR, cy + arcR),
                32f, 116f, false, arcPaint
            )

            // Active menu icon, white, with a small pop as it settles.
            val activeIcon = icons[active]
            if (activeIcon != null) {
                val half = (dp(12) * pop).toInt()
                activeIcon.setTint(Color.WHITE)
                activeIcon.alpha = 255
                activeIcon.setBounds(
                    (activeX - half).toInt(), (cy - half).toInt(),
                    (activeX + half).toInt(), (cy + half).toInt()
                )
                activeIcon.draw(canvas)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (width == 0) return super.onTouchEvent(event)
            // Whole quarter-width x full-height cell is the touch target
            // (well over 48dp on any phone).
            val index = (event.x / width * 4).toInt().coerceIn(0, 3)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    pressedIndex = index
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val target = pressedIndex
                    if (target in 0..3 && index == target) {
                        performClick() // selects pressedIndex
                    }
                    pressedIndex = -1
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    pressedIndex = -1
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun performClick(): Boolean {
            super.performClick()
            // Accessibility activation (TalkBack double-tap) has no touch
            // coordinates: advance to the next menu so it always works.
            onSelect(if (pressedIndex in 0..3) pressedIndex else (active + 1) % 4)
            return true
        }
    }

}
