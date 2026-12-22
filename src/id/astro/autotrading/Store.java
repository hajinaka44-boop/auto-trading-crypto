package id.astro.autotrading;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class Store {
    public static final String PREF = "autotrading";
    public final SharedPreferences p;

    public Store(Context c) { p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }

    public double modal() { return getDouble("modal", 1000000); }
    /** Risiko manual hanya berlaku bila pengguna mengisinya sendiri; default otomatis aman. */
    public boolean riskManual() { return p.getBoolean("riskManual", false); }
    public double riskPct() { return plan().riskPct; }
    public RiskPlan plan() { return RiskPlan.of(modal(), riskManual() ? getDouble("riskPct", 0) : 0); }

    /** Risk manager otomatis: modal menentukan risiko, jumlah posisi, eksposur, cadangan. */
    public static class RiskPlan {
        public double modal, autoRiskPct, riskPct, riskIdr;
        public boolean manual;
        public int maxPositions;
        public double exposurePct, maxExposureIdr, reservePct, reserveIdr, perPositionCapIdr;
        public String tier;
        public static RiskPlan of(double modal, double manualRiskPct) {
            RiskPlan r = new RiskPlan();
            r.modal = Math.max(0, modal);
            if (r.modal < 500000)      { r.tier = "Modal kecil";    r.autoRiskPct = 1.0; r.maxPositions = 2; r.exposurePct = 60; }
            else if (r.modal < 5000000){ r.tier = "Modal menengah"; r.autoRiskPct = 1.5; r.maxPositions = 3; r.exposurePct = 75; }
            else                       { r.tier = "Modal besar";    r.autoRiskPct = 2.0; r.maxPositions = 4; r.exposurePct = 80; }
            r.manual = manualRiskPct > 0;
            r.riskPct = r.manual ? Math.min(10, manualRiskPct) : r.autoRiskPct;
            r.riskIdr = r.modal * r.riskPct / 100.0;
            r.maxExposureIdr = r.modal * r.exposurePct / 100.0;
            r.reservePct = 100 - r.exposurePct;
            r.reserveIdr = r.modal - r.maxExposureIdr;
            r.perPositionCapIdr = r.maxPositions > 0 ? r.maxExposureIdr / r.maxPositions : 0;
            return r;
        }
        /** Ukuran posisi agar rugi maks = risiko Rp, dibatasi cap per posisi. Return [ukuran, rugiMaks, targetTP]. */
        public double[] sizeFor(double slPct) {
            double frac = Math.max(0.001, slPct);
            double size = Math.min(riskIdr / frac, perPositionCapIdr);
            double loss = size * frac;
            return new double[]{size, loss, loss * 2};
        }
        public String summary() {
            return tier + " " + rp(modal) + " · risiko " + trimPct(riskPct) + "%/posisi (maks " + rp(riskIdr)
                + ") · maks " + maxPositions + " posisi · eksposur maks " + trimPct(exposurePct) + "% (" + rp(maxExposureIdr)
                + ") · cadangan cash " + rp(reserveIdr) + " · cap/posisi " + rp(perPositionCapIdr)
                + (manual ? " · risiko manual" : " · otomatis aman");
        }
        public static String trimPct(double v) {
            return v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.US, "%.1f", v);
        }
    }
    public double kurs() { return getDouble("kurs", 16000); }
    public int intervalMin() { return p.getInt("intervalMin", 30); }
    public boolean killSwitch() { return p.getBoolean("killSwitch", false); }
    /** Mode sensitivitas gerbang: "seimbang" (default, 7/9 + inti wajib) atau "ketat" (9/9). */
    public String sensitivityMode() {
        String m = p.getString("sensitivityMode", "seimbang");
        return "ketat".equals(m) ? "ketat" : "seimbang";
    }
    public boolean balancedMode() { return "seimbang".equals(sensitivityMode()); }
    public void setSensitivityMode(String m) {
        p.edit().putString("sensitivityMode", "ketat".equals(m) ? "ketat" : "seimbang").apply();
    }
    public String sensitivityLabel() {
        return balancedMode() ? "Seimbang · 7/9 + 5 inti wajib" : "Ketat · 9/9 semua wajib";
    }
    public boolean serviceOn() { return p.getBoolean("serviceOn", false); }
    public static final String DEFAULT_REPO = "hajinaka44-boop/auto-trading-crypto";
    // Repo update hardcoded, tidak bisa diubah dari UI/pengaturan.
    public String repo() { return DEFAULT_REPO; }
    public double cash() { return getDouble("cash", modal()); }
    public double realized() { return getDouble("realized", 0); }

    public double getDouble(String k, double def) {
        try { return Double.parseDouble(p.getString(k, String.valueOf(def))); }
        catch (Exception e) { return def; }
    }
    public void putDouble(String k, double v) { p.edit().putString(k, String.valueOf(v)).apply(); }

    /** risk <= 0 berarti otomatis aman mengikuti modal. */
    public void saveSettings(double modal, double risk, double kurs, int interval) {
        double oldModal = modal();
        SharedPreferences.Editor e = p.edit();
        e.putString("modal", String.valueOf(modal));
        e.putString("riskPct", String.valueOf(risk));
        e.putBoolean("riskManual", risk > 0);
        e.putString("kurs", String.valueOf(kurs));
        e.putInt("intervalMin", interval);
        // Kalau belum ada posisi & jurnal kosong, cash ikut modal baru.
        if (positions().length() == 0 && journal().length() == 0) {
            e.putString("cash", String.valueOf(modal));
        } else if (Math.abs(oldModal - modal) > 0.01) {
            e.putString("cash", String.valueOf(cash() + (modal - oldModal)));
        }
        e.apply();
    }

    public JSONArray positions() {
        try { return new JSONArray(p.getString("positions", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    public void savePositions(JSONArray a) { p.edit().putString("positions", a.toString()).apply(); }

    public JSONArray journal() {
        try { return new JSONArray(p.getString("journal", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    public void addJournal(String text) {
        try {
            JSONArray a = journal();
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("text", text);
            JSONArray b = new JSONArray();
            b.put(o);
            for (int i = 0; i < a.length() && i < 199; i++) b.put(a.get(i));
            p.edit().putString("journal", b.toString()).apply();
        } catch (Exception ignored) {}
    }

    public int stableCount(String sym) { return p.getInt("stable_" + sym, 0); }
    public long stableAt(String sym) { return p.getLong("stableAt_" + sym, 0); }
    public void setStable(String sym, int n, long at) {
        p.edit().putInt("stable_" + sym, n).putLong("stableAt_" + sym, at).apply();
    }
    public long cooldownUntil(String sym) { return p.getLong("cool_" + sym, 0); }
    public void setCooldown(String sym, long until) { p.edit().putLong("cool_" + sym, until).apply(); }

    public void resetPaper() {
        SharedPreferences.Editor e = p.edit();
        e.remove("positions"); e.remove("journal");
        e.putString("cash", String.valueOf(modal()));
        e.putString("realized", "0");
        for (String s : Engine.SYMBOLS) {
            e.remove("stable_" + s); e.remove("stableAt_" + s); e.remove("cool_" + s);
            e.remove("stable_" + s + "_L"); e.remove("stableAt_" + s + "_L");
            e.remove("stable_" + s + "_S"); e.remove("stableAt_" + s + "_S");
        }
        e.apply();
        addJournal("Paper direset. Modal bohongan " + rp(modal()) + ".");
    }

    public static String rp(double v) {
        return "Rp" + String.format(Locale.US, "%,.0f", v).replace(',', '.');
    }
    public static String usd(double v) {
        if (v >= 1000) return "$" + String.format(Locale.US, "%,.0f", v);
        if (v >= 1) return "$" + String.format(Locale.US, "%.2f", v);
        return "$" + String.format(Locale.US, "%.4f", v);
    }
    public static List<JSONObject> toList(JSONArray a) {
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null) l.add(o); }
        return l;
    }
}
