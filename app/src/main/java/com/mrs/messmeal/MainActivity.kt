package com.mrs.messmeal

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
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
 * UI follows Mr. S's sheet: purple pill headers, teal pills, steel-blue
 * bold labels, thick black square boxes, grey dot nav with green U-arc.
 */
class MainActivity : Activity() {

    companion object {
        val PURPLE = Color.parseColor("#5929C6")
        val TEAL = Color.parseColor("#2FAB83")
        val MINT = Color.parseColor("#1FE0B0")
        val BLUE = Color.parseColor("#2060A0")
        val GREEN = Color.parseColor("#00D400")
        val CHECK_GREEN = Color.parseColor("#0A9D2E")
        const val EXTRA_TOTAL = 3680.0          // fixed every month: 3500 + 180
        const val EXTRA_SHARE = EXTRA_TOTAL / 9 // 408.888..., same for everyone
        const val MAX_MEMBERS = 9
        const val APP_VERSION = "1.1.0"
        const val GITHUB_LATEST_RELEASE =
            "https://api.github.com/repos/Ibrahimdalxa/Mess-Meal/releases/latest"
        val DHAKA: ZoneId = ZoneId.of("Asia/Dhaka")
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
    private lateinit var nav: BottomNavView
    private var screen = 0

    private var memberId: String? = null
    private var memberName: String? = null
    private var pinHash: String? = null

    private var myDate: LocalDate = LocalDate.now(ZoneId.of("Asia/Dhaka"))
    private var dashDate: LocalDate = LocalDate.now(ZoneId.of("Asia/Dhaka"))
    private var fullMonth: YearMonth = YearMonth.now(ZoneId.of("Asia/Dhaka"))
    private var sumMonth: YearMonth = YearMonth.now(ZoneId.of("Asia/Dhaka"))

    private var myMorning = false
    private var myLunch = false
    private var myDinner = false
    private var savingMeal = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("session", Context.MODE_PRIVATE)
        memberId = prefs.getString("id", null)
        memberName = prefs.getString("name", null)
        pinHash = prefs.getString("pinHash", null)

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.WHITE)

