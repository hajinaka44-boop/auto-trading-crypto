package id.astro.autotrading;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/**
 * Terminal paper trading crypto + gold.
 * Desain: dark premium, satu aksen emas (brand + CTA utama),
 * hijau/merah hanya semantik naik/turun/sinyal. Nol dependensi eksternal.
 */
public class MainActivity extends Activity {
    // ---- Design tokens ----
    static final int BG      = Color.rgb(7, 11, 20);      // #070B14
    static final int SURFACE = Color.rgb(15, 23, 42);     // #0F172A
    static final int SURFACE2= Color.rgb(17, 28, 48);     // #111C30
    static final int BORDER  = Color.rgb(30, 41, 59);     // #1E293B
    static final int TXT     = Color.rgb(241, 245, 249);  // #F1F5F9
    static final int MUT     = Color.rgb(148, 163, 184);  // #94A3B8
    static final int FAINT   = Color.rgb(100, 116, 139);  // #64748B
    static final int GOLD    = Color.rgb(245, 179, 1);    // aksen tunggal
    static final int GOLD_DK = Color.rgb(120, 84, 0);
    static final int GREEN   = Color.rgb(34, 197, 94);
    static final int RED     = Color.rgb(239, 68, 68);
    static final int AMBER   = Color.rgb(245, 158, 11);
    static final int ON_GOLD = Color.rgb(26, 18, 0);

    static final String[] TABS = {"Dashboard", "Live", "Scanner", "Posisi", "Wallet", "Jurnal", "Atur"};
    static final String[] TAB_ICONS = {"◈", "◉", "◎", "▦", "⬢", "☰", "⚙"};

    Store store;
    LinearLayout content, navBar, headerBox;
    TextView headerStatus;
    int tab = 0;
    String expanded = null;      // simbol aset yang dibuka detailnya
    int sortMode = 0;            // 0 skor, 1 %24j, 2 syarat
    int journalFilter = 0;       // 0 semua, 1 long, 2 short, 3 close, 4 info
    // ---- tab Live ----
    int liveIdx = 0;             // aset terpilih di chart
    int liveTf = 240;            // timeframe chart: 60/240/1440 menit
    List<Engine.Candle> liveCandles;
    Map<String, Double> livePriceMap = new HashMap<>();
    Map<String, Double> liveChangeMap = new HashMap<>();
    Map<String, TextView> livePriceViews = new HashMap<>();
    Map<String, TextView> liveChangeViews = new HashMap<>();
    TextView liveHeadPrice, liveHeadMeta, liveUpdated;
    CandleChartView liveChart;
    LinearLayout livePosBox, liveDirBox;
    boolean liveFetching = false;
    final Handler liveHandler = new Handler(Looper.getMainLooper());
    final Runnable liveLoop = new Runnable() {
        @Override public void run() {
            if (tab != 1) return;
            fetchLive();
            liveHandler.postDelayed(this, 15000);
        }
    };
    boolean scanning = false;
    String lastSummary = "";
    List<Engine.Signal> lastSignals;
    Updater.Info pendingUpdate;
    // referensi view tab pengaturan (null bila tab lain aktif)
    EditText modalIn, riskIn, kursIn, intervalIn;
    TextView updateView;
    // ---- tab Wallet ----
    Wallet wallet;
    int walletExchange = 0;
    EditText walletKeyIn, walletSecretIn, walletPassIn, walletAddrIn;
    TextView walletResult;
    LinearLayout riskPreview;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
        wallet = new Wallet(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        headerBox = buildHeader();
        root.addView(headerBox);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        navBar = buildNav();
        root.addView(navBar);
        setContentView(root);
        render();
    }

    @Override protected void onResume() { super.onResume(); render(); }
    @Override protected void onPause() { super.onPause(); liveHandler.removeCallbacks(liveLoop); }

