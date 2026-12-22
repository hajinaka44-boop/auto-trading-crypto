package id.astro.autotrading;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mesin analisis + paper trading. Data publik Kraken, tanpa API key, tanpa uang asli. */
public class Engine {
    public static final String[] SYMBOLS = {"BTC","ETH","SOL","XRP","ADA","LINK","AVAX","DOGE","GOLD"};
    public static final String[] PAIRS   = {"XXBTZUSD","XETHZUSD","SOLUSD","XRPUSD","ADAUSD","LINKUSD","AVAXUSD","XDGUSD","PAXGUSD"};
    public static final String[] NAMES   = {"Bitcoin","Ethereum","Solana","XRP","Cardano","Chainlink","Avalanche","Dogecoin","Emas (PAXG)"};

    public static class Candle { public double o,h,l,c,v; public long t; }
    public static class LivePrice { public String symbol; public double price, change24; }
    public static class Signal {
        public String symbol, name, verdict, detail;
        public double price, change24, score, rsi, adx, ema9, ema21, atr, support, resistance, volRatio;
        public boolean[] gates = new boolean[9];
        public int gatesPassed, stable;
        /** Syarat inti (wajib di semua mode): skor, EMA, TF searah, RSI, tanpa divergensi berlawanan.
            Pendukung (boleh kendor di mode Seimbang): ADX, volume, ruang, stabil. */
        public static final boolean[] GATE_CORE = {true,true,true,false,true,false,true,false,false};
        public int corePassed;          // dari 5 syarat inti
        public boolean eligible;        // lolos mode sensitivitas aktif
        public boolean balancedMode = true;
        public int requiredStable = 2;  // Seimbang 2 putaran, Ketat 3 putaran
        public String modeLabel() { return balancedMode ? "Seimbang 7/9+inti" : "Ketat 9/9"; }
        public double[] spark = new double[0]; // close 4j terakhir buat sparkline UI
        public double macd;
        /** Arah terdeteksi otomatis: 1=LONG (pasang naik), -1=SHORT (pasang turun, paper), 0=SIDEWAYS/TUNGGU. */
        public int side;
        public String direction = "SIDEWAYS";
        public String[] gateNames = {"Skor >= 60","Tren EMA naik","TF 1j/4j/harian searah","ADX bertenaga (>=20)",
            "RSI 45-72","Volume mendukung","Tanpa divergensi bearish","Ruang naik cukup","Stabil 3 putaran"};
        public static final String[] GATE_LONG = {"Skor >= 60","Tren EMA naik","TF 1j/4j/harian naik searah","ADX bertenaga (>=20)",
            "RSI 45-72 (sehat buat naik)","Volume mendukung","Tanpa divergensi bearish","Ruang naik cukup","Stabil 3 putaran"};
        public static final String[] GATE_SHORT = {"Skor <= -60","Tren EMA turun","TF 1j/4j/harian turun searah","ADX bertenaga (>=20)",
            "RSI 28-55 (sehat buat turun, belum oversold)","Volume mendukung","Tanpa divergensi bullish","Ruang turun cukup","Stabil 3 putaran"};
        public String gateText() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 9; i++) sb.append(gates[i] ? "✅ " : "⬜ ").append(gateNames[i])
                .append(GATE_CORE[i] ? " [inti]" : " [pendukung]").append("\n");
            return sb.toString().trim();
        }
    }

    static String httpGet(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000); con.setReadTimeout(20000);
        con.setRequestProperty("User-Agent", "AutoTradingCryptoGold/1.0 (paper trading edukasi)");
        con.setRequestProperty("Accept", "application/json");
        int code = con.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
            code >= 200 && code < 300 ? con.getInputStream() : con.getErrorStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder(); String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        return sb.toString();
    }

    static List<Candle> ohlc(String pair, int intervalMin) throws Exception {
        String url = "https://api.kraken.com/0/public/OHLC?pair=" + pair + "&interval=" + intervalMin;
        JSONObject root = new JSONObject(httpGet(url));
        JSONArray err = root.optJSONArray("error");
        if (err != null && err.length() > 0) throw new Exception(err.optString(0));
        JSONObject result = root.getJSONObject("result");
        JSONArray arr = null;
        java.util.Iterator<String> keys = result.keys();
        while (keys.hasNext()) { String k = keys.next(); if (!k.equals("last")) arr = result.getJSONArray(k); }
        List<Candle> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONArray r = arr.getJSONArray(i);
            Candle c = new Candle();
            c.t = r.optLong(0); c.o = r.optDouble(1); c.h = r.optDouble(2);
            c.l = r.optDouble(3); c.c = r.optDouble(4); c.v = r.optDouble(6);
            if (c.c > 0) out.add(c);
        }
        return out;
    }

    static double ema(List<Candle> cs, int n) {
        double k = 2.0 / (n + 1), e = cs.get(0).c;
        for (int i = 1; i < cs.size(); i++) e = cs.get(i).c * k + e * (1 - k);
        return e;
    }
    static double rsi(List<Candle> cs, int n) {
        if (cs.size() <= n) return 50;
        double gain = 0, loss = 0;
        for (int i = cs.size() - n; i < cs.size(); i++) {
            double d = cs.get(i).c - cs.get(i - 1).c;
            if (d > 0) gain += d; else loss -= d;
        }
        if (loss == 0) return 100;
        double rs = (gain / n) / (loss / n);
        return 100 - 100 / (1 + rs);
    }
    static double atr(List<Candle> cs, int n) {
        int from = Math.max(1, cs.size() - n); double sum = 0; int cnt = 0;
        for (int i = from; i < cs.size(); i++) {
            Candle c = cs.get(i), prev = cs.get(i - 1);
            double tr = Math.max(c.h - c.l, Math.max(Math.abs(c.h - prev.c), Math.abs(c.l - prev.c)));
            sum += tr; cnt++;
        }
        return cnt == 0 ? 0 : sum / cnt;
    }
    /** ADX sederhana (Wilder, 14). */
    static double adx(List<Candle> cs) {
        int n = 14;
        if (cs.size() < n * 2 + 2) return 0;
        double trS = 0, plusS = 0, minusS = 0;
        List<Double> dxs = new ArrayList<>();
        for (int i = 1; i < cs.size(); i++) {
            Candle c = cs.get(i), prev = cs.get(i - 1);
            double up = c.h - prev.h, down = prev.l - c.l;
            double plus = (up > down && up > 0) ? up : 0;
            double minus = (down > up && down > 0) ? down : 0;
            double tr = Math.max(c.h - c.l, Math.max(Math.abs(c.h - prev.c), Math.abs(c.l - prev.c)));
            if (i <= n) { trS += tr; plusS += plus; minusS += minus; }
            else {
                trS = trS - trS / n + tr;
                plusS = plusS - plusS / n + plus;
                minusS = minusS - minusS / n + minus;
            }
            if (i >= n && trS > 0) {
                double pdi = 100 * plusS / trS, mdi = 100 * minusS / trS;
                double denom = pdi + mdi;
                dxs.add(denom == 0 ? 0 : 100 * Math.abs(pdi - mdi) / denom);
            }
        }
        if (dxs.isEmpty()) return 0;
        double a = dxs.get(0), k = 1.0 / n;
        for (int i = 1; i < dxs.size(); i++) a = dxs.get(i) * k + a * (1 - k);
        return a;
    }
    static boolean trendUp(List<Candle> cs) {
        if (cs.size() < 25) return false;
        double price = cs.get(cs.size() - 1).c;
        return ema(cs, 9) > ema(cs, 21) && price > ema(cs, 21);
    }
    static boolean trendDown(List<Candle> cs) {
        if (cs.size() < 25) return false;
        double price = cs.get(cs.size() - 1).c;
        return ema(cs, 9) < ema(cs, 21) && price < ema(cs, 21);
    }
    /** Seri EMA buat overlay chart live. */
    public static double[] emaSeries(List<Candle> cs, int n) {
        double[] out = new double[cs.size()];
        if (cs.isEmpty()) return out;
        double k = 2.0 / (n + 1), e = cs.get(0).c;
        out[0] = e;
        for (int i = 1; i < cs.size(); i++) { e = cs.get(i).c * k + e * (1 - k); out[i] = e; }
        return out;
    }
    /** Candle publik buat live chart (interval menit: 60/240/1440). */
    public static List<Candle> candles(int idx, int intervalMin) throws Exception {
        return ohlc(PAIRS[idx], intervalMin);
    }
    /** Harga live 9 aset sekali request (Ticker Kraken). */
    public static List<LivePrice> livePrices() throws Exception {
        StringBuilder q = new StringBuilder();
        for (int i = 0; i < PAIRS.length; i++) { if (i > 0) q.append(','); q.append(PAIRS[i]); }
        JSONObject root = new JSONObject(httpGet("https://api.kraken.com/0/public/Ticker?pair=" + q));
        JSONArray err = root.optJSONArray("error");
        if (err != null && err.length() > 0) throw new Exception(err.optString(0));
        JSONObject result = root.getJSONObject("result");
        List<LivePrice> out = new ArrayList<>();
        for (int i = 0; i < PAIRS.length; i++) {
            JSONObject t = result.optJSONObject(PAIRS[i]);
            if (t == null) { // kunci alternatif Kraken, mis. XXBTZUSD vs XBTUSD
                java.util.Iterator<String> keys = result.keys();
                while (keys.hasNext() && t == null) {
                    String k = keys.next();
                    if (k.contains(SYMBOLS[i].equals("BTC") ? "XBT" : SYMBOLS[i].equals("DOGE") ? "XDG" : SYMBOLS[i]))
                        t = result.optJSONObject(k);
                }
            }
            if (t == null) continue;
            LivePrice lp = new LivePrice();
            lp.symbol = SYMBOLS[i];
            JSONArray c = t.optJSONArray("c");
            lp.price = c != null && c.length() > 0 ? c.optDouble(0) : 0;
            double open = t.optDouble("o", 0);
            lp.change24 = open > 0 && lp.price > 0 ? (lp.price / open - 1) * 100 : 0;
            if (lp.price > 0) out.add(lp);
        }
        return out;
    }

    public static Signal analyze(Context ctx, int idx) throws Exception {
        Store store = new Store(ctx);
        String pair = PAIRS[idx];
        List<Candle> h1 = ohlc(pair, 60);
        List<Candle> h4 = ohlc(pair, 240);
        List<Candle> d1 = ohlc(pair, 1440);
        if (h1.size() < 30 || h4.size() < 25 || d1.size() < 25)
            throw new Exception("Data candle kurang untuk " + SYMBOLS[idx]);
        Signal s = new Signal();
        s.symbol = SYMBOLS[idx]; s.name = NAMES[idx];
        s.price = h1.get(h1.size() - 1).c;
        double dayAgo = h1.get(Math.max(0, h1.size() - 25)).c;
        s.change24 = dayAgo > 0 ? (s.price / dayAgo - 1) * 100 : 0;
        s.ema9 = ema(h4, 9); s.ema21 = ema(h4, 21);
        s.rsi = rsi(h4, 14); s.adx = adx(h4); s.atr = atr(h4, 14);
        // support/resistance 30 candle 4j
        double sup = Double.MAX_VALUE, res = 0;
        for (int i = Math.max(0, h4.size() - 30); i < h4.size(); i++) {
            sup = Math.min(sup, h4.get(i).l); res = Math.max(res, h4.get(i).h);
        }
        s.support = sup; s.resistance = res;
        // volume ratio: 6 candle terakhir vs 24 sebelumnya (1j)
        double vRecent = 0, vBase = 0; int nR = 0, nB = 0;
        for (int i = h1.size() - 6; i < h1.size(); i++) { vRecent += h1.get(i).v; nR++; }
        for (int i = Math.max(0, h1.size() - 30); i < h1.size() - 6; i++) { vBase += h1.get(i).v; nB++; }
        s.volRatio = (nB > 0 && vBase > 0) ? (vRecent / nR) / (vBase / nB) : 1;
        // MACD sederhana di 4j
        double macd = ema(h4, 12) - ema(h4, 26);
        s.macd = macd;
        int sparkN = Math.min(48, h4.size());
        s.spark = new double[sparkN];
        for (int i = 0; i < sparkN; i++) s.spark[i] = h4.get(h4.size() - sparkN + i).c;
        // divergensi bearish sederhana: harga bikin high lebih tinggi, RSI turun
        boolean bearDiv = false;
        if (h4.size() > 30) {
            List<Candle> older = h4.subList(0, h4.size() - 12);
            double rsiOld = rsi(older, 14);
            double highOld = 0, highNew = 0;
            for (int i = Math.max(0, h4.size() - 36); i < h4.size() - 12; i++) highOld = Math.max(highOld, h4.get(i).h);
            for (int i = h4.size() - 12; i < h4.size(); i++) highNew = Math.max(highNew, h4.get(i).h);
            bearDiv = highNew > highOld && s.rsi < rsiOld - 3 && s.rsi > 55;
        }
        // divergensi bullish sederhana: harga bikin low lebih rendah, RSI naik (bahaya buat short)
        boolean bullDiv = false;
        if (h4.size() > 30) {
            List<Candle> older = h4.subList(0, h4.size() - 12);
            double rsiOld = rsi(older, 14);
            double lowOld = Double.MAX_VALUE, lowNew = Double.MAX_VALUE;
            for (int i = Math.max(0, h4.size() - 36); i < h4.size() - 12; i++) lowOld = Math.min(lowOld, h4.get(i).l);
            for (int i = h4.size() - 12; i < h4.size(); i++) lowNew = Math.min(lowNew, h4.get(i).l);
            bullDiv = lowNew < lowOld && s.rsi > rsiOld + 3 && s.rsi < 45;
        }
        boolean tfUp = trendUp(h1) && trendUp(h4) && trendUp(d1);
        boolean tfDown = trendDown(h1) && trendDown(h4) && trendDown(d1);
        double roomPct = s.price > 0 ? (res - s.price) / s.price * 100 : 0;
        double roomDownPct = s.price > 0 ? (s.price - sup) / s.price * 100 : 0;

        // Skor -100..100, dua arah: positif = tekanan naik, negatif = tekanan turun.
        // ADX/volume memperkuat arah tren yang sedang jalan, bukan selalu positif.
        int dirSign = s.ema9 > s.ema21 ? 1 : -1;
        double score = 0;
        score += s.ema9 > s.ema21 ? 22 : -22;
        score += s.price > s.ema21 ? 14 : -14;
        score += tfUp ? 20 : tfDown ? -20 : trendUp(h4) ? 6 : trendDown(h4) ? -6 : 0;
        score += macd > 0 ? 10 : -10;
        if (s.rsi > 72) score -= 10;                       // overbought, rawan koreksi
        else if (s.rsi >= 55) score += 14;                 // momentum naik sehat
        else if (s.rsi >= 45) score += 4;
        else if (s.rsi >= 35) score -= 4;
        else if (s.rsi >= 28) score -= 14;                 // momentum turun sehat
        else score -= 2;                                   // oversold, rawan pantulan
        score += (s.adx >= 25 ? 10 : s.adx >= 20 ? 6 : -4) * dirSign;
        score += (s.volRatio >= 1.1 ? 8 : s.volRatio >= 0.8 ? 2 : -5) * dirSign;
        score += Math.max(-10, Math.min(10, s.change24 * 1.5));
        if (bearDiv) score -= 12;
        if (bullDiv) score += 12;
        s.score = Math.max(-100, Math.min(100, score));

        // Deteksi arah otomatis
        if (s.score >= 35 && s.ema9 > s.ema21) { s.side = 1; s.direction = "NAIK"; }
        else if (s.score <= -35 && s.ema9 < s.ema21) { s.side = -1; s.direction = "TURUN"; }
        else { s.side = 0; s.direction = "SIDEWAYS"; }

        // Stabilitas per arah: naik hanya bila putaran berjarak >=10 menit.
        // Arah berbalik = hitungan arah lama direset, nggak bisa numpang stabil.
        long now = System.currentTimeMillis();
        boolean coreLong = s.score >= 60 && s.ema9 > s.ema21 && tfUp;
        boolean coreShort = s.score <= -60 && s.ema9 < s.ema21 && tfDown;
        int stableLong = updateStable(store, s.symbol + "_L", coreLong, now);
        int stableShort = updateStable(store, s.symbol + "_S", coreShort, now);

        // Gerbang yang ditampilkan = arah terdeteksi (sideways: arah terdekat dari skor)
        boolean shortSide = s.side < 0 || (s.side == 0 && s.score < 0);
        s.balancedMode = store.balancedMode();
        s.requiredStable = s.balancedMode ? 2 : 3;
        s.gateNames = (shortSide ? Signal.GATE_SHORT : Signal.GATE_LONG).clone();
        s.gateNames[8] = "Stabil " + s.requiredStable + " putaran";
        s.stable = shortSide ? stableShort : stableLong;
        if (shortSide) {
            s.gates[0] = s.score <= -60;
            s.gates[1] = s.ema9 < s.ema21 && s.price < s.ema21;
            s.gates[2] = tfDown;
            s.gates[3] = s.adx >= 20;
            s.gates[4] = s.rsi >= 28 && s.rsi <= 55;
            s.gates[5] = s.volRatio >= 0.9;
            s.gates[6] = !bullDiv;
            s.gates[7] = roomDownPct >= 4 || s.price <= sup * 1.005;
            s.gates[8] = stableShort >= s.requiredStable;
        } else {
            s.gates[0] = s.score >= 60;
            s.gates[1] = s.ema9 > s.ema21 && s.price > s.ema21;
            s.gates[2] = tfUp;
            s.gates[3] = s.adx >= 20;
            s.gates[4] = s.rsi >= 45 && s.rsi <= 72;
            s.gates[5] = s.volRatio >= 0.9;
            s.gates[6] = !bearDiv;
            s.gates[7] = roomPct >= 4 || s.price >= res * 0.995;
            s.gates[8] = stableLong >= s.requiredStable;
        }
        int passed = 0; for (boolean g : s.gates) if (g) passed++;
        s.gatesPassed = passed;
        int core = 0;
        for (int i = 0; i < 9; i++) if (Signal.GATE_CORE[i] && s.gates[i]) core++;
        s.corePassed = core;
        // Ketat: 9/9 semua. Seimbang: minimal 7/9 DAN 5 syarat inti wajib lolos semua,
        // yang boleh kendor cuma pendukung (ADX/volume/ruang/stabil).
        s.eligible = s.side != 0 && (s.balancedMode ? (passed >= 7 && core == 5) : passed == 9);

        if (s.eligible && s.side > 0) s.verdict = "AUTO LONG LAYAK ✅";
        else if (s.eligible && s.side < 0) s.verdict = "AUTO SHORT LAYAK ✅ PAPER";
        else if (s.score >= 60) s.verdict = "NAIK KUAT, TUNGGU STABIL";
        else if (s.score <= -60) s.verdict = "TURUN KUAT, TUNGGU STABIL";
        else if (s.side > 0) s.verdict = "ARAH NAIK, BELUM LAYAK";
        else if (s.side < 0) s.verdict = "ARAH TURUN, BELUM LAYAK";
        else s.verdict = "SIDEWAYS / TUNGGU";

        s.detail = String.format(Locale.US,
            "Harga %s (%+.2f%% 24j) • Arah %s • Skor %.0f • RSI %.0f • ADX %.0f • Vol x%.2f\nEMA9 %s / EMA21 %s • Support %s • Resistance %s • Stabil %d/%d putaran • Mode %s • Syarat %d/9 (inti %d/5)",
            Store.usd(s.price), s.change24, s.direction, s.score, s.rsi, s.adx, s.volRatio,
            Store.usd(s.ema9), Store.usd(s.ema21), Store.usd(s.support), Store.usd(s.resistance), s.stable,
            s.requiredStable, s.modeLabel(), s.gatesPassed, s.corePassed);
        return s;
    }

    public static List<Signal> scanAll(Context ctx, StringBuilder errors) {
        List<Signal> out = new ArrayList<>();
        for (int i = 0; i < SYMBOLS.length; i++) {
            try { out.add(analyze(ctx, i)); }
            catch (Exception e) { if (errors != null) errors.append(SYMBOLS[i]).append(": ").append(e.getMessage()).append("\n"); }
        }
        // Yang paling kuat tekanannya di atas, naik maupun turun.
        out.sort((a, b) -> Double.compare(Math.abs(b.score), Math.abs(a.score)));
        return out;
    }

    static int updateStable(Store store, String key, boolean coreGood, long now) {
        int stable = store.stableCount(key);
        if (coreGood) {
            if (now - store.stableAt(key) >= 10 * 60 * 1000L) {
                stable = Math.min(9, stable + 1);
                store.setStable(key, stable, now);
            }
        } else if (stable != 0) {
            stable = 0; store.setStable(key, 0, now);
        }
        return stable;
    }

    /** Tutup posisi manual di harga sekarang (paper). Return pesan hasil. */
    public static synchronized String closePosition(Context ctx, String sym, double price) {
        Store store = new Store(ctx);
        JSONArray kept = new JSONArray();
        String msg = null;
        double cash = store.cash(), realized = store.realized(), kurs = store.kurs();
        for (JSONObject pos : Store.toList(store.positions())) {
            if (!pos.optString("symbol").equals(sym) || msg != null) { kept.put(pos); continue; }
            int side = pos.optInt("side", 1);
            double entry = pos.optDouble("entry"), qty = pos.optDouble("qty");
            double pnlIdr = side * (price - entry) * qty * kurs;
            cash += pos.optDouble("valueIdr") + pnlIdr;
            realized += pnlIdr;
            store.setCooldown(sym, System.currentTimeMillis() + 24L * 3600 * 1000);
            msg = "TUTUP MANUAL " + (side < 0 ? "SHORT " : "LONG ") + sym + " di " + Store.usd(price)
                + " (masuk " + Store.usd(entry) + "). PnL paper " + (pnlIdr >= 0 ? "+" : "") + Store.rp(pnlIdr)
                + ". Cooldown 24 jam.";
            store.addJournal(msg);
        }
        if (msg == null) return "Posisi " + sym + " nggak ketemu bre.";
        store.savePositions(kept);
        store.putDouble("cash", cash);
        store.putDouble("realized", realized);
        return msg;
    }

    /** Jalankan aturan auto paper dua arah: cek SL/TP posisi long/short, lalu buka posisi
        searah tren yang lolos mode sensitivitas aktif (Ketat 9/9, atau Seimbang 7/9 + 5 inti wajib). */
    public static synchronized String runAuto(Context ctx, List<Signal> signals) {
        Store store = new Store(ctx);
        StringBuilder log = new StringBuilder();
        JSONArray positions = store.positions();
        double cash = store.cash(), realized = store.realized(), kurs = store.kurs();
        long now = System.currentTimeMillis();

        // 1) Kelola posisi terbuka: SL / TP / trailing impas
        JSONArray kept = new JSONArray();
        for (JSONObject pos : Store.toList(positions)) {
            String sym = pos.optString("symbol");
            Signal sig = find(signals, sym);
            if (sig == null) { kept.put(pos); continue; }
            int side = pos.optInt("side", 1);
            double entry = pos.optDouble("entry"), qty = pos.optDouble("qty");
            double sl = pos.optDouble("sl"), tp = pos.optDouble("tp");
            double price = sig.price;
            // trailing ke impas bila profit >= jarak SL awal (dua arah)
            double slDist = Math.abs(entry - pos.optDouble("sl0", sl));
            boolean canTrail = side > 0 ? sl < entry : sl > entry;
            if (side * (price - entry) >= slDist && canTrail) {
                try { pos.put("sl", entry); } catch (Exception ignored) {}
                sl = entry;
                store.addJournal("Trailing " + (side < 0 ? "SHORT " : "LONG ") + sym + ": SL digeser ke impas " + Store.usd(entry) + ".");
                log.append("Trailing ").append(sym).append(" ke impas. ");
            }
            String reason = null;
            if (side > 0 ? price <= sl : price >= sl) reason = "kena SL";
            else if (side > 0 ? price >= tp : price <= tp) reason = "kena TP";
            if (reason == null) { kept.put(pos); continue; }
            double pnlIdr = side * (price - entry) * qty * kurs;
            cash += pos.optDouble("valueIdr") + pnlIdr;
            realized += pnlIdr;
            store.setCooldown(sym, now + 24L * 3600 * 1000);
            String msg = "AUTO CLOSE " + (side < 0 ? "SHORT " : "LONG ") + sym + " " + reason + " di " + Store.usd(price)
                + " (masuk " + Store.usd(entry) + "). PnL paper " + (pnlIdr >= 0 ? "+" : "") + Store.rp(pnlIdr) + ". Cooldown 24 jam.";
            store.addJournal(msg); log.append(msg).append(" ");
        }
        positions = kept;

        // 2) Buka posisi searah tren yang lolos mode sensitivitas (long/short paper)
        if (store.killSwitch()) {
            log.append("Kill switch aktif, auto long/short mati. ");
        } else {
            Store.RiskPlan plan = store.plan();
            for (Signal s : signals) {
                if (!s.eligible) continue;
                if (positions.length() >= plan.maxPositions) {
                    log.append("Posisi sudah ").append(plan.maxPositions).append("/").append(plan.maxPositions)
                       .append(" (batas risk manager ").append(plan.tier.toLowerCase(Locale.US)).append("), stop nambah. ");
                    break;
                }
                if (hasPosition(positions, s.symbol)) continue;
                if (now < store.cooldownUntil(s.symbol)) continue;
                double exposureNow = 0;
                for (JSONObject pp : Store.toList(positions)) exposureNow += pp.optDouble("valueIdr");
                double exposureRoom = plan.maxExposureIdr - exposureNow;
                double cashRoom = cash - plan.reserveIdr;
                if (exposureRoom <= 0) { log.append("Eksposur sudah maks ").append(Store.rp(plan.maxExposureIdr)).append(", nggak nambah posisi. "); break; }
                if (cashRoom <= 0) { log.append("Cash tinggal cadangan ").append(Store.rp(plan.reserveIdr)).append(", nggak diganggu. "); break; }
                double slDist = planSlDist(s, s.side);
                double slPct = slDist / s.price;
                double valueIdr = Math.min(plan.sizeFor(slPct)[0], Math.min(exposureRoom, cashRoom));
                double minTrade = Math.min(10000, plan.modal * 0.05);
                if (valueIdr < minTrade) { log.append("Ruang posisi/cash kurang buat ").append(s.symbol).append(" (sisa aman ").append(Store.rp(Math.max(0, valueIdr))).append("). "); continue; }
                double qty = valueIdr / kurs / s.price;
                double sl = s.price - s.side * slDist, tp = s.price + s.side * slDist * 2;
                try {
                    JSONObject pos = new JSONObject();
                    pos.put("symbol", s.symbol); pos.put("side", s.side);
                    pos.put("entry", s.price); pos.put("qty", qty);
                    pos.put("sl", sl); pos.put("sl0", sl); pos.put("tp", tp);
                    pos.put("valueIdr", valueIdr); pos.put("openedAt", now); pos.put("score", s.score);
                    positions.put(pos);
                } catch (Exception ignored) {}
                cash -= valueIdr;
                String msg = (s.side > 0 ? "AUTO LONG " : "AUTO SHORT (paper) ") + s.symbol
                    + " arah " + s.direction + " di " + Store.usd(s.price) + " senilai " + Store.rp(valueIdr)
                    + " (skor " + String.format(Locale.US, "%.0f", s.score) + ", mode " + s.modeLabel()
                    + ", syarat " + s.gatesPassed + "/9, inti " + s.corePassed + "/5). SL " + Store.usd(sl)
                    + " (" + (s.side > 0 ? "-" : "+") + String.format(Locale.US, "%.1f", slPct * 100) + "%, risiko maks " + Store.rp(valueIdr * slPct)
                    + ") • TP " + Store.usd(tp) + " (" + (s.side > 0 ? "+" : "-") + String.format(Locale.US, "%.1f", slPct * 200) + "%, target +"
                    + Store.rp(valueIdr * slPct * 2) + "). Risk manager: " + plan.summary() + ".";
                store.addJournal(msg); log.append(msg).append(" ");
            }
        }
        store.savePositions(positions);
        store.putDouble("cash", cash);
        store.putDouble("realized", realized);
        if (log.length() == 0) log.append("Scan selesai, belum ada arah naik/turun yang lolos mode "
            + store.sensitivityLabel() + ". Mesin nahan diri (TUNGGU), itu bagus.");
        return log.toString().trim();
    }

    /** Jarak SL rencana: ATR/support (long) atau ATR/resistance (short), dibatasi 0,8%-4% harga. */
    public static double planSlDist(Signal s) { return planSlDist(s, 1); }
    public static double planSlDist(Signal s, int side) {
        double slDist = Math.max(s.atr * 1.5, s.price * 0.02);
        slDist = Math.min(slDist, s.price * 0.04);
        if (side >= 0 && s.support > 0 && s.support < s.price) {
            double supDist = s.price - s.support * 0.998;
            if (supDist > s.price * 0.008 && supDist < slDist) slDist = supDist;
        }
        if (side < 0 && s.resistance > s.price) {
            double resDist = s.resistance * 1.002 - s.price;
            if (resDist > s.price * 0.008 && resDist < slDist) slDist = resDist;
        }
        return slDist;
    }
    static Signal find(List<Signal> signals, String sym) {
        for (Signal s : signals) if (s.symbol.equals(sym)) return s;
        return null;
    }
    static boolean hasPosition(JSONArray positions, String sym) {
        for (JSONObject p : Store.toList(positions)) if (p.optString("symbol").equals(sym)) return true;
        return false;
    }

    /** Nilai portofolio paper (cash + posisi di harga terakhir sinyal). */
    public static double portfolioValue(Context ctx, List<Signal> signals) {
        Store store = new Store(ctx);
        double total = store.cash();
        for (JSONObject pos : Store.toList(store.positions())) {
            Signal s = signals == null ? null : find(signals, pos.optString("symbol"));
            if (s != null) {
                int side = pos.optInt("side", 1);
                total += pos.optDouble("valueIdr")
                    + side * (s.price - pos.optDouble("entry")) * pos.optDouble("qty") * store.kurs();
            } else total += pos.optDouble("valueIdr");
        }
        return total;
    }
}
