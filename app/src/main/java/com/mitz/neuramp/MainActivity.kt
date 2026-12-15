package com.mitz.neuramp

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), Player.Listener {
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT

    private lateinit var s: Skin
    private val ui = Handler(Looper.getMainLooper())
    private var page = 0
    private val pages = arrayOfNulls<View>(4)
    private val tabs = ArrayList<TextView>()
    private lateinit var pageFrame: FrameLayout

    // biblioteca
    private lateinit var search: EditText
    private lateinit var countTv: TextView
    private lateinit var listView: ListView
    private val adapter = TrackAdapter()
    private var filtered: List<Track> = emptyList()

    // tocando
    private lateinit var art: ArtView
    private lateinit var titleTv: TextView
    private lateinit var subTv: TextView
    private var spectrum: Spectrum? = null
    private lateinit var seek: Slider
    private lateinit var posTv: TextView
    private lateinit var durTv: TextView
    private lateinit var playBtn: IconBtn
    private lateinit var shuffleBtn: IconBtn
    private lateinit var repeatBtn: IconBtn
    private var artUri: Uri? = null

    // mini player
    private lateinit var miniTitle: TextView
    private lateinit var miniSub: TextView
    private lateinit var miniPlay: IconBtn
    private lateinit var miniProg: Progress

    // decoração
    private var headerStatus: TextView? = null
    private var winTitle: TextView? = null
    private var taskBtn: TextView? = null
    private var clockTv: TextView? = null
    private var statusLeft: TextView? = null
    private var statusRight: TextView? = null
    private var windowBox: LinearLayout? = null
    private var taskbar: View? = null
    private var maximized = false
    private val clockFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    // EQ
    private val bandSliders = ArrayList<Slider>()
    private val bandLabels = ArrayList<TextView>()
    private var bandMin = 0
    private var eqPower: TextView? = null

    // editor de cores
    private lateinit var editPal: Palette
    private var editSlot = 0
    private val slotRows = ArrayList<LinearLayout>()
    private val slotSwatches = ArrayList<View>()
    private lateinit var hexEt: EditText
    private val rgb = arrayOfNulls<Slider>(3)
    private val rgbTv = arrayOfNulls<TextView>(3)
    private lateinit var previewBox: FrameLayout
    private var hexLock = false

    private class RowH(val t: TextView, val sub: TextView, val dur: TextView)

    // ============================================================ ciclo de vida

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        Player.init(this)
        val w98 = Prefs.win98
        s = Skin(this, w98, Prefs.palette(w98))
        editPal = s.p.copy()
        window.setBackgroundDrawable(ColorDrawable(s.p.bg))
        window.statusBarColor = if (w98) s.p.accent else s.p.bg
        window.navigationBarColor = if (w98) s.p.panel else s.p.bg
        var flags = 0
        if (w98 && isLight(s.p.panel)) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        if (w98 && isLight(s.p.accent)) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        window.decorView.systemUiVisibility = flags
        page = b?.getInt("page", 0) ?: 0
        setContentView(if (w98) build98() else buildCyber())
        handleIntent(intent)
        showPage(page)
        refreshEq()
        askPermissions()
    }

    override fun onSaveInstanceState(o: Bundle) {
        super.onSaveInstanceState(o)
        o.putInt("page", page)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        showPage(page)
    }

    override fun onStart() {
        super.onStart()
        Player.addListener(this)
        onPlayerChanged(true)
        ui.post(tick)
    }

    override fun onStop() {
        super.onStop()
        Player.removeListener(this)
        ui.removeCallbacks(tick)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (page != 0) showPage(0) else super.onBackPressed()
    }

    private val tick = object : Runnable {
        override fun run() {
            refreshProgress()
            ui.postDelayed(this, 500)
        }
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) {
            i.data?.let {
                Player.playUris(listOf(it))
                page = 1
            }
            i.action = Intent.ACTION_MAIN
        }
    }

    // ============================================================ helpers

    private fun dp(v: Int) = s.dp(v)
    private fun vbox() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun hbox() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    private fun label(t: String, sp: Float = 13f, color: Int = s.p.text, bold: Boolean = false): TextView {
        val tv = TextView(this)
        tv.text = t
        s.text(tv, sp, color, bold)
        return tv
    }

    private fun section(t: String): TextView =
        label(if (s.w98) t else "// $t", 12f, if (s.w98) s.p.text else s.p.accent2, true).apply {
            setPadding(dp(2), dp(16), dp(2), dp(6))
        }

    private fun watcher(f: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        override fun afterTextChanged(e: Editable?) { f(e?.toString() ?: "") }
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun fmt(ms: Int): String {
        val t = (ms / 1000).coerceAtLeast(0)
        val h = t / 3600
        val m = (t % 3600) / 60
        val sec = t % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%d:%02d", m, sec)
    }

    // ============================================================ layouts

    private fun buildCyber(): View {
        val root = vbox()
        root.setBackgroundColor(s.p.bg)
        root.setPadding(dp(12), dp(10), dp(12), dp(10))
        val head = hbox()
        val logo = label("NEURAMP", 26f, s.p.accent, true)
        logo.letterSpacing = 0.12f
        logo.setShadowLayer(1f, s.dpf(2.5f), 0f, s.p.accent2)
        head.addView(logo, lp(0, W, 1f))
        val st = label("○ STANDBY", 11f, s.p.accent2, true)
        headerStatus = st
        head.addView(st)
        root.addView(head)
        root.addView(label("// SYS.AUDIO_DAEMON v1.0 · MP3 FLAC OGG WAV M4A OPUS", 9f, s.dim))
        val line = View(this)
        line.setBackgroundColor(withAlpha(s.p.accent2, 0x66))
        root.addView(line, lp(M, dp(1)).apply { topMargin = dp(6); bottomMargin = dp(8) })
        root.addView(tabRow(arrayOf("LIB", "PLAY", "EQ", "CFG")))
        root.addView(buildPages(), lp(M, 0, 1f).apply { topMargin = dp(8); bottomMargin = dp(8) })
        root.addView(buildMini())
        return root
    }

    private fun build98(): View {
        val root = vbox()
        root.setBackgroundColor(s.p.bg)
        val win = vbox()
        win.background = s.panelBg()
        val g = s.u * 3
        win.setPadding(g, g, g, g)
        windowBox = win
        win.addView(titleBar98())

        val menu = hbox()
        listOf("Arquivo", "Exibir", "Ajuda").forEachIndexed { i, m ->
            val sp = SpannableString(m)
            sp.setSpan(UnderlineSpan(), 0, 1, 0)
            val t = label("", 13f)
            t.text = sp
            t.setPadding(dp(8), dp(4), dp(8), dp(4))
            t.isClickable = true
            t.setOnClickListener {
                when (i) {
                    0 -> pickFiles()
                    1 -> showPage(1)
                    else -> Toast.makeText(this, "NeurAmp 98 · versão 1.0\nPlayer leve, sem frescura.", Toast.LENGTH_LONG).show()
                }
            }
            menu.addView(t)
        }
        win.addView(menu)

        win.addView(tabRow(arrayOf("Biblioteca", "Tocando", "Equalizador", "Opções")), lp(M, W).apply { topMargin = dp(2) })
        val content = buildPages()
        content.setPadding(dp(6), dp(6), dp(6), dp(6))
        content.background = Bevel(s, Bevel.RAISED, s.p.panel)
        win.addView(content, lp(M, 0, 1f))
        win.addView(buildMini(), lp(M, W).apply { topMargin = dp(4) })

        val status = hbox()
        val sl = statusCell()
        val sr = statusCell()
        statusLeft = sl
        statusRight = sr
        status.addView(sl, lp(0, W, 1.6f))
        status.addView(sr, lp(0, W, 1f).apply { leftMargin = dp(2) })
        win.addView(status, lp(M, W).apply { topMargin = dp(3) })

        root.addView(win, lp(M, 0, 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
        root.addView(taskbar98())
        return root
    }

    private fun statusCell(): TextView = label("", 12f).apply {
        background = Bevel(s, Bevel.THIN, s.p.panel)
        setPadding(dp(6), dp(3), dp(6), dp(3))
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun titleBar98(): View {
        val bar = hbox()
        bar.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(s.p.accent, s.p.accent2))
        bar.setPadding(dp(5), dp(3), dp(3), dp(3))
        val t = label("NeurAmp 98", 13f, s.titleText, true).apply {
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
        }
        winTitle = t
        bar.addView(t, lp(0, W, 1f))
        bar.addView(winBtn("_", 2) { moveTaskToBack(true) })
        bar.addView(winBtn("□", 0) { toggleMax() })
        bar.addView(winBtn("×", 2) { finish() })
        return bar
    }

    private fun winBtn(txt: String, gap: Int, f: () -> Unit): TextView {
        val b = TextView(this)
        b.text = txt
        b.gravity = Gravity.CENTER
        s.text(b, 12f, s.p.text, true)
        b.background = s.buttonBg()
        b.setPadding(0, 0, 0, 0)
        b.isClickable = true
        b.setOnClickListener { f() }
        b.layoutParams = LinearLayout.LayoutParams(dp(24), dp(21)).apply { leftMargin = dp(gap) }
        return b
    }

    private fun toggleMax() {
        maximized = !maximized
        val w = windowBox ?: return
        val m = if (maximized) 0 else dp(6)
        (w.layoutParams as LinearLayout.LayoutParams).setMargins(m, m, m, m)
        w.requestLayout()
    }

    private fun taskbar98(): View {
        val bar = hbox()
        bar.background = Bevel(s, Bevel.RAISED, s.p.panel)
        bar.setPadding(dp(3), dp(4), dp(3), dp(3))
        val start = s.button("Iniciar") { showPage(3) }
        start.typeface = s.bold
        bar.addView(start, lp(W, dp(36)))
        val tb = s.button("NeurAmp 98", true) { showPage(1) }
        tb.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        tb.ellipsize = TextUtils.TruncateAt.END
        taskBtn = tb
        bar.addView(tb, lp(0, dp(36), 1f).apply { leftMargin = dp(4) })
        val ck = label("", 12f)
        ck.background = Bevel(s, Bevel.THIN, s.p.panel)
        ck.gravity = Gravity.CENTER
        ck.setPadding(dp(10), 0, dp(10), 0)
        clockTv = ck
        bar.addView(ck, lp(W, dp(36)).apply { leftMargin = dp(4) })
        taskbar = bar
        return bar
    }

    private fun tabRow(names: Array<String>): View {
        val row = hbox()
        tabs.clear()
        names.forEachIndexed { i, n ->
            val t = s.button(n) { showPage(i) }
            if (s.w98) t.setPadding(dp(4), dp(6), dp(4), dp(6))
            tabs.add(t)
            row.addView(t, lp(0, W, 1f).apply { if (i > 0) leftMargin = dp(if (s.w98) 2 else 6) })
        }
        return row
    }

    private fun buildPages(): FrameLayout {
        val f = FrameLayout(this)
        pageFrame = f
        val list = listOf(buildLibrary(), buildPlayer(), buildEq(), buildConfig())
        list.forEachIndexed { i, v ->
            pages[i] = v
            f.addView(v, FrameLayout.LayoutParams(M, M))
        }
        return f
    }

    private fun showPage(i: Int) {
        if (i == 2 && bandSliders.isEmpty() && Player.bandCount() > 0) {
            val nv = buildEq()
            pageFrame.removeViewAt(2)
            pageFrame.addView(nv, 2, FrameLayout.LayoutParams(M, M))
            pages[2] = nv
        }
        page = i
        pages.forEachIndexed { k, v -> v?.visibility = if (k == i) View.VISIBLE else View.GONE }
        tabs.forEachIndexed { k, t -> s.style(t, k == i) }
        if (i == 2) refreshEq()
    }

    // ============================================================ biblioteca

    private fun buildLibrary(): View {
        val v = vbox()
        val row = hbox()
        search = EditText(this)
        s.field(search)
        search.hint = if (s.w98) "Procurar música..." else "> BUSCAR_"
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH
        search.addTextChangedListener(watcher { refilter() })
        row.addView(search, lp(0, W, 1f))
        row.addView(s.button(if (s.w98) "Abrir..." else "+ARQ") { pickFiles() }, lp(W, W).apply { leftMargin = dp(6) })
        row.addView(s.button(if (s.w98) "Atualizar" else "SCAN") { rescan(true) }, lp(W, W).apply { leftMargin = dp(6) })
        v.addView(row)
        countTv = label("", 11f, s.dim)
        countTv.setPadding(dp(2), dp(6), dp(2), dp(4))
        v.addView(countTv)
        listView = ListView(this)
        listView.divider = null
        listView.selector = ColorDrawable(Color.TRANSPARENT)
        listView.background = s.fieldBg()
        val pd = if (s.w98) s.u * 3 else dp(4)
        listView.setPadding(pd, pd, pd, pd)
        listView.clipToPadding = true
        listView.isFastScrollEnabled = true
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, pos, _ -> Player.playList(filtered, pos) }
        v.addView(listView, lp(M, 0, 1f))
        return v
    }

    private inner class TrackAdapter : BaseAdapter() {
        override fun getCount(): Int = filtered.size
        override fun getItem(position: Int): Any = filtered[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: makeRow()
            val h = row.tag as RowH
            val t = filtered[position]
            val cur = Player.current
            val isCur = cur != null && cur.uri == t.uri
            h.t.text = if (isCur && !s.w98) "> ${t.title}" else t.title
            h.sub.text = if (t.album.isNotEmpty()) "${t.artist} · ${t.album}" else t.artist
            h.dur.text = if (t.duration > 0) fmt(t.duration.toInt()) else ""
            if (s.w98) {
                val fg = if (isCur) s.titleText else s.p.text
                h.t.setTextColor(fg)
                h.sub.setTextColor(if (isCur) fg else s.shadow)
                h.dur.setTextColor(fg)
                row.setBackgroundColor(if (isCur) s.p.accent else Color.TRANSPARENT)
            } else {
                h.t.setTextColor(if (isCur) s.p.accent else s.p.text)
                h.sub.setTextColor(s.dim)
                h.dur.setTextColor(if (isCur) s.p.accent else s.p.accent2)
                row.setBackgroundColor(if (isCur) withAlpha(s.p.accent, 0x1E) else Color.TRANSPARENT)
            }
            return row
        }
    }

    private fun makeRow(): LinearLayout {
        val row = hbox()
        row.setPadding(dp(10), dp(8), dp(10), dp(8))
        val col = vbox()
        val t = label("", 14f, s.p.text, !s.w98).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }
        val sub = label("", 11f, s.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }
        col.addView(t)
        col.addView(sub)
        row.addView(col, lp(0, W, 1f))
        val d = label("", 11f, s.p.accent2)
        row.addView(d, lp(W, W).apply { leftMargin = dp(8) })
        row.tag = RowH(t, sub, d)
        row.layoutParams = AbsListView.LayoutParams(M, W)
        return row
    }

    private fun audioPerm() =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun askPermissions() {
        val need = ArrayList<String>()
        if (checkSelfPermission(audioPerm()) != PackageManager.PERMISSION_GRANTED) need.add(audioPerm())
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
        rescan(false)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        rescan(true)
    }

    private fun rescan(force: Boolean) {
        if (!Player.hasPermission()) {
            countTv.text = if (s.w98) "Sem permissão para ler músicas. Use Abrir... ou permita o acesso."
            else "ACESSO NEGADO // permita ler áudio ou use +ARQ"
            return
        }
        if (!force && Player.library.isNotEmpty()) { refilter(); return }
        countTv.text = if (s.w98) "Procurando músicas..." else "VARRENDO ARMAZENAMENTO..."
        Player.scan { refilter() }
    }

    private fun refilter() {
        val q = search.text.toString().trim().lowercase()
        val lib = Player.library
        filtered = if (q.isEmpty()) lib else lib.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q)
        }
        adapter.notifyDataSetChanged()
        val n = filtered.size
        countTv.text = when {
            lib.isEmpty() -> if (s.w98) "Nenhuma música encontrada." else "0 FAIXAS // armazenamento vazio"
            s.w98 -> "$n objeto(s)"
            else -> "$n FAIXAS INDEXADAS"
        }
        statusLeft?.text = "$n objeto(s)"
    }

    private fun pickFiles() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "application/ogg", "application/x-flac"))
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try {
            startActivityForResult(i, 42)
        } catch (e: Exception) {
            toast("Nenhum seletor de arquivos disponível")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 42 || resultCode != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        val cd = data.clipData
        if (cd != null) {
            for (k in 0 until cd.itemCount) uris.add(cd.getItemAt(k).uri)
        } else {
            data.data?.let { uris.add(it) }
        }
        if (uris.isNotEmpty()) {
            Player.playUris(uris)
            showPage(1)
        }
    }

    // ============================================================ tocando

    private fun buildPlayer(): View {
        val sc = ScrollView(this)
        sc.isFillViewport = true
        val v = vbox()
        v.gravity = Gravity.CENTER_HORIZONTAL
        v.setPadding(dp(4), dp(8), dp(4), dp(8))
        art = ArtView(this, s)
        v.addView(art, lp(W, W))
        titleTv = label("—", 19f, if (s.w98) s.p.text else s.p.accent, true).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        v.addView(titleTv, lp(M, W).apply { topMargin = dp(14) })
        subTv = label("", 12f, s.dim).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        v.addView(subTv, lp(M, W).apply { topMargin = dp(2) })
        if (Prefs.visualizer) {
            val sp = Spectrum(this, s)
            spectrum = sp
            v.addView(sp, lp(M, dp(60)).apply { topMargin = dp(12) })
        }
        seek = Slider(this, s)
        seek.onChange = { x -> posTv.text = fmt((x.toLong() * Player.duration() / 1000).toInt()) }
        seek.onRelease = { x -> Player.seek((x.toLong() * Player.duration() / 1000).toInt()) }
        v.addView(seek, lp(M, W).apply { topMargin = dp(10) })
        val times = hbox()
        posTv = label("0:00", 11f, s.dim)
        durTv = label("0:00", 11f, s.dim)
        times.addView(posTv, lp(0, W, 1f))
        times.addView(durTv)
        v.addView(times, lp(M, W).apply { leftMargin = dp(12); rightMargin = dp(12) })

        val ctr = hbox()
        ctr.gravity = Gravity.CENTER
        shuffleBtn = IconBtn(this, s, IconBtn.SHUFFLE, 44)
        shuffleBtn.setOnClickListener { Player.shuffle = !Player.shuffle }
        val prev = IconBtn(this, s, IconBtn.PREV, 52)
        prev.setOnClickListener { Player.prev() }
        playBtn = IconBtn(this, s, IconBtn.PLAY, 68, filled = !s.w98)
        playBtn.setOnClickListener { Player.toggle() }
        val next = IconBtn(this, s, IconBtn.NEXT, 52)
        next.setOnClickListener { Player.next() }
        repeatBtn = IconBtn(this, s, IconBtn.REPEAT, 44)
        repeatBtn.setOnClickListener { Player.repeat = (Player.repeat + 1) % 3 }
        listOf<View>(shuffleBtn, prev, playBtn, next, repeatBtn).forEachIndexed { k, btn ->
            ctr.addView(btn, lp(W, W).apply { if (k > 0) leftMargin = dp(10) })
        }
        v.addView(ctr, lp(M, W).apply { topMargin = dp(10) })
        sc.addView(v, FrameLayout.LayoutParams(M, W))
        return sc
    }

    private fun buildMini(): View {
        val box = vbox()
        box.background = if (s.w98) Bevel(s, Bevel.THIN, s.p.panel) else s.panelBg()
        box.setPadding(dp(10), dp(8), dp(8), dp(8))
        val row = hbox()
        val texts = vbox()
        miniTitle = label("", 13f, if (s.w98) s.p.text else s.p.accent, true).apply {
            setSingleLine(true); ellipsize = TextUtils.TruncateAt.END
        }
        miniSub = label("", 11f, s.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }
        texts.addView(miniTitle)
        texts.addView(miniSub)
        texts.setOnClickListener { showPage(1) }
        row.addView(texts, lp(0, W, 1f))
        val prev = IconBtn(this, s, IconBtn.PREV, 40)
        prev.setOnClickListener { Player.prev() }
        miniPlay = IconBtn(this, s, IconBtn.PLAY, 44, filled = !s.w98)
        miniPlay.setOnClickListener { Player.toggle() }
        val next = IconBtn(this, s, IconBtn.NEXT, 40)
        next.setOnClickListener { Player.next() }
        row.addView(prev, lp(W, W).apply { leftMargin = dp(6) })
        row.addView(miniPlay, lp(W, W).apply { leftMargin = dp(6) })
        row.addView(next, lp(W, W).apply { leftMargin = dp(6) })
        box.addView(row)
        miniProg = Progress(this, s)
        box.addView(miniProg, lp(M, W).apply { topMargin = dp(6) })
        return box
    }

    override fun onPlayerChanged(trackChanged: Boolean) {
        val t = Player.current
        val playing = Player.playing
        titleTv.text = t?.title ?: if (s.w98) "(nenhuma faixa)" else "NO_TRACK"
        subTv.text = t?.let { if (it.album.isNotEmpty()) "${it.artist} · ${it.album}" else it.artist } ?: ""
        miniTitle.text = t?.title ?: if (s.w98) "Nada tocando" else "SEM SINAL"
        miniSub.text = t?.artist ?: ""
        playBtn.icon = if (playing) IconBtn.PAUSE else IconBtn.PLAY
        miniPlay.icon = playBtn.icon
        shuffleBtn.on = Player.shuffle
        repeatBtn.on = Player.repeat != 0
        repeatBtn.icon = if (Player.repeat == 2) IconBtn.REPEAT_ONE else IconBtn.REPEAT
        spectrum?.running = playing
        headerStatus?.text = if (playing) "● LINK ATIVO" else "○ STANDBY"
        headerStatus?.setTextColor(if (playing) s.p.accent else s.p.accent2)
        winTitle?.text = if (t != null) "NeurAmp 98 - ${t.title}" else "NeurAmp 98"
        taskBtn?.text = t?.title ?: "NeurAmp 98"
        statusRight?.text = if (playing) "Tocando" else if (t != null) "Pausado" else "Parado"
        if (t?.uri != artUri) {
            artUri = t?.uri
            art.bitmap = null
            if (t != null) {
                Art.load(this, t.uri, dp(250).coerceAtMost(600)) { b ->
                    if (Player.current?.uri == t.uri) art.bitmap = b
                }
            }
        }
        adapter.notifyDataSetChanged()
        refreshProgress()
    }

    private fun refreshProgress() {
        val d = Player.duration()
        val p = Player.position()
        if (!seek.dragging) {
            seek.value = if (d > 0) (p.toLong() * 1000 / d).toInt() else 0
            posTv.text = fmt(p)
        }
        durTv.text = fmt(d)
        miniProg.frac = if (d > 0) p.toFloat() / d else 0f
        clockTv?.text = clockFmt.format(Date())
    }

    // ============================================================ equalizador

    private fun buildEq(): View {
        val sc = ScrollView(this)
        val v = vbox()
        v.setPadding(dp(4), dp(4), dp(4), dp(8))
        Player.ensureFx()
        val e = Player.eq
        val n = Player.bandCount()
        val top = hbox()
        top.addView(
            label(if (s.w98) "Equalizador gráfico" else "// EQUALIZADOR", 14f, if (s.w98) s.p.text else s.p.accent2, true),
            lp(0, W, 1f)
        )
        val pw = s.button(" ") { Player.eqOn = !Player.eqOn; refreshEq() }
        eqPower = pw
        top.addView(pw)
        v.addView(top)
        bandSliders.clear()
        bandLabels.clear()

        if (e == null || n == 0) {
            v.addView(
                label(
                    "Equalizador indisponível agora. Toca uma música e volta aqui; " +
                        "se continuar assim, o aparelho não libera o efeito pra apps.",
                    13f, s.dim
                ),
                lp(M, W).apply { topMargin = dp(16) }
            )
            sc.addView(v)
            return sc
        }

        val range = try { e.bandLevelRange } catch (x: Throwable) { shortArrayOf((-1500).toShort(), 1500.toShort()) }
        bandMin = range[0].toInt()
        val bandMax = range[1].toInt()

        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val pr = hbox()
        pr.addView(s.button(if (s.w98) "Plano" else "FLAT") {
            for (b in 0 until n) Player.setLevel(b, 0)
            refreshEq()
        })
        val np = try { e.numberOfPresets.toInt() } catch (x: Throwable) { 0 }
        for (i in 0 until np) {
            val name = try { e.getPresetName(i.toShort()) } catch (x: Throwable) { "P$i" }
            pr.addView(
                s.button(if (s.w98) name else name.uppercase()) { Player.usePreset(i); refreshEq() },
                lp(W, W).apply { leftMargin = dp(6) }
            )
        }
        hs.addView(pr)
        v.addView(hs, lp(M, W).apply { topMargin = dp(10) })

        val bands = hbox()
        bands.background = if (s.w98) Bevel(s, Bevel.THIN, s.p.panel) else s.panelBg()
        bands.setPadding(dp(6), dp(10), dp(6), dp(10))
        val lv = Player.levels()
        for (b in 0 until n) {
            val col = vbox()
            col.gravity = Gravity.CENTER_HORIZONTAL
            val db = label(fmtDb(lv[b]), 10f, if (s.w98) s.p.text else s.p.accent, true).apply { gravity = Gravity.CENTER }
            val sl = Slider(this, s, vertical = true, centered = true)
            sl.max = bandMax - bandMin
            sl.value = lv[b] - bandMin
            val band = b
            sl.onChange = { x ->
                val mb = x + bandMin
                Player.setLevel(band, mb)
                db.text = fmtDb(mb)
            }
            val hz = try { e.getCenterFreq(b.toShort()) / 1000 } catch (x: Throwable) { 0 }
            val fq = label(fmtHz(hz), 10f, s.dim).apply { gravity = Gravity.CENTER }
            col.addView(db, lp(M, W))
            col.addView(sl, lp(W, dp(190)))
            col.addView(fq, lp(M, W))
            bands.addView(col, lp(0, W, 1f))
            bandSliders.add(sl)
            bandLabels.add(db)
        }
        v.addView(bands, lp(M, W).apply { topMargin = dp(10) })

        if (Player.bass != null) {
            val bl = label(bassLabel(Prefs.bass), 12f, if (s.w98) s.p.text else s.p.accent2, true)
            val bs = Slider(this, s)
            bs.max = 1000
            bs.value = Prefs.bass
            bs.onChange = { x ->
                Player.setBass(x)
                bl.text = bassLabel(x)
            }
            v.addView(bl, lp(M, W).apply { topMargin = dp(14) })
            v.addView(bs, lp(M, W))
        }
        v.addView(
            label(if (s.w98) "Dica: o equalizador age só no áudio do NeurAmp." else "// o EQ atua só no áudio deste app", 10f, s.dim),
            lp(M, W).apply { topMargin = dp(10) }
        )
        sc.addView(v)
        return sc
    }

    private fun refreshEq() {
        eqPower?.let {
            val on = Player.eqOn
            it.text = if (s.w98) (if (on) "[x] Ativado" else "[ ] Ativado") else (if (on) "EQ: ON" else "EQ: OFF")
            s.style(it, on && !s.w98)
        }
        val lv = Player.levels()
        bandSliders.forEachIndexed { i, sl ->
            if (i < lv.size) {
                sl.value = lv[i] - bandMin
                bandLabels[i].text = fmtDb(lv[i])
            }
        }
    }

    private fun bassLabel(x: Int) = if (s.w98) "Reforço de graves: ${x / 10}%" else "BASS BOOST ${x / 10}%"
    private fun fmtDb(mb: Int) = (if (mb > 0) "+" else "") + String.format(Locale.US, "%.1f", mb / 100f)
    private fun fmtHz(hz: Int) =
        if (hz >= 1000) String.format(Locale.US, if (hz >= 10000) "%.0fk" else "%.1fk", hz / 1000f) else "$hz"

    // ============================================================ configurações / cores

    private fun buildConfig(): View {
        val sc = ScrollView(this)
        val v = vbox()
        v.setPadding(dp(4), dp(4), dp(4), dp(12))

        v.addView(section(if (s.w98) "Aparência" else "TEMA"))
        val th = hbox()
        th.addView(s.button(if (s.w98) "Cyberpunk" else "CYBERPUNK", !s.w98) { setTheme98(false) }, lp(0, W, 1f))
        th.addView(s.button(if (s.w98) "Windows 98" else "WINDOWS 98", s.w98) { setTheme98(true) }, lp(0, W, 1f).apply { leftMargin = dp(6) })
        v.addView(th)

        v.addView(section(if (s.w98) "Esquema de cores" else "PRESETS"))
        val presets = if (s.w98) Themes.W98 else Themes.CYBER
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val pr = hbox()
        presets.forEachIndexed { i, (name, pal) ->
            pr.addView(
                s.button(name) { editPal = pal.copy(); onPaletteEdited(true) },
                lp(W, W).apply { if (i > 0) leftMargin = dp(6) }
            )
        }
        hs.addView(pr)
        v.addView(hs)

        v.addView(section(if (s.w98) "Item" else "CANAIS DE COR"))
        val names = if (s.w98) Themes.SLOTS_98 else Themes.SLOTS_CYBER
        slotRows.clear()
        slotSwatches.clear()
        for (i in 0 until 5) {
            val row = hbox()
            row.setPadding(dp(8), dp(6), dp(8), dp(6))
            row.isClickable = true
            val sw = View(this)
            row.addView(sw, lp(dp(26), dp(26)))
            row.addView(label(names[i], 13f), lp(0, W, 1f).apply { leftMargin = dp(10) })
            row.setOnClickListener { editSlot = i; onPaletteEdited(true) }
            v.addView(row, lp(M, W).apply { topMargin = dp(3) })
            slotRows.add(row)
            slotSwatches.add(sw)
        }

        val ed = vbox()
        ed.background = if (s.w98) Bevel(s, Bevel.THIN, s.p.panel) else s.panelBg()
        ed.setPadding(dp(12), dp(10), dp(12), dp(12))
        val hexRow = hbox()
        hexRow.addView(label(if (s.w98) "Cor (hex):" else "HEX", 12f, if (s.w98) s.p.text else s.p.accent2, true))
        hexEt = EditText(this)
        s.field(hexEt)
        hexEt.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        hexEt.addTextChangedListener(watcher { txt ->
            if (!hexLock) parseHex(txt)?.let {
                editPal[editSlot] = it
                onPaletteEdited(false)
            }
        })
        hexRow.addView(hexEt, lp(0, W, 1f).apply { leftMargin = dp(10) })
        ed.addView(hexRow)
        for (k in 0 until 3) {
            val r = hbox()
            val tv = label("", 12f, if (s.w98) s.p.text else s.p.accent, true)
            tv.minWidth = dp(56)
            val sl = Slider(this, s)
            sl.max = 255
            sl.onChange = { x ->
                val c = editPal[editSlot]
                editPal[editSlot] = when (k) {
                    0 -> Color.rgb(x, Color.green(c), Color.blue(c))
                    1 -> Color.rgb(Color.red(c), x, Color.blue(c))
                    else -> Color.rgb(Color.red(c), Color.green(c), x)
                }
                onPaletteEdited(true)
            }
            r.addView(tv)
            r.addView(sl, lp(0, W, 1f))
            ed.addView(r, lp(M, W).apply { topMargin = dp(4) })
            rgb[k] = sl
            rgbTv[k] = tv
        }
        v.addView(ed, lp(M, W).apply { topMargin = dp(8) })

        v.addView(section(if (s.w98) "Visualização" else "PRÉVIA"))
        previewBox = FrameLayout(this)
        v.addView(previewBox, lp(M, W))

        val act = hbox()
        act.addView(s.button(if (s.w98) "Aplicar" else "APLICAR", !s.w98) {
            Prefs.savePalette(s.w98, editPal)
            recreate()
        }, lp(0, W, 1f))
        act.addView(s.button(if (s.w98) "Restaurar padrão" else "RESET") {
            Prefs.savePalette(s.w98, presets[0].second.copy())
            recreate()
        }, lp(0, W, 1f).apply { leftMargin = dp(6) })
        v.addView(act, lp(M, W).apply { topMargin = dp(12) })

        v.addView(section(if (s.w98) "Extras" else "EXTRAS"))
        val viz = Prefs.visualizer
        v.addView(s.button(
            if (s.w98) "Visualizador: ${if (viz) "ligado" else "desligado"}" else "VISUALIZADOR: ${if (viz) "ON" else "OFF"}"
        ) {
            Prefs.visualizer = !Prefs.visualizer
            recreate()
        }, lp(M, W))
        v.addView(
            label(if (s.w98) "NeurAmp 98 · versão 1.0" else "NEURAMP v1.0 // zero dependências, zero gordura", 10f, s.dim).apply {
                gravity = Gravity.CENTER
            },
            lp(M, W).apply { topMargin = dp(16) }
        )
        sc.addView(v)
        onPaletteEdited(true)
        return sc
    }

    private fun setTheme98(w: Boolean) {
        if (w == s.w98) return
        Prefs.win98 = w
        recreate()
    }

    private fun parseHex(t: String): Int? {
        val h = t.trim().removePrefix("#")
        if (h.length != 6) return null
        return try { Color.parseColor("#$h") } catch (e: Exception) { null }
    }

    private fun swatch(c: Int, sel: Boolean) = GradientDrawable().apply {
        setColor(c)
        setStroke(
            if (sel) dp(3) else dp(1),
            if (s.w98) Color.BLACK else if (sel) s.p.accent else withAlpha(s.p.text, 0x66)
        )
    }

    private fun onPaletteEdited(updateHex: Boolean) {
        val c = editPal[editSlot]
        slotSwatches.forEachIndexed { i, sw -> sw.background = swatch(editPal[i], i == editSlot) }
        slotRows.forEachIndexed { i, r ->
            val sel = i == editSlot
            r.background = if (!sel) null
            else if (s.w98) ColorDrawable(s.p.accent)
            else Chamfer(s, withAlpha(s.p.accent, 0x1E), withAlpha(s.p.accent, 0x99), dp(6))
            (r.getChildAt(1) as TextView).setTextColor(if (sel && s.w98) s.titleText else s.p.text)
        }
        if (updateHex) {
            hexLock = true
            hexEt.setText(String.format("#%06X", c and 0xFFFFFF))
            hexEt.setSelection(hexEt.text.length)
            hexLock = false
        }
        val comps = intArrayOf(Color.red(c), Color.green(c), Color.blue(c))
        for (k in 0 until 3) {
            val sl = rgb[k] ?: continue
            if (!sl.dragging) sl.value = comps[k]
            rgbTv[k]?.text = "${"RGB"[k]} ${comps[k]}"
        }
        renderPreview()
    }

    private fun renderPreview() {
        val ts = Skin(this, s.w98, editPal)
        previewBox.removeAllViews()
        val outer = vbox()
        outer.setBackgroundColor(ts.p.bg)
        outer.setPadding(dp(12), dp(12), dp(12), dp(12))
        val panel = vbox()
        panel.background = ts.panelBg()
        val g = if (ts.w98) ts.u * 3 else dp(12)
        panel.setPadding(g, g, g, g)
        if (ts.w98) {
            val bar = TextView(this)
            bar.text = "Prévia"
            ts.text(bar, 12f, ts.titleText, true)
            bar.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ts.p.accent, ts.p.accent2))
            bar.setPadding(dp(4), dp(2), dp(4), dp(2))
            panel.addView(bar, lp(M, W))
        } else {
            val tt = TextView(this)
            tt.text = "PRÉVIA_"
            ts.text(tt, 14f, ts.p.accent, true)
            panel.addView(tt)
        }
        val sample = TextView(this)
        sample.text = if (ts.w98) "Texto de exemplo" else "> sinal estável · 320 kbps"
        ts.text(sample, 12f)
        panel.addView(sample, lp(W, W).apply { topMargin = dp(6); leftMargin = if (ts.w98) dp(6) else 0 })
        val row = hbox()
        row.addView(ts.button(if (ts.w98) "OK" else "PLAY") {}, lp(W, W))
        val sl = Slider(this, ts)
        sl.value = 620
        row.addView(sl, lp(0, W, 1f).apply { leftMargin = dp(8) })
        panel.addView(row, lp(M, W).apply { topMargin = dp(8); bottomMargin = if (ts.w98) dp(6) else 0 })
        outer.addView(panel, lp(M, W))
        previewBox.addView(outer, FrameLayout.LayoutParams(M, W))
    }
}
