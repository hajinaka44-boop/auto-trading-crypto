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
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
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

    static final String[] TABS = {"Dashboard", "Scanner", "Posisi", "Jurnal", "Pengaturan"};
    static final String[] TAB_ICONS = {"◈", "◎", "▦", "☰", "⚙"};

    Store store;
    LinearLayout content, navBar, headerBox;
    TextView headerStatus;
    int tab = 0;
    String expanded = null;      // simbol aset yang dibuka detailnya
    int sortMode = 0;            // 0 skor, 1 %24j, 2 syarat
    int journalFilter = 0;       // 0 semua, 1 buy, 2 sell, 3 tunggu/info
    boolean scanning = false;
    String lastSummary = "";
    List<Engine.Signal> lastSignals;
    Updater.Info pendingUpdate;
    // referensi view tab pengaturan (null bila tab lain aktif)
    EditText modalIn, riskIn, kursIn, intervalIn;
    TextView updateView;
    LinearLayout riskPreview;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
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
            TextView name = text(TABS[i], 10, MUT, true);
            name.setGravity(Gravity.CENTER);
            item.addView(icon);
            item.addView(name);
            item.setOnClickListener(v -> { tab = idx; render(); });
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
        content.removeAllViews();
        paintNav(); paintHeader();
        switch (tab) {
            case 0: renderDashboard(); break;
            case 1: renderScanner(); break;
            case 2: renderPositions(); break;
            case 3: renderJournal(); break;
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
        long at = store.p.getLong("lastScanAt", 0);
        String last = store.p.getString("lastScan", "");
        mesin.addView(text(at > 0
            ? "Scan terakhir " + new SimpleDateFormat("dd MMM HH:mm", Locale.US).format(new Date(at)) + "\n" + last
            : "Belum ada scan. Tekan tombol di bawah buat ambil harga asli Kraken dan nilai 9 syarat auto-buy.",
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
                "Scan dulu bre. Mesin nilai BTC, ETH, SOL, XRP, ADA, LINK, AVAX, DOGE, dan emas pakai harga asli Kraken, terus cuma auto-buy kalau 9/9 syarat lolos."));
        } else {
            int n = Math.min(3, lastSignals.size());
            for (int i = 0; i < n; i++) content.addView(assetCard(lastSignals.get(i), true));
            content.addView(ghostBtn("Lihat semua 9 aset di Scanner →", GOLD, v -> { tab = 1; render(); }));
        }
        content.addView(text("Mode paper: duit bohongan, data harga asli. Bukan nasihat keuangan, nggak ada eksekusi uang asli.",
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
            + " · cap " + Store.rp(plan.perPositionCapIdr) + "/posisi. TP selalu 2× jarak SL (R:R 1:2).",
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

    // ================= Scanner =================
    void renderScanner() {
        content.addView(sectionTitle("Scanner sinyal"));
        content.addView(text("Auto-buy paper cuma kalau 9/9 syarat lolos sekaligus. Ketuk kartu buat bedah syaratnya.",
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
        else Collections.sort(sorted, (a, b) -> Double.compare(b.score, a.score));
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
        TextView nm = text("  " + s.name, 12, MUT, false);
        nameRow.addView(nm);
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
        int vc = s.gatesPassed == 9 ? GREEN : s.score >= 25 ? AMBER : MUT;
        vRow.addView(chip(s.verdict, vc, alpha(vc, 30)));
        View sp = new View(this); vRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        vRow.addView(text(s.gatesPassed + "/9 syarat", 12, MUT, true));
        card.addView(vRow);
        card.addView(spacer(8));
        BarView bar = new BarView(this);
        bar.setProgress(s.gatesPassed / 9f, s.gatesPassed == 9 ? GREEN : GOLD);
        bar.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
        card.addView(bar);

        if (open) {
            card.addView(divider());
            LinearLayout grid1 = row();
            grid1.addView(metric("RSI (4j)", String.format(Locale.US, "%.0f", s.rsi)), weight1());
            grid1.addView(metric("ADX", String.format(Locale.US, "%.0f", s.adx)), weight1());
            grid1.addView(metric("Volume", String.format(Locale.US, "x%.2f", s.volRatio)), weight1());
            grid1.addView(metric("Stabil", s.stable + "/3"), weight1());
            card.addView(grid1);
            card.addView(spacer(10));
            LinearLayout grid2 = row();
            grid2.addView(metric("EMA9", Store.usd(s.ema9)), weight1());
            grid2.addView(metric("EMA21", Store.usd(s.ema21)), weight1());
            grid2.addView(metric("Support", Store.usd(s.support)), weight1());
            grid2.addView(metric("Resistance", Store.usd(s.resistance)), weight1());
            card.addView(grid2);
            card.addView(divider());
            card.addView(label("Papan 9 syarat auto-buy"));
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
                g.addView(text(s.gateNames[i], 13, s.gates[i] ? TXT : MUT, false));
                card.addView(g);
            }
            card.addView(divider());
            Store.RiskPlan plan = store.plan();
            double slDist = Engine.planSlDist(s);
            double slPct = s.price > 0 ? slDist / s.price : 0;
            double[] sz = plan.sizeFor(slPct);
            card.addView(label("Rencana posisi kalau lolos (modal " + Store.rp(plan.modal) + ")"));
            card.addView(spacer(6));
            card.addView(text("Pasang " + Store.rp(sz[0]) + " · SL " + Store.usd(s.price - slDist)
                + " (-" + String.format(Locale.US, "%.1f", slPct * 100) + "%, rugi maks " + Store.rp(sz[1]) + ")"
                + " · TP " + Store.usd(s.price + slDist * 2)
                + " (+" + String.format(Locale.US, "%.1f", slPct * 200) + "%, target +" + Store.rp(sz[2]) + ")",
                13, TXT, false));
            if (s.gatesPassed < 9) {
                card.addView(spacer(8));
                card.addView(text("Kurang " + (9 - s.gatesPassed) + " syarat lagi. Mesin nahan diri sampai semuanya hijau — itu yang bikin risiko terkendali.",
                    12, MUT, false));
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
                "Mesin cuma buka posisi kalau ada aset yang lolos 9/9 syarat. Pasar lagi nggak bagus? Nahan diri juga keputusan yang bener."));
        }
        for (JSONObject p : positions) {
            String sym = p.optString("symbol");
            double entry = p.optDouble("entry"), sl = p.optDouble("sl"), tp = p.optDouble("tp");
            double valueIdr = p.optDouble("valueIdr"), qty = p.optDouble("qty");
            Engine.Signal sig = lastSignals == null ? null : Engine.find(lastSignals, sym);
            double price = sig != null ? sig.price : entry;
            double pnlIdr = (price - entry) * qty * store.kurs();
            double pnlPct = entry > 0 ? (price / entry - 1) * 100 : 0;

            LinearLayout card = cardBox();
            LinearLayout top = row();
            top.addView(text(sym, 17, TXT, true));
            View sp = new View(this); top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
            int pc = pnlIdr >= 0 ? GREEN : RED;
            top.addView(chip((pnlIdr >= 0 ? "+" : "") + Store.rp(pnlIdr)
                + String.format(Locale.US, " (%+.2f%%)", pnlPct), pc, alpha(pc, 30)));
            card.addView(top);
            card.addView(text("Masuk " + Store.usd(entry) + " · sekarang " + Store.usd(price)
                + " · nilai " + Store.rp(valueIdr)
                + (p.has("score") ? " · skor masuk " + String.format(Locale.US, "%.0f", p.optDouble("score")) : ""),
                13, MUT, false));
            card.addView(spacer(12));
            PositionBarView bar = new PositionBarView(this);
            bar.setLevels(sl, entry, tp, price);
            bar.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));
            card.addView(bar);
            LinearLayout lv = row();
            TextView slT = text("SL " + Store.usd(sl), 12, RED, true);
            TextView tpT = text("TP " + Store.usd(tp), 12, GREEN, true);
            lv.addView(slT);
            View sp2 = new View(this); lv.addView(sp2, new LinearLayout.LayoutParams(0, 1, 1f));
            lv.addView(text("Impas " + Store.usd(entry), 12, MUT, false));
            View sp3 = new View(this); lv.addView(sp3, new LinearLayout.LayoutParams(0, 1, 1f));
            lv.addView(tpT);
            card.addView(lv);
            if (sl >= entry) {
                card.addView(spacer(6));
                card.addView(chip("SL sudah trailing ke impas — posisi ini nggak bisa rugi lagi", GREEN, alpha(GREEN, 26)));
            }
            content.addView(card);
        }
        content.addView(spacer(4));
        content.addView(ghostBtn("Reset paper (modal balik utuh)", RED, v -> {
            store.resetPaper(); toast("Paper direset bre."); render();
        }));
    }

    // ================= Jurnal =================
    void renderJournal() {
        content.addView(sectionTitle("Jurnal keputusan"));
        content.addView(text("Semua keputusan mesin kecatat, termasuk TUNGGU. Dari sini kelihatan disiplinnya.",
            13, MUT, false));
        content.addView(spacer(10));
        LinearLayout chips = row();
        String[] modes = {"Semua", "Buy", "Sell", "Info"};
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
            int kind = t.contains("AUTO BUY") ? 1 : t.contains("AUTO SELL") ? 2 : 3;
            if (journalFilter != 0 && journalFilter != kind) continue;
            if (++shown > 40) break;
            LinearLayout card = cardBox();
            LinearLayout top = row();
            String tag = kind == 1 ? "BUY" : kind == 2 ? "SELL" : "INFO";
            int tc = kind == 1 ? GREEN : kind == 2 ? RED : MUT;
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
            ? "Kill switch AKTIF: auto-buy mati total. Posisi terbuka tetap dijaga SL/TP-nya."
            : "Kill switch mematikan auto-buy seketika. Posisi terbuka tetap dijaga SL/TP-nya.",
            13, MUT, false));
        danger.addView(spacer(12));
        Button kill = ghostBtn(store.killSwitch() ? "Matikan kill switch (auto-buy boleh lagi)" : "⛔ Nyalakan kill switch",
            store.killSwitch() ? GREEN : RED, v -> toggleKill());
        kill.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        danger.addView(kill);
        content.addView(danger);

        LinearLayout sec = cardBox();
        sec.addView(label("Keamanan"));
        sec.addView(text("• Nggak ada kolom seed phrase / private key / password / API key di sini, dan jangan pernah masukin itu ke aplikasi/chat mana pun.\n"
            + "• Auto buy/sell cuma paper. Akun asli nanti jalurnya API exchange trade-only (withdraw mati) lewat penyimpanan aman terpisah, setelah hasil paper konsisten dan kamu setuju.\n"
            + "• Hasil paper bukan jaminan hasil uang asli. Bukan nasihat keuangan.",
            13, MUT, false));
        content.addView(sec);
    }

    // ================= aksi =================
    void toggleKill() {
        boolean k = !store.killSwitch();
        store.p.edit().putBoolean("killSwitch", k).apply();
        store.addJournal(k ? "Kill switch dinyalakan: auto-buy mati." : "Kill switch dimatikan: auto-buy boleh jalan lagi.");
        toast(k ? "Kill switch aktif. Auto-buy mati." : "Kill switch mati. Auto-buy boleh lagi.");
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
            store.addJournal("Risk manager: " + plan.summary() + ".");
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
            double lo = Math.min(sl, Math.min(entry, price)), hi = Math.max(tp, price);
            double range = Math.max(1e-9, hi - lo);
            return (float) (6 + (w - 12) * (v - lo) / range);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cy = h / 2f, barH = 7f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(alpha(RED, 120));
            canvas.drawRoundRect(xFor(sl, w), cy - barH / 2, xFor(entry, w), cy + barH / 2, barH / 2, barH / 2, p);
            p.setColor(alpha(GREEN, 120));
            canvas.drawRoundRect(xFor(entry, w), cy - barH / 2, xFor(tp, w), cy + barH / 2, barH / 2, barH / 2, p);
            p.setColor(MUT);
            canvas.drawCircle(xFor(entry, w), cy, 3.5f, p);
            p.setColor(TXT);
            canvas.drawCircle(xFor(price, w), cy, 6f, p);
            p.setColor(BG);
            canvas.drawCircle(xFor(price, w), cy, 2.6f, p);
        }
    }
}
