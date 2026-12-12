package com.example.questhz

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.*
import java.util.concurrent.Executors

private const val PROP = "debug.oculus.refreshRate"

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val adb by lazy { Adb(applicationContext) }
    private lateinit var rates: List<Int>
    private lateinit var hz: TextView
    private lateinit var warning: TextView
    private lateinit var status: TextView
    private lateinit var code: EditText
    private lateinit var pairPort: EditText
    private lateinit var connectPort: EditText
    private val buttons = mutableListOf<Button>()
    private val ink = Color.parseColor("#EEF1F7")
    private val amber = Color.parseColor("#FFB347")

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // Meta's documented Quest 2 rates. The display API can leave out 60, so the list is fixed.
        rates = listOf(60, 72, 80, 90, 120)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 32, 48, 32) }
        fun text(s: String, size: Float, color: Int = ink) = TextView(this).apply {
            this.text = s; textSize = size; setTextColor(color); setPadding(0, 8, 0, 8); root.addView(this)
        }

        hz = text("", 72f, amber).apply { gravity = Gravity.CENTER }
        val slider = SeekBar(this).apply {
            max = rates.size - 1
            progress = rates.indexOf(90).coerceAtLeast(0)
            minimumHeight = 96
            setPadding(48, 24, 48, 24)
        }
        root.addView(slider)
        text(rates.joinToString("     ") { "$it Hz" }, 18f).gravity = Gravity.CENTER
        warning = text("", 18f, amber)
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) = show(rates[p])
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        show(rates[slider.progress])

        row(root, "Apply" to { setRate(rates[slider.progress]) }, "Reset" to { setRate(null) })
        status = text("Not connected. Pair once below, then press Apply.", 20f)

        text("First-time pairing", 24f)
        text("1. Open settings, turn on Wireless debugging, then tap its name.\n" +
             "2. Choose “Pair device with pairing code” and leave that window open.\n" +
             "3. Type the code and the number after the colon below, then press Pair.", 18f)
        fun field(label: String) = EditText(this).apply {
            hint = label; textSize = 22f; setTextColor(ink); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_NUMBER; minHeight = 96; root.addView(this)
        }
        code = field("6-digit pairing code")
        pairPort = field("Pairing port")
        connectPort = field("Connect port (leave empty to find it automatically)")
        row(root, "Open settings" to { openSettings() }, "Pair" to { pair() })

        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0F1420")); addView(root) })
        if (!Build.MODEL.contains("Quest 2")) status.text = "Made for Quest 2. This device reports: ${Build.MODEL}"
    }

    private fun show(rate: Int) {
        hz.text = "$rate Hz"
        warning.text = if (rate <= 80)
            "Warning: $rate Hz can flicker and may cause headaches, eye strain or nausea. Stop if you feel unwell."
        else "Lower rates can flicker and cause headaches. Higher rates use more battery."
    }

    private fun row(root: LinearLayout, vararg items: Pair<String, () -> Unit>) {
        val line = LinearLayout(this)
        for ((label, action) in items) {
            val b = Button(this).apply {
                text = label; textSize = 24f; isAllCaps = false; setTextColor(ink)
                background = GradientDrawable().apply { setColor(Color.parseColor("#2B3A5C")); cornerRadius = 24f }
                setOnClickListener { action() }
            }
            buttons += b
            line.addView(b, LinearLayout.LayoutParams(0, 120, 1f).apply { setMargins(12, 16, 12, 16) })
        }
        root.addView(line)
    }

    private fun work(busy: String, job: () -> String) {
        status.setTextColor(ink); status.text = busy
        buttons.forEach { it.isEnabled = false }
        io.execute {
            val result = runCatching(job)
            runOnUiThread {
                buttons.forEach { it.isEnabled = true }
                result.onSuccess { status.text = it }.onFailure {
                    status.setTextColor(Color.parseColor("#FF7B7B"))
                    val why = generateSequence(it) { e -> e.cause }.joinToString(" <- ") { e -> "${e.javaClass.simpleName}: ${e.message}" }
                    status.text = "Failed: $why\n" +
                        "Check Wi-Fi and that Wireless debugging is on. After a new install, pair again."
                }
            }
        }
    }

    private fun pair() {
        val c = code.text.toString()
        val p = pairPort.text.toString().toIntOrNull()
        if (c.length != 6 || p == null) { status.text = "Enter the 6-digit code and the pairing port."; return }
        work("Pairing…") {
            check(adb.pair("127.0.0.1", p, c)) { "Pairing was rejected. Get a new code." }
            "Paired. Close the pairing window, then press Apply."
        }
    }

    private fun setRate(rate: Int?) {
        val port = connectPort.text.toString().toIntOrNull()
        work("Connecting…") {
            if (!adb.isConnected) {
                if (port != null) adb.connect("127.0.0.1", port) else adb.autoConnect(applicationContext, 10_000)
            }
            check(adb.isConnected) { "Could not connect. Try entering the connect port." }
            try {
                val output = adb.shell("setprop $PROP ${rate ?: "''"}")
                check(output.isEmpty()) { output }
                val actual = adb.shell("getprop $PROP")
                check(actual == (rate?.toString() ?: "")) { "Read back “$actual”, expected “${rate ?: "empty"}”" }
                if (rate == null) "Reset. Override cleared (read back empty). Restart the headset if the old rate remains."
                else "Verified: $PROP = $actual. Sleep and wake the headset, then reopen your game."
            } catch (e: Exception) {
                runCatching { adb.disconnect() }
                throw e
            }
        }
    }

    private fun openSettings() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(flags)) }
            .onFailure { status.text = "This headset software blocked Android settings: ${it.message}" }
    }

    override fun onDestroy() {
        io.execute { runCatching { adb.disconnect() } }
        io.shutdown()
        super.onDestroy()
    }
}