    // ================= helpers =================
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    GradientDrawable round(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }
    GradientDrawable gradient(int top, int bottom, int radiusDp) {
        GradientDrawable g = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), BORDER);
        return g;
    }
    LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    LinearLayout.LayoutParams lpM(int top, int bottom) {
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(top), 0, dp(bottom));
        return p;
    }
    View spacer(int h) { View v = new View(this); v.setLayoutParams(lp(1, dp(h))); return v; }
    View divider() {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(lpM(10, 10));
        v.getLayoutParams().height = dp(1);
        return v;
    }

    TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setLineSpacing(0, 1.12f);
        return t;
    }
    TextView label(String s) { // label kecil huruf kapital
        TextView t = text(s.toUpperCase(Locale.US), 11, FAINT, true);
        t.setLetterSpacing(0.12f);
        return t;
    }
    LinearLayout cardBox() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(SURFACE, BORDER, 16));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setLayoutParams(lpM(0, 12));
        return c;
    }
    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }
    TextView chip(String s, int fg, int bg) {
        TextView t = text(s, 11, fg, true);
        t.setBackground(round(bg, 0, 20));
        t.setPadding(dp(9), dp(3), dp(9), dp(3));
        return t;
    }
    Button primaryBtn(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(ON_GOLD);
        b.setBackground(round(GOLD, 0, 14));
        b.setPadding(dp(16), dp(13), dp(16), dp(13));
        b.setLayoutParams(lpM(0, 10));
        b.setOnClickListener(l);
        return b;
    }
    Button ghostBtn(String s, int fg, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(fg);
        b.setBackground(round(SURFACE2, BORDER, 14));
        b.setPadding(dp(16), dp(11), dp(16), dp(11));
        b.setLayoutParams(lpM(0, 10));
        b.setOnClickListener(l);
        return b;
    }
    int scoreColor(double score) {
        if (score >= 60) return GREEN;
        if (score >= 25) return Color.rgb(132, 204, 22);
        if (score >= -20) return AMBER;
        return RED;
    }
    static int alpha(int color, int a) { return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color)); }

    // ================= header + nav =================
    LinearLayout buildHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setBackgroundColor(BG);
        h.setPadding(dp(16), dp(14), dp(16), dp(10));
        LinearLayout top = row();
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView brand = text("AUTO TRADING", 19, TXT, true);
        brand.setLetterSpacing(0.04f);
        titles.addView(brand);
        titles.addView(text("Crypto + Gold Terminal", 12, GOLD, true));
        top.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(chip("PAPER", ON_GOLD, GOLD));
        h.addView(top);
        headerStatus = text("", 12, MUT, false);
        headerStatus.setPadding(0, dp(6), 0, 0);
        h.addView(headerStatus);
        View line = new View(this);
        line.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams ll = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        ll.setMargins(0, dp(10), 0, 0);
        line.setLayoutParams(ll);
        h.addView(line);
        return h;
    }

    LinearLayout buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(SURFACE);
        nav.setPadding(dp(6), dp(6), dp(6), dp(8));
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(4), dp(6), dp(4), dp(4));
            TextView icon = text(TAB_ICONS[i], 17, MUT, true);
            icon.setGravity(Gravity.CENTER);
            TextView name = text(TABS[i], 9, MUT, true);
            name.setGravity(Gravity.CENTER);
            item.addView(icon);
            item.addView(name);
            item.setOnClickListener(v -> { tab = idx; liveHandler.removeCallbacks(liveLoop); render(); });
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }
    void paintNav() {
        for (int i = 0; i < navBar.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) navBar.getChildAt(i);
            boolean active = i == tab;
            item.setBackground(active ? round(alpha(GOLD, 26), 0, 12) : null);
            ((TextView) item.getChildAt(0)).setTextColor(active ? GOLD : FAINT);
            ((TextView) item.getChildAt(1)).setTextColor(active ? TXT : FAINT);
        }
    }
    void paintHeader() {
        double value = Engine.portfolioValue(this, lastSignals);
        double pnl = value - store.modal();
        String mesin = store.killSwitch() ? "⛔ Kill switch aktif"
            : store.serviceOn() ? "● Mesin jalan · scan tiap " + store.intervalMin() + " mnt"
            : "○ Mesin mati";
        headerStatus.setText("Saldo paper " + Store.rp(value) + "  ·  "
            + (pnl >= 0 ? "+" : "") + Store.rp(pnl) + "  ·  " + mesin);
    }

    void render() {
        if (content == null) return;
        modalIn = riskIn = kursIn = intervalIn = null;
        updateView = null;
        walletKeyIn = walletSecretIn = walletPassIn = walletAddrIn = null;
        walletResult = null;
        content.removeAllViews();
        paintNav(); paintHeader();
        if (tab != 1) liveHandler.removeCallbacks(liveLoop);
        switch (tab) {
            case 0: renderDashboard(); break;
            case 1: renderLive(); break;
            case 2: renderScanner(); break;
            case 3: renderPositions(); break;
            case 4: renderWallet(); break;
            case 5: renderJournal(); break;
            default: renderSettings(); break;
        }
    }

    // ================= Dashboard =================
    void renderDashboard() {
        double value = Engine.portfolioValue(this, lastSignals);
        double pnl = value - store.modal();
        double pnlPct = store.modal() > 0 ? pnl / store.modal() * 100 : 0;
        int posCount = store.positions().length();

        // Hero portofolio
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(gradient(Color.rgb(24, 34, 56), SURFACE, 20));
        hero.setPadding(dp(18), dp(16), dp(18), dp(16));
        hero.setLayoutParams(lpM(0, 12));
        LinearLayout heroTop = row();
        heroTop.addView(label("Nilai portofolio paper"));
        View sp = new View(this);
        heroTop.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        heroTop.addView(chip("v" + Updater.currentVersion(this), MUT, alpha(BORDER, 160)));
        hero.addView(heroTop);
        TextView big = text(Store.rp(value), 30, TXT, true);
        big.setPadding(0, dp(4), 0, dp(2));
        hero.addView(big);
        int pnlColor = pnl >= 0 ? GREEN : RED;
        hero.addView(text((pnl >= 0 ? "▲ +" : "▼ ") + Store.rp(pnl) + "  (" + String.format(Locale.US, "%+.2f%%", pnlPct)
            + ") dari modal " + Store.rp(store.modal()), 13, pnlColor, true));
        hero.addView(spacer(12));
        LinearLayout stats = row();
        stats.addView(statBox("Cash", Store.rp(store.cash())), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(statBox("Realized", (store.realized() >= 0 ? "+" : "") + Store.rp(store.realized())), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Store.RiskPlan plan = store.plan();
        stats.addView(statBox("Posisi", posCount + " / " + plan.maxPositions), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(statBox("Risiko", Store.RiskPlan.trimPct(plan.riskPct) + "%"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(stats);
        content.addView(hero);

        // Status mesin + aksi
        LinearLayout mesin = cardBox();
        LinearLayout mTop = row();
        mTop.addView(label("Mesin auto paper"));
        View sp2 = new View(this); mTop.addView(sp2, new LinearLayout.LayoutParams(0, 1, 1f));
        if (store.killSwitch()) mTop.addView(chip("KILL SWITCH", Color.WHITE, RED));
        else if (store.serviceOn()) mTop.addView(chip("● JALAN", GREEN, alpha(GREEN, 30)));
        else mTop.addView(chip("MATI", MUT, alpha(BORDER, 160)));
        mesin.addView(mTop);
        LinearLayout modeRow = row();
        modeRow.setPadding(0, dp(8), 0, dp(2));
        modeRow.addView(text("Mode sensitivitas", 12, MUT, false));
        View spm = new View(this); modeRow.addView(spm, new LinearLayout.LayoutParams(0, 1, 1f));
        modeRow.addView(chip(store.sensitivityLabel(), GOLD, alpha(GOLD, 28)));
        mesin.addView(modeRow);
        long at = store.p.getLong("lastScanAt", 0);
        String last = store.p.getString("lastScan", "");
        mesin.addView(text(at > 0
            ? "Scan terakhir " + new SimpleDateFormat("dd MMM HH:mm", Locale.US).format(new Date(at)) + "\n" + last
            : "Belum ada scan. Tekan tombol di bawah buat ambil harga asli Kraken, deteksi arah naik/turun, dan nilai syarat auto long/short mode " + store.sensitivityLabel() + ".",
            13, MUT, false));
        content.addView(mesin);

        Button scanBtn = primaryBtn(scanning ? "Lagi scan harga asli…" : "◎  Scan sekarang + jalankan auto paper", v -> scanNow());
        scanBtn.setEnabled(!scanning);
        content.addView(riskCard(plan, posCount));
        content.addView(scanBtn);
        LinearLayout two = row();
        Button svc = ghostBtn(store.serviceOn() ? "⏹ Stop latar belakang" : "▶ Nyalakan latar belakang", TXT, v -> toggleService());
        svc.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button kill = ghostBtn(store.killSwitch() ? "Kill switch: MATIKAN" : "⛔ Kill switch", store.killSwitch() ? GREEN : RED, v -> toggleKill());
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        kp.setMargins(dp(10), 0, 0, dp(10));
        kill.setLayoutParams(kp);
        two.addView(svc); two.addView(kill);
        content.addView(two);

        // Sinyal teratas / empty state
        content.addView(sectionTitle("Sinyal teratas"));
        if (lastSignals == null || lastSignals.isEmpty()) {
            content.addView(emptyState("◎", "Belum ada data pasar",
                "Scan dulu bre. Mesin nilai BTC, ETH, SOL, XRP, ADA, LINK, AVAX, DOGE, dan emas pakai harga asli Kraken: lagi naik pasang LONG, lagi turun pasang SHORT (paper), sideways TUNGGU. Jalan kalau lolos mode " + store.sensitivityLabel() + "."));
        } else {
            int n = Math.min(3, lastSignals.size());
            for (int i = 0; i < n; i++) content.addView(assetCard(lastSignals.get(i), true));
            content.addView(ghostBtn("Lihat semua 9 aset di Scanner →", GOLD, v -> { tab = 2; render(); }));
        }
        content.addView(text("Mode paper: duit bohongan, data harga asli. SHORT di sini simulasi belajar, bukan margin asli. Bukan nasihat keuangan, nggak ada eksekusi uang asli.",
            11, FAINT, false));
    }
    LinearLayout statBox(String k, String v) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.addView(label(k));
        TextView val = text(v, 14, TXT, true);
        val.setPadding(0, dp(2), 0, 0);
        b.addView(val);
        return b;
    }
    TextView sectionTitle(String s) {
        TextView t = text(s, 16, TXT, true);
        t.setPadding(0, dp(6), 0, dp(10));
        return t;
    }
    LinearLayout emptyState(String icon, String title, String body) {
        LinearLayout c = cardBox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView ic = text(icon, 30, GOLD, true); ic.setGravity(Gravity.CENTER);
        TextView ti = text(title, 15, TXT, true); ti.setGravity(Gravity.CENTER);
        ti.setPadding(0, dp(6), 0, dp(4));
        TextView bo = text(body, 13, MUT, false); bo.setGravity(Gravity.CENTER);
        c.addView(ic); c.addView(ti); c.addView(bo);
        return c;
    }


    /** Kartu ringkasan risk manager otomatis (Dashboard). */
    LinearLayout riskCard(Store.RiskPlan plan, int posCount) {
        LinearLayout c = cardBox();
        LinearLayout top = row();
        top.addView(label("Risk manager otomatis"));
        View sp = new View(this); top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(chip(plan.tier.toUpperCase(Locale.US), GOLD, alpha(GOLD, 28)));
        c.addView(top);
        c.addView(text("Modal " + Store.rp(plan.modal) + " → risiko maks " + Store.rp(plan.riskIdr)
            + "/posisi (" + Store.RiskPlan.trimPct(plan.riskPct) + "%" + (plan.manual ? ", manual" : ", otomatis aman") + ")"
            + " · posisi " + posCount + "/" + plan.maxPositions
            + " · eksposur maks " + Store.rp(plan.maxExposureIdr) + " (" + Store.RiskPlan.trimPct(plan.exposurePct) + "%)"
            + " · cadangan cash " + Store.rp(plan.reserveIdr) + " nggak diganggu"
            + " · cap " + Store.rp(plan.perPositionCapIdr) + "/posisi. TP selalu 2× jarak SL (R:R 1:2)."
            + " Gerbang masuk: mode " + store.sensitivityLabel() + ".",
            13, MUT, false));
        return c;
    }

    /** Isi preview hitungan dari modal yang lagi diketik (Pengaturan). */
    void fillRiskPreview(LinearLayout box, double modal, double manualRisk) {
        box.removeAllViews();
        if (modal < 10000) {
            box.addView(text("Ketik modal minimal Rp10.000, hitungannya langsung muncul di sini bre.", 13, MUT, false));
            return;
        }
        Store.RiskPlan plan = Store.RiskPlan.of(modal, manualRisk);
        LinearLayout top = row();
        top.addView(label("Rencana otomatis buat modal ini"));
        View sp = new View(this); top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(chip(plan.tier.toUpperCase(Locale.US), GOLD, alpha(GOLD, 28)));
        box.addView(top);
        box.addView(spacer(8));
        String[][] rows = {
            {"Risiko maks per posisi", Store.rp(plan.riskIdr) + "  (" + Store.RiskPlan.trimPct(plan.riskPct) + "% modal"
                + (plan.manual ? ", manual" : ", otomatis") + ")"},
            {"Maks posisi barengan", plan.maxPositions + " posisi"},
            {"Total eksposur maks", Store.rp(plan.maxExposureIdr) + "  (" + Store.RiskPlan.trimPct(plan.exposurePct) + "% modal)"},
            {"Cadangan cash (nggak diganggu)", Store.rp(plan.reserveIdr) + "  (" + Store.RiskPlan.trimPct(plan.reservePct) + "%)"},
            {"Cap ukuran per posisi", Store.rp(plan.perPositionCapIdr)},
        };
        for (String[] r : rows) {
            LinearLayout line = row();
            line.setPadding(0, dp(3), 0, dp(3));
            line.addView(text(r[0], 13, MUT, false));
            View sp2 = new View(this); line.addView(sp2, new LinearLayout.LayoutParams(0, 1, 1f));
            line.addView(text(r[1], 13, TXT, true));
            box.addView(line);
        }
        box.addView(divider());
        box.addView(label("Contoh pasang posisi (TP = 2× SL)"));
        box.addView(spacer(6));
        double[] examples = {0.02, 0.03, 0.04};
        for (double slPct : examples) {
            double[] sz = plan.sizeFor(slPct);
            box.addView(text("SL -" + Store.RiskPlan.trimPct(slPct * 100) + "% → pasang " + Store.rp(sz[0])
                + " · rugi maks " + Store.rp(sz[1])
                + " · TP +" + Store.RiskPlan.trimPct(slPct * 200) + "% target +" + Store.rp(sz[2]),
                13, TXT, false));
        }
        box.addView(spacer(6));
        box.addView(text("Di pasar nyata jarak SL dihitung dari ATR/support (maks 4%), ukuran posisi menyesuaikan biar rugi maks tetap segitu. Mesin nolak posisi baru kalau batas posisi/eksposur/cadangan sudah kena.",
            12, MUT, false));
    }
    double parseNum(EditText e) {
        try { return Double.parseDouble(e.getText().toString().replace(',', '.').replaceAll("[^0-9.]", "")); }
        catch (Exception ex) { return 0; }
    }

    // ================= Live =================
    void renderLive() {
        livePriceViews.clear(); liveChangeViews.clear();
        content.addView(sectionTitle("Live trading + chart"));
        content.addView(text("Harga asli Kraken, refresh tiap 15 detik selama tab ini dibuka. Arah terdeteksi otomatis: naik LONG, turun SHORT (paper), sideways TUNGGU.",
            13, MUT, false));
        content.addView(spacer(10));

        // pemilih aset
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = row();
        for (int i = 0; i < Engine.SYMBOLS.length; i++) {
            final int idx = i;
            TextView c = chip(Engine.SYMBOLS[i], liveIdx == i ? ON_GOLD : MUT, liveIdx == i ? GOLD : SURFACE2);
            c.setPadding(dp(14), dp(7), dp(14), dp(7));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMargins(0, 0, dp(8), 0);
            c.setLayoutParams(cp);
            c.setOnClickListener(v -> { liveIdx = idx; liveCandles = null; render(); });
            chips.addView(c);
        }
        hs.addView(chips);
        content.addView(hs);
        content.addView(spacer(10));

        // kartu chart
        LinearLayout chartCard = cardBox();
        LinearLayout head = row();
        LinearLayout headL = new LinearLayout(this);
        headL.setOrientation(LinearLayout.VERTICAL);
        headL.addView(text(Engine.SYMBOLS[liveIdx] + " · " + Engine.NAMES[liveIdx], 16, TXT, true));
        liveHeadMeta = text("Memuat chart…", 12, MUT, false);
        headL.addView(liveHeadMeta);
        head.addView(headL, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        liveHeadPrice = text("—", 18, TXT, true);
        head.addView(liveHeadPrice);
        chartCard.addView(head);
        chartCard.addView(spacer(8));
        LinearLayout tfRow = row();
        int[] tfs = {60, 240, 1440};
        String[] tfNames = {"1 jam", "4 jam", "Harian"};
        for (int i = 0; i < tfs.length; i++) {
            final int tf = tfs[i];
            TextView c = chip(tfNames[i], liveTf == tf ? ON_GOLD : MUT, liveTf == tf ? GOLD : SURFACE2);
            c.setPadding(dp(14), dp(6), dp(14), dp(6));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMargins(0, 0, dp(8), 0);
            c.setLayoutParams(cp);
            c.setOnClickListener(v -> { liveTf = tf; liveCandles = null; render(); });
            tfRow.addView(c);
        }
        View tfSp = new View(this); tfRow.addView(tfSp, new LinearLayout.LayoutParams(0, 1, 1f));
        tfRow.addView(text("EMA9 emas · EMA21 biru", 11, FAINT, false));
        chartCard.addView(tfRow);
        chartCard.addView(spacer(8));
        liveChart = new CandleChartView(this);
        liveChart.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(290)));
        if (liveCandles != null) liveChart.setData(liveCandles);
        chartCard.addView(liveChart);
        liveUpdated = text("", 11, FAINT, false);
        liveUpdated.setPadding(0, dp(8), 0, 0);
        chartCard.addView(liveUpdated);
        content.addView(chartCard);

        // harga live 9 aset
        content.addView(sectionTitle("Harga live 9 aset"));
        LinearLayout prices = cardBox();
        for (int i = 0; i < Engine.SYMBOLS.length; i++) {
            final int idx = i;
            String sym = Engine.SYMBOLS[i];
            LinearLayout r = row();
            r.setPadding(0, dp(7), 0, dp(7));
            r.addView(text(sym, 14, TXT, true));
            TextView nm = text("  " + Engine.NAMES[i], 12, MUT, false);
            r.addView(nm);
            View sp = new View(this); r.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
            TextView pv = text(livePriceMap.containsKey(sym) ? Store.usd(livePriceMap.get(sym)) : "—", 14, TXT, true);
            livePriceViews.put(sym, pv);
            r.addView(pv);
            Double ch = liveChangeMap.get(sym);
            TextView cv = text(ch == null ? "" : String.format(Locale.US, "  %s %+.2f%%", ch >= 0 ? "▲" : "▼", ch),
                12, ch != null && ch < 0 ? RED : GREEN, true);
            liveChangeViews.put(sym, cv);
            r.addView(cv);
            r.setOnClickListener(v -> { liveIdx = idx; liveCandles = null; render(); });
            prices.addView(r);
            if (i < Engine.SYMBOLS.length - 1) {
                View line = new View(this);
                line.setBackgroundColor(alpha(BORDER, 140));
                line.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
                prices.addView(line);
            }
        }
        content.addView(prices);

        // arah terdeteksi
        content.addView(sectionTitle("Arah terdeteksi otomatis"));
        liveDirBox = new LinearLayout(this);
        liveDirBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(liveDirBox);
        fillDirectionBox();

        // posisi live
        content.addView(sectionTitle("Posisi terbuka (PnL live)"));
        livePosBox = new LinearLayout(this);
        livePosBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(livePosBox);
        fillLivePositions();
        content.addView(text("SHORT di sini simulasi paper buat belajar membaca tren turun, bukan margin asli. Mesin tetap dibatasi risk manager modal + mode " + store.sensitivityLabel() + " per arah.",
            11, FAINT, false));

        liveHandler.removeCallbacks(liveLoop);
        liveHandler.post(liveLoop);
        if (lastSignals == null && !scanning) scanNow();
    }

    void fillDirectionBox() {
        if (liveDirBox == null) return;
        liveDirBox.removeAllViews();
        if (lastSignals == null || lastSignals.isEmpty()) {
            liveDirBox.addView(emptyState("◎", "Arah belum terdeteksi",
                scanning ? "Lagi scan harga asli…" : "Scan dulu bre, arah 9 aset langsung kebaca di sini."));
            if (!scanning) {
                Button b = primaryBtn("◎  Scan arah sekarang", v -> scanNow());
                liveDirBox.addView(b);
            }
            return;
        }
        LinearLayout card = cardBox();
        for (Engine.Signal sig : lastSignals) {
            LinearLayout r = row();
            r.setPadding(0, dp(6), 0, dp(6));
            r.addView(text(sig.symbol, 14, TXT, true));
            View sp = new View(this); r.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
            r.addView(text(String.format(Locale.US, "skor %.0f · %d/9 · inti %d/5", sig.score, sig.gatesPassed, sig.corePassed), 12, MUT, false));
            int dc = sig.side > 0 ? GREEN : sig.side < 0 ? RED : AMBER;
            TextView dcChip = chip(sig.side > 0 ? "▲ NAIK · LONG" : sig.side < 0 ? "▼ TURUN · SHORT" : "◆ SIDEWAYS",
                dc, alpha(dc, 30));
            LinearLayout.LayoutParams dcp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dcp.setMargins(dp(10), 0, 0, 0);
            dcChip.setLayoutParams(dcp);
            r.addView(dcChip);
            final int idx = java.util.Arrays.asList(Engine.SYMBOLS).indexOf(sig.symbol);
            r.setOnClickListener(v -> { if (idx >= 0) { liveIdx = idx; liveCandles = null; render(); } });
            card.addView(r);
        }
        liveDirBox.addView(card);
    }

    void fillLivePositions() {
        if (livePosBox == null) return;
        livePosBox.removeAllViews();
        List<JSONObject> positions = Store.toList(store.positions());
        if (positions.isEmpty()) {
            livePosBox.addView(emptyState("▦", "Belum ada posisi live",
                "Kalau ada tren naik/turun yang lolos mode " + store.sensitivityLabel() + ", mesin buka posisi paper searah tren dan PnL-nya bergerak di sini."));
            return;
        }
        for (JSONObject pos : positions) livePosBox.addView(positionCard(pos, true));
    }

    /** Ambil harga live + candle chart terpilih. Dipanggil berkala selama tab Live terbuka. */
    void fetchLive() {
        if (liveFetching) return;
        liveFetching = true;
        final int idx = liveIdx, tf = liveTf;
        new Thread(() -> {
            List<Engine.LivePrice> prices = null;
            List<Engine.Candle> candles = null;
            String err = null;
            try { prices = Engine.livePrices(); } catch (Exception e) { err = e.getMessage(); }
            try { candles = Engine.candles(idx, tf); } catch (Exception e) { if (err == null) err = e.getMessage(); }
            final List<Engine.LivePrice> fPrices = prices;
            final List<Engine.Candle> fCandles = candles;
            final String fErr = err;
            runOnUiThread(() -> {
                liveFetching = false;
                if (tab != 1) return;
                if (fPrices != null) {
                    for (Engine.LivePrice lp : fPrices) {
                        Double prev = livePriceMap.get(lp.symbol);
                        livePriceMap.put(lp.symbol, lp.price);
                        liveChangeMap.put(lp.symbol, lp.change24);
                        TextView pv = livePriceViews.get(lp.symbol);
                        if (pv != null) {
                            pv.setText(Store.usd(lp.price));
                            if (prev != null && lp.price != prev) {
                                pv.setTextColor(lp.price > prev ? GREEN : RED);
                                pv.postDelayed(() -> pv.setTextColor(TXT), 1400);
                            }
                        }
                        TextView cv = liveChangeViews.get(lp.symbol);
                        if (cv != null) {
                            cv.setText(String.format(Locale.US, "  %s %+.2f%%", lp.change24 >= 0 ? "▲" : "▼", lp.change24));
                            cv.setTextColor(lp.change24 >= 0 ? GREEN : RED);
                        }
                        if (lp.symbol.equals(Engine.SYMBOLS[liveIdx]) && liveHeadPrice != null) {
                            Double prevHead = prev;
                            liveHeadPrice.setText(Store.usd(lp.price));
                            if (prevHead != null && lp.price != prevHead) {
                                liveHeadPrice.setTextColor(lp.price > prevHead ? GREEN : RED);
                                liveHeadPrice.postDelayed(() -> liveHeadPrice.setTextColor(TXT), 1400);
                            }
                        }
                    }
                }
                if (fCandles != null && idx == liveIdx && tf == liveTf) {
                    liveCandles = fCandles;
                    if (liveChart != null) liveChart.setData(fCandles);
                    if (liveHeadMeta != null && !fCandles.isEmpty()) {
                        Engine.Candle last = fCandles.get(fCandles.size() - 1);
                        liveHeadMeta.setText((liveTf == 60 ? "1 jam" : liveTf == 240 ? "4 jam" : "Harian")
                            + " · O " + Store.usd(last.o) + " H " + Store.usd(last.h)
                            + " L " + Store.usd(last.l) + " C " + Store.usd(last.c));
                    }
                }
                if (liveUpdated != null) {
                    liveUpdated.setText(fErr != null && fPrices == null
                        ? "Gagal ambil data live: " + fErr + " (coba lagi otomatis 15 detik)"
                        : "Terakhir update " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())
                            + " WIB · sumber Kraken · refresh 15 detik");
                }
                fillLivePositions();
                paintHeader();
            });
        }).start();
    }

    // ================= Scanner =================
    void renderScanner() {
        content.addView(sectionTitle("Scanner sinyal"));
        content.addView(text("Arah terdeteksi otomatis: NAIK = pasang LONG, TURUN = pasang SHORT (paper), SIDEWAYS = TUNGGU. Mode aktif: " + store.sensitivityLabel() + " — syarat inti (skor, EMA, TF searah, RSI, tanpa divergensi berlawanan) wajib lolos semua, pendukung (ADX, volume, ruang, stabil) boleh kendor di mode Seimbang. Ketuk kartu buat bedah.",
            13, MUT, false));
        content.addView(spacer(10));
        LinearLayout chips = row();
        String[] modes = {"Skor", "% 24 jam", "Syarat"};
        for (int i = 0; i < modes.length; i++) {
            final int m = i;
            TextView c = chip(modes[i], sortMode == i ? ON_GOLD : MUT, sortMode == i ? GOLD : SURFACE2);
            c.setPadding(dp(14), dp(7), dp(14), dp(7));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMargins(0, 0, dp(8), 0);
            c.setLayoutParams(cp);
            c.setOnClickListener(v -> { sortMode = m; render(); });
            chips.addView(c);
        }
        content.addView(chips);
        content.addView(spacer(12));

        if (lastSignals == null || lastSignals.isEmpty()) {
            content.addView(emptyState("◎", "Scanner belum jalan",
                "Tekan Scan sekarang buat ambil harga asli 9 aset dari Kraken."));
            Button b = primaryBtn(scanning ? "Lagi scan…" : "◎  Scan sekarang", v -> scanNow());
            b.setEnabled(!scanning);
            content.addView(b);
            return;
        }
        List<Engine.Signal> sorted = new ArrayList<>(lastSignals);
        if (sortMode == 1) Collections.sort(sorted, (a, b) -> Double.compare(b.change24, a.change24));
        else if (sortMode == 2) Collections.sort(sorted, (a, b) -> b.gatesPassed - a.gatesPassed);
        else Collections.sort(sorted, (a, b) -> Double.compare(Math.abs(b.score), Math.abs(a.score)));
        for (Engine.Signal s : sorted) content.addView(assetCard(s, false));
        Button b = primaryBtn(scanning ? "Lagi scan…" : "◎  Scan ulang + jalankan auto paper", v -> scanNow());
        b.setEnabled(!scanning);
        content.addView(b);
    }

    LinearLayout assetCard(Engine.Signal s, boolean compact) {
        LinearLayout card = cardBox();
        boolean open = s.symbol.equals(expanded) && !compact;
        LinearLayout top = row();

        // avatar simbol
        TextView av = text(s.symbol.equals("GOLD") ? "Au" : s.symbol.substring(0, Math.min(2, s.symbol.length())),
            13, s.symbol.equals("GOLD") ? ON_GOLD : GOLD, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(round(s.symbol.equals("GOLD") ? GOLD : alpha(GOLD, 28), 0, 12));
        LinearLayout.LayoutParams avp = lp(dp(44), dp(44));
        avp.setMargins(0, 0, dp(12), 0);
        av.setLayoutParams(avp);
        top.addView(av);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout nameRow = row();
        nameRow.addView(text(s.symbol, 16, TXT, true));
        TextView nm = text("  " + s.name + "  ", 12, MUT, false);
        nameRow.addView(nm);
        int dc = s.side > 0 ? GREEN : s.side < 0 ? RED : AMBER;
        nameRow.addView(chip(s.side > 0 ? "▲ NAIK · LONG" : s.side < 0 ? "▼ TURUN · SHORT" : "◆ SIDEWAYS",
            dc, alpha(dc, 30)));
        mid.addView(nameRow);
        mid.addView(text(Store.usd(s.price), 15, TXT, true));
        top.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        SparklineView spark = new SparklineView(this);
        spark.setData(s.spark, s.change24 >= 0 ? GREEN : RED);
        LinearLayout.LayoutParams spp = lp(dp(76), dp(36));
        spp.setMargins(dp(6), 0, dp(10), 0);
        spark.setLayoutParams(spp);
        top.addView(spark);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        int sc = scoreColor(s.score);
        TextView badge = chip(String.format(Locale.US, "%.0f", s.score), sc, alpha(sc, 34));
        badge.setTextSize(14);
        badge.setPadding(dp(11), dp(4), dp(11), dp(4));
        right.addView(badge);
        TextView chg = text(String.format(Locale.US, "%s %+.2f%%", s.change24 >= 0 ? "▲" : "▼", s.change24),
            12, s.change24 >= 0 ? GREEN : RED, true);
        chg.setPadding(0, dp(5), 0, 0);
        right.addView(chg);
        top.addView(right);
        card.addView(top);

        // verdict + progress syarat
        card.addView(spacer(10));
        LinearLayout vRow = row();
        int vc = s.eligible ? GREEN : s.side != 0 ? AMBER : MUT;
        vRow.addView(chip(s.verdict, vc, alpha(vc, 30)));
        View sp = new View(this); vRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        vRow.addView(text(s.gatesPassed + "/9 · inti " + s.corePassed + "/5", 12, MUT, true));
        card.addView(vRow);
        card.addView(spacer(8));
        BarView bar = new BarView(this);
        bar.setProgress(s.gatesPassed / 9f, s.eligible ? GREEN : GOLD);
        bar.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
        card.addView(bar);

        if (open) {
            card.addView(divider());
            LinearLayout grid1 = row();
            grid1.addView(metric("RSI (4j)", String.format(Locale.US, "%.0f", s.rsi)), weight1());
            grid1.addView(metric("ADX", String.format(Locale.US, "%.0f", s.adx)), weight1());
            grid1.addView(metric("Volume", String.format(Locale.US, "x%.2f", s.volRatio)), weight1());
            grid1.addView(metric("Stabil", s.stable + "/" + s.requiredStable), weight1());
            card.addView(grid1);
            card.addView(spacer(10));
            LinearLayout grid2 = row();
            grid2.addView(metric("EMA9", Store.usd(s.ema9)), weight1());
            grid2.addView(metric("EMA21", Store.usd(s.ema21)), weight1());
            grid2.addView(metric("Support", Store.usd(s.support)), weight1());
            grid2.addView(metric("Resistance", Store.usd(s.resistance)), weight1());
            card.addView(grid2);
            card.addView(divider());
            card.addView(label("Papan syarat " + (s.side < 0 || (s.side == 0 && s.score < 0) ? "SHORT (pasang turun, paper)" : "LONG (pasang naik)")
                + " · mode " + s.modeLabel()));
            card.addView(text("Inti " + s.corePassed + "/5 wajib lolos semua · total " + s.gatesPassed + "/9"
                + (s.balancedMode ? " (Seimbang: minimal 7/9 + inti lengkap)" : " (Ketat: wajib 9/9)"),
                12, MUT, false));
            card.addView(spacer(6));
            for (int i = 0; i < 9; i++) {
                LinearLayout g = row();
                g.setPadding(0, dp(3), 0, dp(3));
                TextView ic = text(s.gates[i] ? "✓" : "✕", 13, s.gates[i] ? GREEN : RED, true);
                ic.setGravity(Gravity.CENTER);
                ic.setBackground(round(alpha(s.gates[i] ? GREEN : RED, 30), 0, 10));
                LinearLayout.LayoutParams ip = lp(dp(22), dp(22));
                ip.setMargins(0, 0, dp(10), 0);
                ic.setLayoutParams(ip);
                g.addView(ic);
                g.addView(text(s.gateNames[i], 13, s.gates[i] ? TXT : MUT, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                boolean core = Engine.Signal.GATE_CORE[i];
                g.addView(chip(core ? "INTI" : "pendukung", core ? GOLD : MUT,
                    alpha(core ? GOLD : BORDER, core ? 28 : 140)));
                card.addView(g);
            }
            card.addView(divider());
            Store.RiskPlan plan = store.plan();
            int planSide = s.side != 0 ? s.side : (s.score < 0 ? -1 : 1);
            double slDist = Engine.planSlDist(s, planSide);
            double slPct = s.price > 0 ? slDist / s.price : 0;
            double[] sz = plan.sizeFor(slPct);
            card.addView(label("Rencana " + (planSide > 0 ? "LONG" : "SHORT paper") + " kalau lolos (modal " + Store.rp(plan.modal) + ")"));
            card.addView(spacer(6));
            card.addView(text("Pasang " + Store.rp(sz[0]) + " · SL " + Store.usd(s.price - planSide * slDist)
                + " (" + (planSide > 0 ? "-" : "+") + String.format(Locale.US, "%.1f", slPct * 100) + "%, rugi maks " + Store.rp(sz[1]) + ")"
                + " · TP " + Store.usd(s.price + planSide * slDist * 2)
                + " (" + (planSide > 0 ? "+" : "-") + String.format(Locale.US, "%.1f", slPct * 200) + "%, target +" + Store.rp(sz[2]) + ")",
                13, TXT, false));
            if (!s.eligible) {
                card.addView(spacer(8));
                String miss;
                if (s.corePassed < 5) miss = "Syarat inti baru " + s.corePassed + "/5 — inti wajib lolos semua di mode apa pun, jadi mesin nahan diri. Itu rem pengamannya.";
                else if (s.balancedMode) miss = "Inti sudah lengkap, total baru " + s.gatesPassed + "/9. Mode Seimbang butuh minimal 7/9, kurang " + (7 - s.gatesPassed) + " pendukung lagi.";
                else miss = "Kurang " + (9 - s.gatesPassed) + " syarat lagi. Mode Ketat wajib 9/9, mesin nahan diri sampai semuanya hijau.";
                card.addView(text(miss, 12, MUT, false));
            }
        } else if (!compact) {
            TextView hint = text("Ketuk buat bedah 9 syaratnya  ›", 11, FAINT, false);
            hint.setPadding(0, dp(8), 0, 0);
            card.addView(hint);
        }
        if (!compact) {
            card.setOnClickListener(v -> { expanded = open ? null : s.symbol; render(); });
        }
        return card;
    }
    LinearLayout.LayoutParams weight1() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }
    LinearLayout metric(String k, String v) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.addView(label(k));
        TextView val = text(v, 13, TXT, true);
        val.setPadding(0, dp(2), 0, 0);
        b.addView(val);
        return b;
    }

    // ================= Posisi =================
    void renderPositions() {
        content.addView(sectionTitle("Posisi paper terbuka"));
        List<JSONObject> positions = Store.toList(store.positions());
        if (positions.isEmpty()) {
            content.addView(emptyState("▦", "Belum ada posisi",
                "Mesin cuma buka posisi searah tren kalau ada aset yang lolos mode " + store.sensitivityLabel() + ": naik LONG, turun SHORT (paper). Sideways? Nahan diri juga keputusan yang bener."));
        }
        for (JSONObject pos : positions) content.addView(positionCard(pos, true));
        content.addView(spacer(4));
        content.addView(ghostBtn("Reset paper (modal balik utuh)", RED, v -> {
            store.resetPaper(); toast("Paper direset bre."); render();
        }));
    }

    /** Kartu posisi long/short. Harga: live bila ada, else sinyal terakhir, else harga masuk. */
    LinearLayout positionCard(JSONObject pos, boolean showClose) {
        String sym = pos.optString("symbol");
        int side = pos.optInt("side", 1);
        double entry = pos.optDouble("entry"), sl = pos.optDouble("sl"), tp = pos.optDouble("tp");
        double valueIdr = pos.optDouble("valueIdr"), qty = pos.optDouble("qty");
        Double live = livePriceMap.get(sym);
        Engine.Signal sig = lastSignals == null ? null : Engine.find(lastSignals, sym);
        double price = live != null ? live : sig != null ? sig.price : entry;
        double pnlIdr = side * (price - entry) * qty * store.kurs();
        double pnlPct = entry > 0 ? side * (price / entry - 1) * 100 : 0;

        LinearLayout card = cardBox();
        LinearLayout top = row();
        top.addView(text(sym, 17, TXT, true));
        TextView sideChip = chip(side > 0 ? "▲ LONG" : "▼ SHORT · PAPER",
            side > 0 ? GREEN : RED, alpha(side > 0 ? GREEN : RED, 30));
        LinearLayout.LayoutParams scp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scp.setMargins(dp(8), 0, 0, 0);
        sideChip.setLayoutParams(scp);
        top.addView(sideChip);
        View sp = new View(this); top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        int pc = pnlIdr >= 0 ? GREEN : RED;
        top.addView(chip((pnlIdr >= 0 ? "+" : "") + Store.rp(pnlIdr)
            + String.format(Locale.US, " (%+.2f%%)", pnlPct), pc, alpha(pc, 30)));
        card.addView(top);
        card.addView(text("Masuk " + Store.usd(entry) + " · sekarang " + Store.usd(price)
            + (live != null ? " (live)" : "")
            + " · nilai " + Store.rp(valueIdr)
            + (pos.has("score") ? " · skor masuk " + String.format(Locale.US, "%.0f", pos.optDouble("score")) : ""),
            13, MUT, false));
        card.addView(spacer(12));
        PositionBarView bar = new PositionBarView(this);
        bar.setLevels(sl, entry, tp, price);
        bar.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));
        card.addView(bar);
        LinearLayout lv = row();
        TextView leftT = text(side > 0 ? "SL " + Store.usd(sl) : "TP " + Store.usd(tp), 12, side > 0 ? RED : GREEN, true);
        TextView rightT = text(side > 0 ? "TP " + Store.usd(tp) : "SL " + Store.usd(sl), 12, side > 0 ? GREEN : RED, true);
        lv.addView(leftT);
        View sp2 = new View(this); lv.addView(sp2, new LinearLayout.LayoutParams(0, 1, 1f));
        lv.addView(text("Impas " + Store.usd(entry), 12, MUT, false));
        View sp3 = new View(this); lv.addView(sp3, new LinearLayout.LayoutParams(0, 1, 1f));
        lv.addView(rightT);
        card.addView(lv);
        boolean trailed = side > 0 ? sl >= entry : sl <= entry;
        if (trailed) {
            card.addView(spacer(6));
            card.addView(chip("SL sudah trailing ke impas — posisi ini nggak bisa rugi lagi", GREEN, alpha(GREEN, 26)));
        }
        if (showClose) {
            card.addView(spacer(10));
            Button close = ghostBtn("Tutup posisi sekarang (paper)", RED, v -> closeManual(sym));
            close.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.addView(close);
        }
        return card;
    }

    void closeManual(String sym) {
        Double live = livePriceMap.get(sym);
        Engine.Signal sig = lastSignals == null ? null : Engine.find(lastSignals, sym);
        double price = live != null ? live : sig != null ? sig.price : 0;
        if (price <= 0) { toast("Harga live belum ada bre, scan / buka tab Live dulu."); return; }
        toast(Engine.closePosition(this, sym, price));
        render();
    }

    // ================= Wallet =================
    void renderWallet() {
        content.addView(sectionTitle("Wallet — hubungkan akun real"));
        LinearLayout warn = new LinearLayout(this);
        warn.setOrientation(LinearLayout.VERTICAL);
        warn.setBackground(round(alpha(AMBER, 18), alpha(AMBER, 100), 16));
        warn.setPadding(dp(16), dp(14), dp(16), dp(14));
        warn.setLayoutParams(lpM(0, 12));
        warn.addView(label("Keamanan & Privasi"));
        warn.addView(text("• Seluruh data koneksi tersimpan aman di perangkat ini saja. API key terenkripsi dengan Android Keystore dan tidak pernah dikirim ke server kami — owner, admin, maupun pihak lain tidak dapat melihat atau mengaksesnya. Hanya Anda yang memegang kendali penuh atas data tersebut.\n"
            + "• Gunakan API key dengan izin trade-only dan tanpa izin penarikan (withdraw). Aktifkan whitelist IP pada exchange apabila tersedia untuk perlindungan tambahan.\n"
            + "• Aplikasi ini tidak pernah meminta seed phrase, private key, maupun kata sandi akun Anda. Jangan pernah membagikan data tersebut kepada siapa pun.\n"
            + "• Mode trading saat ini adalah paper/simulasi. Koneksi akun pada menu ini hanya digunakan untuk melihat saldo dan mempersiapkan akun; eksekusi order pada akun real belum diaktifkan.",
            13, TXT, false));
        content.addView(warn);

        // --- exchange ---
        LinearLayout ex = cardBox();
        ex.addView(label("Hubungkan exchange (API trade-only)"));
        ex.addView(spacer(10));
        LinearLayout chips = row();
        for (int i = 0; i < Wallet.EXCHANGES.length; i++) {
            final int idx = i;
            String name = Wallet.EXCHANGES[i];
            TextView c = chip(name + (wallet.hasKeys(name) ? " ✓" : ""),
                walletExchange == i ? ON_GOLD : MUT, walletExchange == i ? GOLD : SURFACE2);
            c.setPadding(dp(14), dp(7), dp(14), dp(7));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMargins(0, 0, dp(8), 0);
            c.setLayoutParams(cp);
            c.setOnClickListener(v -> { walletExchange = idx; render(); });
            chips.addView(c);
        }
        ex.addView(chips);
        String exName = Wallet.EXCHANGES[walletExchange];
        ex.addView(spacer(6));
        ex.addView(text(wallet.hasKeys(exName)
            ? "Status: API key tersimpan terenkripsi di HP ini (" + wallet.maskedKey(exName) + "). Isi ulang di bawah buat mengganti."
            : "Status: belum terhubung. Buat API key di " + exName + " dengan izin baca saldo + trade saja, withdraw MATI, lalu tempel di sini.",
            13, MUT, false));
        walletKeyIn = inputIn(ex, "API key " + exName, "", false, "tempel API key");
        walletKeyIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        walletSecretIn = inputIn(ex, "API secret " + exName, "", false, "tempel API secret");
        walletSecretIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (exName.equals("OKX")) {
            walletPassIn = inputIn(ex, "Passphrase API OKX", "", false, "passphrase yang kamu buat di OKX");
            walletPassIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        ex.addView(spacer(14));
        Button save = primaryBtn("Simpan terenkripsi di HP", v -> saveWalletKeys(exName));
        save.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ex.addView(save);
        LinearLayout two = row();
        Button test = ghostBtn("Tes koneksi + saldo (read-only)", TXT, v -> testWallet(exName));
        test.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button del = ghostBtn("Hapus key", RED, v -> {
            wallet.deleteKeys(exName);
            toast("API key " + exName + " dihapus dari HP ini.");
            render();
        });
        LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dp2.setMargins(dp(10), 0, 0, dp(10));
        del.setLayoutParams(dp2);
        two.addView(test); two.addView(del);
        ex.addView(two);
        ex.addView(text("Key disimpan terenkripsi Android Keystore di HP ini, nggak pernah di-upload/log. Tes saldo cuma membaca, nggak bisa order/withdraw dari aplikasi ini.",
            12, MUT, false));
        content.addView(ex);

        // --- web3 watch-only ---
        LinearLayout web3 = cardBox();
        web3.addView(label("Wallet Web3 / DEX (watch-only)"));
        web3.addView(text("Tempel ALAMAT PUBLIK aja (0x… buat Ethereum/EVM, atau alamat Solana). Aplikasi cuma membaca saldo alamat itu. Jangan pernah tempel seed phrase/private key — alamat publik itu yang aman dibagikan, seed phrase itu kunci brankasnya.",
            13, MUT, false));
        walletAddrIn = inputIn(web3, "Alamat publik", wallet.web3Address(), false, "0x… atau alamat Solana");
        web3.addView(spacer(14));
        LinearLayout two3 = row();
        Button save3 = primaryBtn("Simpan + cek saldo", v -> saveWeb3());
        save3.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button del3 = ghostBtn("Hapus alamat", RED, v -> {
            wallet.deleteWeb3Address();
            toast("Alamat watch-only dihapus.");
            render();
        });
        LinearLayout.LayoutParams dp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dp3.setMargins(dp(10), 0, 0, dp(10));
        del3.setLayoutParams(dp3);
        two3.addView(save3); two3.addView(del3);
        web3.addView(two3);
        content.addView(web3);

        // --- hasil + kesiapan ---
        LinearLayout res = cardBox();
        res.addView(label("Hasil tes koneksi"));
        walletResult = text("Belum ada tes. Simpan key/alamat, lalu tekan tes saldo.", 13, MUT, false);
        walletResult.setPadding(0, dp(8), 0, 0);
        res.addView(walletResult);
        content.addView(res);

        LinearLayout ready = cardBox();
        ready.addView(label("Checklist kesiapan akun real"));
        ready.addView(text("☐ API key trade-only, withdraw mati, whitelist IP\n"
            + "☐ Hasil paper konsisten untung beberapa minggu\n"
            + "☐ Modal real = duit dingin, siap hilang\n"
            + "☐ Kamu bilang gas + setuju tiap transaksi\n\n"
            + "Sampai seluruh poin terpenuhi, mesin tetap berjalan dalam mode paper/simulasi demi keamanan dana Anda.",
            13, MUT, false));
        content.addView(ready);
    }

    void saveWalletKeys(String exName) {
        String key = walletKeyIn == null ? "" : walletKeyIn.getText().toString().trim();
        String secret = walletSecretIn == null ? "" : walletSecretIn.getText().toString().trim();
        String pass = walletPassIn == null ? "" : walletPassIn.getText().toString().trim();
        if (key.length() < 8 || secret.length() < 8) {
            toast("API key + secret kelihatan kependekan bre, cek lagi tempelannya."); return;
        }
        if (exName.equals("OKX") && pass.isEmpty()) { toast("OKX butuh passphrase API bre."); return; }
        try {
            wallet.saveKeys(exName, key, secret, pass);
            toast("Tersimpan terenkripsi. Sekarang tes saldo bre.");
            render();
        } catch (Exception e) { toast("Gagal simpan terenkripsi: " + e.getMessage()); }
    }
    void testWallet(String exName) {
        if (!wallet.hasKeys(exName)) { toast("Simpan API key " + exName + " dulu bre."); return; }
        if (walletResult != null) walletResult.setText("Lagi tes koneksi read-only ke " + exName + "…");
        new Thread(() -> {
            String msg;
            try { msg = wallet.testBalance(exName)
                + "\n\nMode tetap PAPER, order real belum diaktifkan."; }
            catch (Exception e) {
                msg = "❌ Tes " + exName + " gagal: " + e.getMessage()
                    + "\nCek: key/secret bener, izin baca saldo nyala, whitelist IP nggak ngeblok, dan akun tidak sedang dibatasi oleh exchange.";
            }
            final String f = msg;
            runOnUiThread(() -> { if (walletResult != null) walletResult.setText(f); else toast(f); });
        }).start();
    }
    void saveWeb3() {
        String addr = walletAddrIn == null ? "" : walletAddrIn.getText().toString().trim();
        if (!Wallet.looksLikeAddress(addr)) {
            toast("Itu nggak kelihatan kayak alamat publik EVM/Solana bre. Ingat: alamat publik aja, BUKAN seed phrase.");
            return;
        }
        wallet.saveWeb3Address(addr);
        if (walletResult != null) walletResult.setText("Lagi cek saldo alamat publik…");
        new Thread(() -> {
            String msg;
            try { msg = wallet.web3Balance(addr); }
            catch (Exception e) { msg = "❌ Cek saldo gagal: " + e.getMessage(); }
            final String f = msg;
            runOnUiThread(() -> { if (walletResult != null) walletResult.setText(f); else toast(f); });
        }).start();
    }

    // ================= Jurnal =================
    void renderJournal() {
        content.addView(sectionTitle("Jurnal keputusan"));
        content.addView(text("Semua keputusan mesin kecatat, termasuk TUNGGU. Dari sini kelihatan disiplinnya.",
            13, MUT, false));
        content.addView(spacer(10));
        LinearLayout chips = row();
        String[] modes = {"Semua", "Long", "Short", "Close", "Info"};
        for (int i = 0; i < modes.length; i++) {
            final int m = i;
            TextView c = chip(modes[i], journalFilter == i ? ON_GOLD : MUT, journalFilter == i ? GOLD : SURFACE2);
            c.setPadding(dp(14), dp(7), dp(14), dp(7));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMargins(0, 0, dp(8), 0);
            c.setLayoutParams(cp);
            c.setOnClickListener(v -> { journalFilter = m; render(); });
            chips.addView(c);
        }
        content.addView(chips);
        content.addView(spacer(12));

        List<JSONObject> entries = Store.toList(store.journal());
        int shown = 0;
        for (JSONObject o : entries) {
            String t = o.optString("text");
            int kind = t.contains("AUTO LONG") || t.contains("AUTO BUY") ? 1
                : t.contains("AUTO SHORT") ? 2
                : t.contains("AUTO CLOSE") || t.contains("AUTO SELL") || t.contains("TUTUP MANUAL") ? 3 : 4;
            if (journalFilter != 0 && journalFilter != kind) continue;
            if (++shown > 40) break;
            LinearLayout card = cardBox();
            LinearLayout top = row();
            String tag = kind == 1 ? "LONG" : kind == 2 ? "SHORT" : kind == 3 ? "CLOSE" : "INFO";
            int tc = kind == 1 ? GREEN : kind == 2 ? RED : kind == 3 ? AMBER : MUT;
            top.addView(chip(tag, tc, alpha(tc, 30)));
            View sp = new View(this); top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
            top.addView(text(new SimpleDateFormat("dd MMM · HH:mm", Locale.US).format(new Date(o.optLong("t"))),
                11, FAINT, false));
            card.addView(top);
            TextView body = text(t, 13, TXT, false);
            body.setPadding(0, dp(8), 0, 0);
            card.addView(body);
            content.addView(card);
        }
        if (shown == 0) {
            content.addView(emptyState("☰", "Jurnal masih kosong",
                "Scan pertama bakal nulis keputusan pertama di sini, walau cuma TUNGGU."));
        }
    }

    // ================= Pengaturan =================
    EditText inputIn(LinearLayout parent, String labelText, String value, boolean number, String hint) {
        TextView l = label(labelText);
        l.setPadding(0, dp(10), 0, dp(6));
        parent.addView(l);
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextColor(TXT); e.setHintTextColor(FAINT); e.setTextSize(15);
        e.setHint(hint);
        e.setBackground(round(SURFACE2, BORDER, 12));
        e.setPadding(dp(14), dp(11), dp(14), dp(11));
        e.setInputType(number ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL)
                              : InputType.TYPE_CLASS_TEXT);
        e.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(e);
        return e;
    }

    void renderSettings() {
        content.addView(sectionTitle("Pengaturan"));

        LinearLayout modal = cardBox();
        modal.addView(label("Modal & risk manager otomatis"));
        modal.addView(text("Ketik modal aja bre, sisanya dihitung otomatis yang aman: modal kecil (<Rp500rb) risiko 1%, maks 2 posisi, eksposur 60%; menengah risiko 1,5%, maks 3 posisi, eksposur 75%; besar (≥Rp5jt) risiko maks 2%, maks 4 posisi, eksposur 80%. SL dari ATR/support (maks 4%), TP = 2× jarak SL.",
            13, MUT, false));
        modalIn = inputIn(modal, "Modal paper (Rp)", String.valueOf((long) store.modal()), true, "100000");
        riskIn = inputIn(modal, "Risiko per posisi (% modal) — kosongkan = otomatis aman",
            store.riskManual() ? String.valueOf(store.getDouble("riskPct", 0)) : "", true, "otomatis");
        kursIn = inputIn(modal, "Kurs USD/IDR", String.valueOf((long) store.kurs()), true, "16000");
        intervalIn = inputIn(modal, "Interval scan latar belakang (menit, 15–240)", String.valueOf(store.intervalMin()), true, "30");
        modal.addView(spacer(14));
        riskPreview = new LinearLayout(this);
        riskPreview.setOrientation(LinearLayout.VERTICAL);
        riskPreview.setBackground(round(SURFACE2, BORDER, 14));
        riskPreview.setPadding(dp(14), dp(12), dp(14), dp(12));
        modal.addView(riskPreview);
        Runnable refreshPreview = () -> fillRiskPreview(riskPreview, parseNum(modalIn), parseNum(riskIn));
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            public void onTextChanged(CharSequence c, int a, int b, int d) { refreshPreview.run(); }
            public void afterTextChanged(Editable e) {}
        };
        modalIn.addTextChangedListener(watcher);
        riskIn.addTextChangedListener(watcher);
        refreshPreview.run();
        modal.addView(spacer(14));
        Button save = primaryBtn("Simpan pengaturan", v -> saveSettings());
        save.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        modal.addView(save);
        content.addView(modal);

        LinearLayout sens = cardBox();
        sens.addView(label("Mode sensitivitas gerbang masuk"));
        sens.addView(text("Ketat: wajib 9/9 syarat, jarang masuk, paling aman.\n"
            + "Seimbang (default): minimal 7/9 syarat DAN 5 syarat inti wajib lolos semua "
            + "(skor, tren EMA, TF 1j/4j/harian searah, RSI sehat, tanpa divergensi berlawanan). "
            + "Yang boleh kendor cuma pendukung: ADX, volume, ruang gerak, dan stabil cukup 2 putaran.\n"
            + "Syarat itu filter peluang, bukan jaminan hasil — SL/TP dan risk manager tetap jalan di kedua mode.",
            13, MUT, false));
        sens.addView(spacer(12));
        LinearLayout sensRow = row();
        boolean bal = store.balancedMode();
        Button bBal = bal ? primaryBtn("✓ Seimbang · 7/9 + inti", v -> setSensitivity("seimbang"))
                          : ghostBtn("Seimbang · 7/9 + inti", TXT, v -> setSensitivity("seimbang"));
        bBal.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button bStrict = !bal ? primaryBtn("✓ Ketat · 9/9", v -> setSensitivity("ketat"))
                              : ghostBtn("Ketat · 9/9", TXT, v -> setSensitivity("ketat"));
        LinearLayout.LayoutParams sp2p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sp2p.setMargins(dp(10), 0, 0, 0);
        bStrict.setLayoutParams(sp2p);
        sensRow.addView(bBal); sensRow.addView(bStrict);
        sens.addView(sensRow);
        sens.addView(spacer(8));
        sens.addView(text("Aktif sekarang: " + store.sensitivityLabel() + ". Berlaku mulai scan berikutnya.",
            12, GOLD, true));
        content.addView(sens);

        LinearLayout mesin = cardBox();
        mesin.addView(label("Mesin latar belakang"));
        mesin.addView(text(store.serviceOn()
            ? "Mesin jalan sebagai foreground service + notifikasi, scan tiap " + store.intervalMin() + " menit. Android bisa menunda scan demi baterai — matikan optimasi baterai buat aplikasi ini kalau mau rajin."
            : "Mesin mati. Nyalakan biar scanner + auto paper jalan sendiri di latar belakang.",
            13, MUT, false));
        mesin.addView(spacer(12));
        Button svc = ghostBtn(store.serviceOn() ? "⏹ Stop mesin latar belakang" : "▶ Nyalakan mesin latar belakang", TXT, v -> toggleService());
        svc.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mesin.addView(svc);
        content.addView(mesin);

        LinearLayout upd = cardBox();
        LinearLayout uTop = row();
        uTop.addView(label("Update aplikasi"));
        View sp = new View(this); uTop.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        uTop.addView(chip("v" + Updater.currentVersion(this), GOLD, alpha(GOLD, 28)));
        upd.addView(uTop);
        upd.addView(text("Versi terpasang v" + Updater.currentVersion(this) + ". Update dicek otomatis dari sumber resmi aplikasi ini.",
            13, MUT, false));
        updateView = text("Belum cek update.", 13, MUT, false);
        updateView.setPadding(0, dp(12), 0, dp(4));
        upd.addView(updateView);
        upd.addView(spacer(8));
        Button chk = ghostBtn("Cek update", TXT, v -> checkUpdate());
        chk.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        upd.addView(chk);
        Button dl = primaryBtn("Unduh & install update", v -> downloadUpdate());
        dl.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        upd.addView(dl);
        content.addView(upd);

        LinearLayout danger = new LinearLayout(this);
        danger.setOrientation(LinearLayout.VERTICAL);
        danger.setBackground(round(alpha(RED, 16), alpha(RED, 90), 16));
        danger.setPadding(dp(16), dp(14), dp(16), dp(14));
        danger.setLayoutParams(lpM(0, 12));
        danger.addView(label("Zona bahaya"));
        danger.addView(text(store.killSwitch()
            ? "Kill switch AKTIF: auto long/short mati total. Posisi terbuka tetap dijaga SL/TP-nya."
            : "Kill switch mematikan auto long/short seketika. Posisi terbuka tetap dijaga SL/TP-nya.",
            13, MUT, false));
        danger.addView(spacer(12));
        Button kill = ghostBtn(store.killSwitch() ? "Matikan kill switch (auto long/short boleh lagi)" : "⛔ Nyalakan kill switch",
            store.killSwitch() ? GREEN : RED, v -> toggleKill());
        kill.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        danger.addView(kill);
        content.addView(danger);

        LinearLayout sec = cardBox();
        sec.addView(label("Keamanan"));
        sec.addView(text("• Nggak ada kolom seed phrase / private key / password / API key di sini, dan jangan pernah masukin itu ke aplikasi/chat mana pun.\n"
            + "• Auto long/short cuma paper; SHORT di sini simulasi belajar, bukan margin/futures asli dan nggak bisa likuidasi. Akun asli nanti jalurnya API exchange trade-only (withdraw mati) lewat penyimpanan aman terpisah, setelah hasil paper konsisten dan kamu setuju.\n"
            + "• Hasil paper bukan jaminan hasil uang asli. Bukan nasihat keuangan.",
            13, MUT, false));
        content.addView(sec);
    }

    // ================= aksi =================
    void setSensitivity(String mode) {
        if (mode.equals(store.sensitivityMode())) { toast("Mode " + store.sensitivityLabel() + " sudah aktif bre."); return; }
        store.setSensitivityMode(mode);
        store.addJournal("Mode sensitivitas diganti: " + store.sensitivityLabel() + ".");
        toast("Mode aktif: " + store.sensitivityLabel());
        render();
    }
    void toggleKill() {
        boolean k = !store.killSwitch();
        store.p.edit().putBoolean("killSwitch", k).apply();
        store.addJournal(k ? "Kill switch dinyalakan: auto long/short mati." : "Kill switch dimatikan: auto long/short boleh jalan lagi.");
        toast(k ? "Kill switch aktif. Auto long/short mati." : "Kill switch mati. Auto long/short boleh lagi.");
        render();
    }

    void scanNow() {
        if (scanning) return;
        scanning = true;
        render();
        new Thread(() -> {
            StringBuilder err = new StringBuilder();
            List<Engine.Signal> signals = Engine.scanAll(getApplicationContext(), err);
            String summary = signals.isEmpty() ? "Scan gagal. " + err : Engine.runAuto(getApplicationContext(), signals);
            store.p.edit().putString("lastScan", summary).putLong("lastScanAt", System.currentTimeMillis()).apply();
            runOnUiThread(() -> {
                scanning = false;
                lastSignals = signals;
                lastSummary = summary;
                if (signals.isEmpty()) toast("Gagal ambil data. Cek internet bre.");
                else toast(summary);
                render();
            });
        }).start();
    }

    void toggleService() {
        Intent svc = new Intent(this, TradeService.class);
        if (store.serviceOn()) {
            stopService(svc);
            store.p.edit().putBoolean("serviceOn", false).apply();
            toast("Mesin latar belakang dimatikan.");
        } else {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc); else startService(svc);
            toast("Mesin jalan bre. Scan tiap " + store.intervalMin() + " menit.");
        }
        content.postDelayed(this::render, 700);
    }

    void saveSettings() {
        try {
            double modal = Double.parseDouble(modalIn.getText().toString().replaceAll("[^0-9.]", ""));
            String riskTxt = riskIn.getText().toString().trim().replace(',', '.');
            double risk = riskTxt.isEmpty() ? 0 : Double.parseDouble(riskTxt);
            double kurs = Double.parseDouble(kursIn.getText().toString().replaceAll("[^0-9.]", ""));
            int interval = Integer.parseInt(intervalIn.getText().toString().replaceAll("[^0-9]", ""));
            if (modal < 10000) { toast("Modal minimal Rp10.000 ya bre."); return; }
            if (risk < 0 || risk > 10) { toast("Risiko harus 0–10% (kosong = otomatis). Buat belajar, 1–2% aja."); return; }
            if (kurs < 1000) { toast("Kurs nggak masuk akal."); return; }
            interval = Math.max(15, Math.min(240, interval));
            store.saveSettings(modal, risk, kurs, interval);
            Store.RiskPlan plan = store.plan();
            store.addJournal("Risk manager: " + plan.summary() + ". Mode sensitivitas: " + store.sensitivityLabel() + ".");
            toast("Disimpan bre. " + plan.summary());
            render();
        } catch (Exception e) { toast("Ada isian yang nggak valid bre."); }
    }
    void checkUpdate() {
        if (updateView != null) updateView.setText("Lagi cek update…");
        new Thread(() -> {
            try {
                Updater.Info info = Updater.check(store.repo());
                pendingUpdate = info;
                boolean newer = Updater.isNewer(Updater.currentVersion(this), info.tag);
                runOnUiThread(() -> {
                    String msg = "Versi terpasang: " + Updater.currentVersion(this)
                        + "\nVersi terbaru: " + info.tag
                        + (info.commitSha != null ? " (commit " + info.commitSha + ")" : "")
                        + "\n" + (newer ? "🆕 Ada update! Tekan Unduh & install update." : "✅ Sudah versi terbaru.")
                        + "\nUkuran APK: " + String.format(Locale.US, "%.1f MB", info.apkSize / 1048576.0)
                        + (info.notes == null || info.notes.isEmpty() ? "" : "\n\nCatatan:\n" + info.notes);
                    if (updateView != null) updateView.setText(msg); else toast(msg);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (updateView != null) updateView.setText("Cek update gagal: " + e.getMessage());
                    else toast("Cek update gagal: " + e.getMessage());
                });
            }
        }).start();
    }
    void downloadUpdate() {
        if (pendingUpdate == null) { toast("Cek update dulu bre."); checkUpdate(); return; }
        if (!Updater.isNewer(Updater.currentVersion(this), pendingUpdate.tag)) {
            toast("Sudah versi terbaru, nggak perlu install ulang."); return;
        }
        if (updateView != null) updateView.setText("Lagi unduh update…");
        new Thread(() -> {
            try {
                Updater.download(getApplicationContext(), store.repo(), pendingUpdate);
                runOnUiThread(() -> {
                    if (updateView != null) updateView.setText("Unduhan selesai, membuka installer…");
                    toast(Updater.install(getApplicationContext()));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (updateView != null) updateView.setText("Unduh update gagal: " + e.getMessage());
                    else toast("Unduh update gagal: " + e.getMessage());
                });
            }
        }).start();
    }

    // ================= custom views =================
    /** Live chart candlestick canvas: candle hijau/merah, EMA9/EMA21, garis harga terakhir. */
    public static class CandleChartView extends View {
        List<Engine.Candle> data;
        public CandleChartView(Context c) { super(c); }
        public void setData(List<Engine.Candle> d) { data = d; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(SURFACE2);
            canvas.drawRoundRect(0, 0, w, h, 18f, 18f, p);
            if (data == null || data.size() < 5) {
                p.setColor(MUT); p.setTextSize(34f); p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Memuat candle…", w / 2, h / 2, p);
                return;
            }
            int n = Math.min(64, data.size());
            List<Engine.Candle> cs = data.subList(data.size() - n, data.size());
            double[] ema9 = Engine.emaSeries(data, 9);
            double[] ema21 = Engine.emaSeries(data, 21);
            double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
            for (Engine.Candle c : cs) { min = Math.min(min, c.l); max = Math.max(max, c.h); }
            double padV = (max - min) * 0.08 + 1e-9;
            min -= padV; max += padV;
            float left = 14f, right = w - 14f, top = 16f, bottom = h - 16f;
            // grid + label min/max
            p.setTextSize(26f);
            for (int i = 0; i <= 3; i++) {
                float y = top + (bottom - top) * i / 3f;
                p.setColor(alpha(BORDER, 150)); p.setStrokeWidth(1.4f);
                canvas.drawLine(left, y, right, y, p);
                double val = max - (max - min) * i / 3.0;
                p.setColor(FAINT); p.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(Store.usd(val), left + 4f, y - 6f, p);
            }
            float slot = (right - left) / n;
            float bodyW = Math.max(3f, slot * 0.62f);
            final double fMin = min, fMax = max;
            java.util.function.DoubleFunction<Float> yFor =
                v -> (float) (top + (bottom - top) * (fMax - v) / (fMax - fMin));
            for (int i = 0; i < n; i++) {
                Engine.Candle c = cs.get(i);
                float cx = left + slot * i + slot / 2f;
                int col = c.c >= c.o ? GREEN : RED;
                p.setColor(col); p.setStrokeWidth(2.2f);
                canvas.drawLine(cx, yFor.apply(c.h), cx, yFor.apply(c.l), p);
                float yO = yFor.apply(c.o), yC = yFor.apply(c.c);
                canvas.drawRoundRect(cx - bodyW / 2, Math.min(yO, yC), cx + bodyW / 2,
                    Math.max(yO, yC) + 2f, 2f, 2f, p);
            }
            // EMA overlay
            drawEma(canvas, ema9, data.size() - n, n, left, slot, yFor, GOLD);
            drawEma(canvas, ema21, data.size() - n, n, left, slot, yFor, Color.rgb(96, 165, 250));
            // garis harga terakhir
            double last = cs.get(n - 1).c;
            float yLast = yFor.apply(last);
            p.setColor(alpha(TXT, 170)); p.setStrokeWidth(1.8f);
            for (float x = left; x < right; x += 18f) canvas.drawLine(x, yLast, Math.min(right, x + 10f), yLast, p);
            p.setColor(TXT); p.setTextSize(28f); p.setTextAlign(Paint.Align.RIGHT);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText(Store.usd(last), right - 4f, Math.max(30f, yLast - 8f), p);
        }
        void drawEma(Canvas canvas, double[] ema, int offset, int n, float left, float slot,
                     java.util.function.DoubleFunction<Float> yFor, int color) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.6f);
            p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
            Path path = new Path();
            for (int i = 0; i < n; i++) {
                float x = left + slot * i + slot / 2f;
                float y = yFor.apply(ema[offset + i]);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            canvas.drawPath(path, p);
        }
    }


    public static class SparklineView extends View {
        double[] data = new double[0];
        int color = GREEN;
        public SparklineView(Context c) { super(c); }
        public void setData(double[] d, int col) { data = d == null ? new double[0] : d; color = col; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (data.length < 2) return;
            float w = getWidth(), h = getHeight(), pad = 3f;
            double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
            for (double v : data) { min = Math.min(min, v); max = Math.max(max, v); }
            double range = Math.max(1e-9, max - min);
            Path line = new Path(), fill = new Path();
            for (int i = 0; i < data.length; i++) {
                float x = pad + (w - pad * 2) * i / (data.length - 1);
                float y = (float) (pad + (h - pad * 2) * (1 - (data[i] - min) / range));
                if (i == 0) { line.moveTo(x, y); fill.moveTo(x, h); fill.lineTo(x, y); }
                else { line.lineTo(x, y); fill.lineTo(x, y); }
            }
            fill.lineTo(w - pad, h); fill.close();
            Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            fp.setColor(Color.argb(36, Color.red(color), Color.green(color), Color.blue(color)));
            fp.setStyle(Paint.Style.FILL);
            canvas.drawPath(fill, fp);
            Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
            lp.setColor(color); lp.setStyle(Paint.Style.STROKE);
            lp.setStrokeWidth(2.4f); lp.setStrokeCap(Paint.Cap.ROUND); lp.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(line, lp);
            float lastY = (float) (pad + (h - pad * 2) * (1 - (data[data.length - 1] - min) / range));
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(color);
            canvas.drawCircle(w - pad, lastY, 3.2f, dot);
        }
    }

    public static class BarView extends View {
        float frac = 0; int color = GOLD;
        public BarView(Context c) { super(c); }
        public void setProgress(float f, int col) { frac = Math.max(0, Math.min(1, f)); color = col; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight(), r = h / 2f;
            Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
            track.setColor(BORDER);
            canvas.drawRoundRect(0, 0, w, h, r, r, track);
            if (frac > 0) {
                Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                fill.setColor(color);
                canvas.drawRoundRect(0, 0, Math.max(h, w * frac), h, r, r, fill);
            }
        }
    }

    /** Bar SL (merah) -> impas -> TP (hijau) dengan penanda harga sekarang. */
    public static class PositionBarView extends View {
        double sl, entry, tp, price;
        public PositionBarView(Context c) { super(c); }
        public void setLevels(double sl, double entry, double tp, double price) {
            this.sl = sl; this.entry = entry; this.tp = tp; this.price = price; invalidate();
        }
        float xFor(double v, float w) {
            double lo = Math.min(Math.min(sl, tp), Math.min(entry, price));
            double hi = Math.max(Math.max(sl, tp), Math.max(entry, price));
            double range = Math.max(1e-9, hi - lo);
            return (float) (6 + (w - 12) * (v - lo) / range);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cy = h / 2f, barH = 7f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(alpha(RED, 120));
            canvas.drawRoundRect(Math.min(xFor(sl, w), xFor(entry, w)), cy - barH / 2,
                Math.max(xFor(sl, w), xFor(entry, w)), cy + barH / 2, barH / 2, barH / 2, p);
            p.setColor(alpha(GREEN, 120));
            canvas.drawRoundRect(Math.min(xFor(entry, w), xFor(tp, w)), cy - barH / 2,
                Math.max(xFor(entry, w), xFor(tp, w)), cy + barH / 2, barH / 2, barH / 2, p);
            p.setColor(MUT);
            canvas.drawCircle(xFor(entry, w), cy, 3.5f, p);
            p.setColor(TXT);
            canvas.drawCircle(xFor(price, w), cy, 6f, p);
            p.setColor(BG);
            canvas.drawCircle(xFor(price, w), cy, 2.6f, p);
        }
    }
}