        val scroll = ScrollView(this)
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(18), dp(14), dp(18), dp(120))
        scroll.addView(content)
        root.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        nav = BottomNavView(this) { index -> showScreen(index) }
        val navParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(92), Gravity.BOTTOM
        )
        navParams.setMargins(dp(10), 0, dp(10), dp(8))
        root.addView(nav, navParams)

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

    /** Run network work off the UI thread with a loading dialog. */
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
                    textSize = 17f
                    setTextColor(BLUE)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(16), 0, 0, 0)
                })
            })
            .setCancelable(false)
            .create()
        dialog.show()
        Thread {
            try {
                work()
                runOnUiThread { dialog.dismiss(); done() }
            } catch (e: Exception) {
                val msg = e.message ?: "Something went wrong."
                runOnUiThread { dialog.dismiss(); fail(msg) }
            }
        }.start()
    }

    // ---------------- UI building blocks (per UI sheet) ----------------

    private fun roundedBg(
        color: Int, radiusDp: Int, strokeDp: Int = 0, strokeColor: Int = Color.BLACK
    ): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
        }

    private fun header(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 24f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(MINT)
        gravity = Gravity.CENTER
        background = roundedBg(PURPLE, 999)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(20) }
    }

    private fun pill(text: String, outline: Boolean = false): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (outline) Color.parseColor("#0B3D2C") else Color.parseColor("#BFF5E2"))
        background = roundedBg(TEAL, 999, if (outline) 4 else 0)
        setPadding(dp(20), dp(7), dp(20), dp(7))
    }

    private fun label(text: String, size: Float = 21f): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(BLUE)
    }

    private fun note(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(Color.parseColor("#5B7D99"))
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10); bottomMargin = dp(10) }
    }

    private fun spacerRow(left: View, right: View): LinearLayout = row().apply {
        addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(right)
    }

    private fun squareBox(
        text: String, textColor: Int, textSize: Float = 34f, locked: Boolean = false
    ): TextView =
        TextView(this).apply {
            this.text = text
            this.textSize = textSize
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (locked) Color.parseColor("#8A8A8A") else textColor)
            gravity = Gravity.CENTER
            background = if (locked) {
                roundedBg(Color.parseColor("#E8E8E8"), 0, 5, Color.parseColor("#9E9E9E"))
            } else {
                roundedBg(Color.WHITE, 0, 5)
            }
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
        }

    private fun bigButton(text: String, bg: Int, fg: Int, outline: Boolean = true): Button =
        Button(this).apply {
            this.text = text
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg)
            isAllCaps = false
            background = roundedBg(bg, if (bg == Color.WHITE) 0 else 999, if (outline) 4 else 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14); bottomMargin = dp(6) }
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

    private fun field(hint: String, numeric: Boolean = false, password: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            background = roundedBg(Color.WHITE, 0, 4)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            inputType = when {
                password -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                numeric -> InputType.TYPE_CLASS_NUMBER
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8); bottomMargin = dp(16) }
        }

    /**
     * Professional date control: Date pill + DD MM YYYY black boxes (UI-sheet look).
     * Tapping the boxes opens a calendar DatePickerDialog; ◀ ▶ step one day.
     * Only real calendar dates can be selected.
     */
    private fun dateRow(initial: LocalDate, onChange: (LocalDate) -> Unit): LinearLayout {
        var current = initial
        val r = row()
        r.addView(pill("Date"))

        fun box(widthDp: Int): TextView = TextView(this).apply {
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            background = roundedBg(Color.WHITE, 0, 4)
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(48)).apply {
                leftMargin = -dp(4)
            }
            setPadding(0, 0, 0, 0)
            isClickable = true
            isFocusable = true
        }
        val dd = box(46)
        val mm = box(46)
        val yyyy = box(70)
        fun paint() {
            dd.text = "%02d".format(current.dayOfMonth)
            mm.text = "%02d".format(current.monthValue)
            yyyy.text = current.year.toString()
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
        dd.setOnClickListener { openPicker() }
        mm.setOnClickListener { openPicker() }
        yyyy.setOnClickListener { openPicker() }

        fun arrow(text: String, delta: Long): Button = Button(this).apply {
            this.text = text
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(BLUE)
            isAllCaps = false
            background = roundedBg(Color.WHITE, 0, 4)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(48))
            setPadding(0, 0, 0, 0)
            setOnClickListener { select(current.plusDays(delta)) }
        }

        val boxes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), 0, dp(4), 0)
        }
        boxes.addView(dd); boxes.addView(mm); boxes.addView(yyyy)
        r.addView(arrow("◀", -1))
        r.addView(boxes)
        r.addView(arrow("▶", 1))
        paint()
        return r
    }

    private fun money(v: Double): String =
        "৳" + String.format(Locale.US, "%,.2f", v)

    private fun mealFmt(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.1f", v)

    // ---------------- Auth ----------------

    private fun showAuth() {
        nav.visibility = View.GONE
        content.removeAllViews()
        content.addView(header("Mess Meal"))

        var tab = "login"
        val tabRow = row()
        val loginTab = Button(this)
        val registerTab = Button(this)
        val nameField = field("Your name")
        val pinField = field("Your PIN (4–8 digits)", password = true)
        val pin2Field = field("Type PIN again", password = true)
        val pin2Label = label("Confirm PIN")
        val memberCount = note("")
        val submit = bigButton("Log in", PURPLE, MINT, outline = false)

        fun styleTabs() {
            for ((btn, key, text) in listOf(
                Triple(loginTab, "login", "Log in"),
                Triple(registerTab, "register", "Register")
            )) {
                btn.text = text
                btn.textSize = 19f
                btn.typeface = Typeface.DEFAULT_BOLD
                btn.isAllCaps = false
                btn.setTextColor(if (tab == key) Color.parseColor("#06382A") else BLUE)
                btn.background = roundedBg(if (tab == key) TEAL else Color.WHITE, 999, 4)
                btn.layoutParams =
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        .apply { leftMargin = dp(4); rightMargin = dp(4) }
            }
            val registering = tab == "register"
            pin2Label.visibility = if (registering) View.VISIBLE else View.GONE
            pin2Field.visibility = if (registering) View.VISIBLE else View.GONE
            submit.text = if (registering) "Register" else "Log in"
        }
        loginTab.setOnClickListener { tab = "login"; styleTabs() }
        registerTab.setOnClickListener { tab = "register"; styleTabs() }
        tabRow.addView(loginTab)
        tabRow.addView(registerTab)
        content.addView(tabRow)

        content.addView(label("Name"))
        content.addView(nameField)
        content.addView(label("PIN"))
        content.addView(pinField)
        content.addView(pin2Label)
        content.addView(pin2Field)
        content.addView(submit)
        content.addView(memberCount)
        content.addView(
            note(
                "For the 9 members of this mess. Register once with your name and a PIN, " +
                    "then log in with the same name and PIN on any phone. " +
                    "Same account works in the web version too."
            )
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
        screen = index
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

    private fun showMySheet() {
        content.removeAllViews()
        content.addView(header("My Sheet"))

        val who = row()
        who.addView(
            label("👤 ${memberName ?: ""}", 18f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        who.addView(Button(this).apply {
            text = "Log out"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PURPLE)
            isAllCaps = false
            background = null
            setOnClickListener { logout() }
        })
        content.addView(who)
        content.addView(updateRow())

        content.addView(dateRow(myDate) { date ->
            myDate = date
            showMySheet()
        })

        // Meal lock: past days are read-only (already saved in the table).
        val mealLocked = myDate.isBefore(todayDhaka())
        // Bazar lock: past months are read-only; running/future months open.
        val bazarLocked = YearMonth.from(myDate)
            .isBefore(YearMonth.now(DHAKA))

        val boxes = HashMap<String, TextView>()
        for ((key, text) in listOf(
            "morning" to "Morning", "lunch" to "Lunch", "dinner" to "Dinner"
        )) {
            val box = squareBox("", CHECK_GREEN, locked = mealLocked)
            box.setOnClickListener {
                if (mealLocked) {
                    toast("🔒 Previous day locked — meals can be changed for today and future days only.")
                } else {
                    toggleMeal(key, boxes)
                }
            }
            boxes[key] = box
            content.addView(spacerRow(label(text), box))
        }
        content.addView(
            note(
                if (mealLocked) {
                    "🔒 Previous day locked. This day is already saved — " +
                        "meals can be checked or unchecked for today and future days only."
                } else {
                    "Tap a box to checkmark your meal. It saves automatically with the date. " +
                        "Morning counts as 0.5 meal, Lunch and Dinner as 1 each."
                }
            )
        )

        val bazarBtn = if (bazarLocked) {
            bigButton(
                "submit bazar list 🔒",
                Color.parseColor("#E8E8E8"), Color.parseColor("#8A8A8A")
            )
        } else {
            bigButton("submit bazar list", Color.WHITE, Color.BLACK)
        }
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
                note(
                    "🔒 Previous month locked. Bazar submission is open for " +
                        "the running month and future months."
                )
            )
        }

        val bazarTitle = label("", 21f)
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
                val entryRow = row()
                entryRow.addView(
                    note("$names  =  ${money(entryTotal)}"),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                val entryId = entry.optString("id")
                if (bazarLocked) {
                    entryRow.addView(label("🔒", 15f))
                } else {
                    entryRow.addView(Button(this).apply {
                        text = "Delete"
                        textSize = 15f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.parseColor("#C0392B"))
                        isAllCaps = false
                        background = null
                        setOnClickListener { deleteBazar(entryId) }
                    })
                }
                bazarList.addView(entryRow)
            }
            bazarTitle.text =
                if (bazarRows.length() > 0) "My Bazar - ${money(total)}" else ""
        })
    }

    private fun paintMealBoxes(boxes: Map<String, TextView>) {
        boxes["morning"]?.text = if (myMorning) "✓" else ""
        boxes["lunch"]?.text = if (myLunch) "✓" else ""
        boxes["dinner"]?.text = if (myDinner) "✓" else ""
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
    }

    /** Bottom-sheet-style bazar dialog: item rows, live total, submit. */
    private fun openBazarSheet() {
        if (YearMonth.from(myDate).isBefore(YearMonth.now(DHAKA))) {
            toast("🔒 Previous month locked — bazar can be submitted for the running month and future months only.")
            return
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
        }
        container.addView(header("Bazar List"))
        val rowsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(rowsBox)
        val totalLabel = label("Total cost - ${money(0.0)}")
        val itemFields = ArrayList<Pair<EditText, EditText>>()

        fun recalc() {
            var total = 0.0
            for ((_, price) in itemFields) {
                total += price.text.toString().toDoubleOrNull() ?: 0.0
            }
            totalLabel.text = "Total cost - ${money(total)}"
        }

        fun addItemRow() {
            val r = row()
            val name = EditText(this).apply {
                hint = "Item name"
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.BLACK)
                background = roundedBg(Color.WHITE, 0, 4)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_CAP_WORDS
            }
            val price = EditText(this).apply {
                hint = "Price"
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.BLACK)
                background = roundedBg(Color.WHITE, 0, 4)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                inputType = InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
            val pair = name to price
            itemFields.add(pair)
            price.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = recalc()
            })
            r.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f)
                .apply { rightMargin = dp(8) })
            r.addView(price, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { rightMargin = dp(8) })
            r.addView(Button(this).apply {
                text = "✕"
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#C0392B"))
                background = roundedBg(Color.WHITE, 0, 4)
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(52))
                setOnClickListener {
                    rowsBox.removeView(r)
                    itemFields.remove(pair)
                    recalc()
                }
            })
            rowsBox.addView(r)
        }
        addItemRow()
        addItemRow()
        addItemRow()

        container.addView(bigButton("+ Add item", Color.WHITE, Color.BLACK).apply {
            setOnClickListener { addItemRow() }
        })
        container.addView(totalLabel)

        val scroll = ScrollView(this)
        scroll.addView(container)

        val dialog = AlertDialog.Builder(this)
            .setView(scroll)
            .setPositiveButton("Submit", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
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
        }
        dialog.show()
    }

    // ---------------- In-app update check (GitHub Releases) ----------------

    /** Version label + "Check for update" button, in UI-sheet style. */
    private fun updateRow(): LinearLayout {
        val r = row()
        r.addView(
            label("Version $APP_VERSION", 16f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        r.addView(Button(this).apply {
            text = "Check for update"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#06382A"))
            isAllCaps = false
            background = roundedBg(TEAL, 999, 4)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setOnClickListener { checkForUpdate() }
        })
        return r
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
                }
                else -> toast("You are on the latest version ✓ ($APP_VERSION)")
            }
        })
    }

    // ---------------- Dashboard ----------------

    private fun showDashboard() {
        content.removeAllViews()
        content.addView(header("Dashboard"))
        content.addView(dateRow(dashDate) { date ->
            dashDate = date
            showDashboard()
        })
        val totalRow = row()
        totalRow.addView(pill("Total", outline = true))
        content.addView(totalRow)

        val boxes = HashMap<String, TextView>()
        for ((key, text) in listOf(
            "morning" to "Morning", "lunch" to "Lunch", "dinner" to "Dinner"
        )) {
            val box = squareBox("0", Color.BLACK, 24f)
            boxes[key] = box
            content.addView(spacerRow(label(text), box))
        }
        val bazarLine = label("Total Bazar - ${money(0.0)}")
        content.addView(bazarLine)
        content.addView(note("Totals of all 9 members for the selected date."))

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
            boxes["morning"]?.text = morning.toString()
            boxes["lunch"]?.text = lunch.toString()
            boxes["dinner"]?.text = dinner.toString()
            bazarLine.text = "Total Bazar - ${money(bazarTotal)}"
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

    /** Monthly pill + ◀ Month Year ▶ picker. */
    private fun monthRow(month: YearMonth, onChange: (YearMonth) -> Unit): LinearLayout {
        val r = row()
        r.addView(pill("Monthly", outline = true))
        val picker = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        fun arrow(text: String, delta: Long): Button = Button(this).apply {
            this.text = text
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(BLUE)
            background = roundedBg(Color.WHITE, 0, 4)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener { onChange(month.plusMonths(delta)) }
        }
        picker.addView(arrow("◀", -1))
        picker.addView(TextView(this).apply {
            text = month.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH))
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
        })
        picker.addView(arrow("▶", 1))
        r.addView(picker)
        return r
    }

    private fun cell(text: String, bold: Boolean = false, purple: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = if (purple) 16f else 17f
            typeface = if (bold || purple) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(if (purple) PURPLE else BLUE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

    private fun tableBox(table: TableLayout): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBg(Color.WHITE, 22, 4)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12); bottomMargin = dp(12) }
        addView(table)
    }

    // ---------------- Full Sheet ----------------

    private fun showFullSheet() {
        content.removeAllViews()
        content.addView(header("Full Sheet"))
        content.addView(monthRow(fullMonth) { month ->
            fullMonth = month
            showFullSheet()
        })

        val mainTable = TableLayout(this)
        val reportTable = TableLayout(this)
        content.addView(tableBox(mainTable))
        content.addView(label("Monthly Report"))
        val reportScroll = HorizontalScrollView(this)
        reportScroll.addView(reportTable)
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.WHITE, 22, 4)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12); bottomMargin = dp(12) }
            addView(reportScroll)
        })
        val reportNote = note("")
        content.addView(reportNote)

        var data: MonthData? = null
        async("Loading…", work = {
            data = fetchMonth(fullMonth)
        }, done = {
            val d = data ?: return@async
            // Main table: 9 rows x 2 columns, left-aligned (per UI sheet).
            mainTable.removeAllViews()
            mainTable.addView(TableRow(this).apply {
                addView(cell("Name", purple = true))
                addView(cell("Meal", purple = true))
            })
            for (i in 0 until MAX_MEMBERS) {
                val member = d.members.getOrNull(i)
                mainTable.addView(TableRow(this).apply {
                    addView(cell(member?.name ?: "—", bold = true))
                    addView(
                        cell(
                            if (member != null)
                                mealFmt(d.mealsByMember[member.id] ?: 0.0)
                            else "—"
                        )
                    )
                })
            }

            // Monthly report following No.xlsx (Bangla, 7 columns).
            reportTable.removeAllViews()
            val headers = listOf(
                "নাম", "মিল", "বাজার", "খাবার খরচ",
                "অতিরিক্ত সহ খাবার খরচ", "মেস থেকে পাবে", "মেসকে দিবে"
            )
            reportTable.addView(TableRow(this).apply {
                headers.forEach { addView(cell(it, purple = true)) }
            })
            for (member in d.members) {
                val meals = d.mealsByMember[member.id] ?: 0.0
                val bazar = d.bazarByMember[member.id] ?: 0.0
                val food = meals * d.mealRate
                val foodExtra = food + EXTRA_SHARE
                val balance = bazar - foodExtra
                reportTable.addView(TableRow(this).apply {
                    addView(cell(member.name, bold = true))
                    addView(cell(mealFmt(meals)))
                    addView(cell(money(bazar)))
                    addView(cell(money(food)))
                    addView(cell(money(foodExtra)))
                    addView(cell(if (balance > 0) money(balance) else ""))
                    addView(cell(if (balance < 0) money(-balance) else ""))
                })
            }
            reportTable.addView(TableRow(this).apply {
                addView(cell("মোট", bold = true))
                addView(cell(mealFmt(d.totalMeals), bold = true))
                addView(cell(money(d.totalBazar), bold = true))
                addView(cell("")); addView(cell("")); addView(cell("")); addView(cell(""))
            })
            reportNote.text =
                "মিল রেট (meal rate) = ${money(d.mealRate)}  •  " +
                    "অতিরিক্ত (extra) fixed ${money(EXTRA_TOTAL)}/month, " +
                    "${money(EXTRA_SHARE)} per member."
        })
    }

    // ---------------- Summary ----------------

    private fun showSummary() {
        content.removeAllViews()
        content.addView(header("Summary"))
        content.addView(monthRow(sumMonth) { month ->
            sumMonth = month
            showSummary()
        })

        val values = HashMap<String, TextView>()
        for ((key, text) in listOf(
            "meal" to "Total meal -",
            "rate" to "Meal rate -",
            "bazar" to "Total Bazar",
            "due" to "My Due",
            "dueToMe" to "Due to Me"
        )) {
            val value = label("0")
            value.setTextColor(Color.BLACK)
            values[key] = value
            val r = spacerRow(label(text), value)
            r.setPadding(0, dp(14), 0, dp(14))
            content.addView(r)
        }
        val sumNote = note("")
        content.addView(sumNote)
        content.addView(updateRow())

        var data: MonthData? = null
        async("Loading…", work = {
            data = fetchMonth(sumMonth)
        }, done = {
            val d = data ?: return@async
            val myMeals = d.mealsByMember[memberId] ?: 0.0
            val myBazar = d.bazarByMember[memberId] ?: 0.0
            val myCost = myMeals * d.mealRate + EXTRA_SHARE
            val balance = myBazar - myCost
            values["meal"]?.text = mealFmt(myMeals)
            values["rate"]?.text = money(d.mealRate)
            values["bazar"]?.text = money(myBazar)
            values["due"]?.text = money(max(0.0, -balance))
            values["dueToMe"]?.text = money(max(0.0, balance))
            sumNote.text =
                "Your cost this month: ${mealFmt(myMeals)} meals × ${money(d.mealRate)} " +
                    "+ extra share ${money(EXTRA_SHARE)} = ${money(myCost)}. " +
                    "Extra is fixed ${money(EXTRA_TOTAL)}/month for the mess, " +
                    "same share for everyone."
        })
    }

    // ---------------- Bottom nav: grey bar, 4 white dots, green U-arc ----------------

    class BottomNavView(
        context: Context,
        private val onSelect: (Int) -> Unit
    ) : View(context) {
        var active: Int = 0
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GREEN
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        private fun dp(v: Int): Float = v * resources.displayMetrics.density

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            barPaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                Color.parseColor("#D9D9D9"), Color.parseColor("#9E9E9E"),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(0f, 0f, w, h), dp(18), dp(18), barPaint)

            val cy = h / 2f - dp(6)
            for (i in 0 until 4) {
                val cx = w * (i + 0.5f) / 4f
                canvas.drawCircle(cx, cy, dp(13), dotPaint)
                if (i == active) {
                    arcPaint.strokeWidth = dp(6)
                    val r = dp(19)
                    canvas.drawArc(
                        RectF(cx - r, cy - r + dp(8), cx + r, cy + r + dp(8)),
                        15f, 150f, false, arcPaint
                    )
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_DOWN) {
                val index = (event.x / width * 4).toInt().coerceIn(0, 3)
                onSelect(index)
                return true
            }
            return super.onTouchEvent(event)
        }
    }
}
