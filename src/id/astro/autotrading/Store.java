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
    public double riskPct() { return getDouble("riskPct", 2); }
    public double kurs() { return getDouble("kurs", 16000); }
    public int intervalMin() { return p.getInt("intervalMin", 30); }
    public boolean killSwitch() { return p.getBoolean("killSwitch", false); }
    public boolean serviceOn() { return p.getBoolean("serviceOn", false); }
    public static final String DEFAULT_REPO = "hajinaka44-boop/auto-trading-crypto";
    public String repo() { String r = p.getString("repo", ""); return r == null || r.trim().isEmpty() ? DEFAULT_REPO : r.trim(); }
    public double cash() { return getDouble("cash", modal()); }
    public double realized() { return getDouble("realized", 0); }

    public double getDouble(String k, double def) {
        try { return Double.parseDouble(p.getString(k, String.valueOf(def))); }
        catch (Exception e) { return def; }
    }
    public void putDouble(String k, double v) { p.edit().putString(k, String.valueOf(v)).apply(); }

    public void saveSettings(double modal, double risk, double kurs, int interval, String repo) {
        double oldModal = modal();
        SharedPreferences.Editor e = p.edit();
        e.putString("modal", String.valueOf(modal));
        e.putString("riskPct", String.valueOf(risk));
        e.putString("kurs", String.valueOf(kurs));
        e.putInt("intervalMin", interval);
        e.putString("repo", repo == null ? "" : repo.trim());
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
        for (String s : Engine.SYMBOLS) { e.remove("stable_" + s); e.remove("stableAt_" + s); e.remove("cool_" + s); }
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
