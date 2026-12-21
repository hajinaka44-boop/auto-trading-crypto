package id.astro.autotrading;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Menu Wallet: hubungkan akun real buat LIHAT SALDO + kesiapan saja.
 * API key/secret disimpan terenkripsi Android Keystore (AES-GCM), tidak pernah
 * di-log/di-push/dikirim ke mana pun selain exchange pemiliknya saat tes saldo.
 * Eksekusi order real TIDAK diaktifkan; mode trading tetap paper.
 * Tidak pernah meminta seed phrase / private key / password akun.
 */
public class Wallet {
    public static final String[] EXCHANGES = {"Binance", "Bybit", "OKX"};
    private static final String KEY_ALIAS = "autotrading_wallet_key";
    private final SharedPreferences p;

    public Wallet(Context c) { p = c.getSharedPreferences(Store.PREF, Context.MODE_PRIVATE); }

    // ---------- penyimpanan terenkripsi ----------
    private SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) return (SecretKey) ks.getKey(KEY_ALIAS, null);
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
        return kg.generateKey();
    }
    private String encrypt(String plain) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = c.getIV();
        byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
    }
    private String decrypt(String stored) throws Exception {
        String[] parts = stored.split(":", 2);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(),
            new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    public boolean hasKeys(String exchange) { return p.contains("wallet_" + exchange); }
    public String maskedKey(String exchange) {
        try {
            String apiKey = decrypt(p.getString("wallet_" + exchange, "")).split("\n", -1)[0];
            return apiKey.length() > 4 ? "••••" + apiKey.substring(apiKey.length() - 4) : "••••";
        } catch (Exception e) { return "••••"; }
    }
    public void saveKeys(String exchange, String apiKey, String secret, String passphrase) throws Exception {
        String blob = apiKey.trim() + "\n" + secret.trim() + "\n" + (passphrase == null ? "" : passphrase.trim());
        p.edit().putString("wallet_" + exchange, encrypt(blob)).apply();
    }
    public void deleteKeys(String exchange) { p.edit().remove("wallet_" + exchange).apply(); }
    private String[] loadKeys(String exchange) throws Exception {
        String stored = p.getString("wallet_" + exchange, null);
        if (stored == null) throw new Exception("Belum ada API key tersimpan buat " + exchange + ".");
        String[] parts = decrypt(stored).split("\n", -1);
        return new String[]{parts[0], parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : ""};
    }

    // ---------- alamat Web3 watch-only (publik, bukan rahasia) ----------
    public String web3Address() { return p.getString("wallet_web3_addr", ""); }
    public void saveWeb3Address(String addr) { p.edit().putString("wallet_web3_addr", addr.trim()).apply(); }
    public void deleteWeb3Address() { p.edit().remove("wallet_web3_addr").apply(); }
    public static boolean looksLikeAddress(String a) {
        if (a == null) return false;
        a = a.trim();
        if (a.matches("^0x[0-9a-fA-F]{40}$")) return true;               // EVM (Ethereum/BSC/dll)
        return a.matches("^[1-9A-HJ-NP-Za-km-z]{32,44}$");               // Solana base58
    }

    // ---------- HTTP + tanda tangan ----------
    private static String hmacHex(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : raw) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }
    private static String hmacB64(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    }
    private static String http(String method, String url, String[][] headers, String body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000); con.setReadTimeout(20000);
        con.setRequestMethod(method);
        con.setRequestProperty("User-Agent", "AutoTradingCryptoGold/1.3 (paper, cek saldo read-only)");
        con.setRequestProperty("Accept", "application/json");
        if (headers != null) for (String[] h : headers) con.setRequestProperty(h[0], h[1]);
        if (body != null) {
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            try (OutputStream os = con.getOutputStream()) { os.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = con.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
            code >= 200 && code < 300 ? con.getInputStream() : con.getErrorStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(); String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + " " + trim(sb.toString(), 220));
        return sb.toString();
    }
    private static String trim(String s, int n) { return s.length() > n ? s.substring(0, n) + "…" : s; }

    /** Tes koneksi READ-ONLY: ambil saldo akun. Tidak ada order, tidak ada withdraw. */
    public String testBalance(String exchange) throws Exception {
        String[] k = loadKeys(exchange);
        String apiKey = k[0], secret = k[1], passphrase = k[2];
        long ts = System.currentTimeMillis();
        switch (exchange) {
            case "Binance": {
                String q = "timestamp=" + ts + "&recvWindow=10000";
                String sig = hmacHex(secret, q);
                String body = http("GET", "https://api.binance.com/api/v3/account?" + q + "&signature=" + sig,
                    new String[][]{{"X-MBX-APIKEY", apiKey}}, null);
                JSONObject root = new JSONObject(body);
                JSONArray balances = root.optJSONArray("balances");
                StringBuilder sb = new StringBuilder("✅ Binance nyambung. Saldo spot:\n");
                int shown = 0;
                if (balances != null) for (int i = 0; i < balances.length(); i++) {
                    JSONObject b = balances.getJSONObject(i);
                    double free = b.optDouble("free"), locked = b.optDouble("locked");
                    if (free + locked > 0) { sb.append("• ").append(b.optString("asset")).append(": ")
                        .append(fmt(free + locked)).append("\n"); shown++; }
                }
                if (shown == 0) sb.append("• (semua saldo 0)\n");
                return sb.toString().trim();
            }
            case "Bybit": {
                String query = "accountType=UNIFIED";
                String recv = "10000";
                String sig = hmacHex(secret, ts + apiKey + recv + query);
                String body = http("GET", "https://api.bybit.com/v5/account/wallet-balance?" + query,
                    new String[][]{{"X-BAPI-API-KEY", apiKey}, {"X-BAPI-TIMESTAMP", String.valueOf(ts)},
                        {"X-BAPI-RECV-WINDOW", recv}, {"X-BAPI-SIGN", sig}}, null);
                JSONObject root = new JSONObject(body);
                if (root.optInt("retCode", -1) != 0)
                    throw new Exception("Bybit: " + root.optString("retMsg", "ditolak"));
                StringBuilder sb = new StringBuilder("✅ Bybit nyambung. Saldo Unified:\n");
                JSONArray list = root.getJSONObject("result").optJSONArray("list");
                int shown = 0;
                if (list != null && list.length() > 0) {
                    JSONArray coins = list.getJSONObject(0).optJSONArray("coin");
                    if (coins != null) for (int i = 0; i < coins.length(); i++) {
                        JSONObject c = coins.getJSONObject(i);
                        double bal = c.optDouble("walletBalance");
                        if (bal > 0) { sb.append("• ").append(c.optString("coin")).append(": ")
                            .append(fmt(bal)).append("\n"); shown++; }
                    }
                }
                if (shown == 0) sb.append("• (semua saldo 0)\n");
                return sb.toString().trim();
            }
            case "OKX": {
                if (passphrase.isEmpty()) throw new Exception("OKX butuh passphrase API, isi dulu bre.");
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
                f.setTimeZone(TimeZone.getTimeZone("UTC"));
                String iso = f.format(new Date());
                String path = "/api/v5/account/balance";
                String sig = hmacB64(secret, iso + "GET" + path);
                String body = http("GET", "https://www.okx.com" + path,
                    new String[][]{{"OK-ACCESS-KEY", apiKey}, {"OK-ACCESS-SIGN", sig},
                        {"OK-ACCESS-TIMESTAMP", iso}, {"OK-ACCESS-PASSPHRASE", passphrase}}, null);
                JSONObject root = new JSONObject(body);
                if (!"0".equals(root.optString("code")))
                    throw new Exception("OKX: " + root.optString("msg", "ditolak"));
                StringBuilder sb = new StringBuilder("✅ OKX nyambung. Saldo trading:\n");
                JSONArray data = root.optJSONArray("data");
                int shown = 0;
                if (data != null && data.length() > 0) {
                    JSONArray details = data.getJSONObject(0).optJSONArray("details");
                    if (details != null) for (int i = 0; i < details.length(); i++) {
                        JSONObject d = details.getJSONObject(i);
                        double bal = d.optDouble("cashBal");
                        if (bal > 0) { sb.append("• ").append(d.optString("ccy")).append(": ")
                            .append(fmt(bal)).append("\n"); shown++; }
                    }
                }
                if (shown == 0) sb.append("• (semua saldo 0)\n");
                return sb.toString().trim();
            }
            default: throw new Exception("Exchange nggak dikenal.");
        }
    }

    /** Saldo alamat publik watch-only via RPC publik (ETH / SOL). Tanpa private key. */
    public String web3Balance(String addr) throws Exception {
        addr = addr.trim();
        if (addr.startsWith("0x")) {
            String body = http("POST", "https://ethereum-rpc.publicnode.com", null,
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"eth_getBalance\",\"params\":[\"" + addr + "\",\"latest\"]}");
            JSONObject root = new JSONObject(body);
            String hex = root.optString("result", "0x0");
            double eth = new java.math.BigInteger(hex.substring(2), 16).doubleValue() / 1e18;
            return "✅ Alamat EVM kebaca (watch-only).\n• ETH: " + fmt(eth)
                + "\nToken lain nggak ditampilkan di sini.";
        }
        String body = http("POST", "https://api.mainnet-beta.solana.com", null,
            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"getBalance\",\"params\":[\"" + addr + "\"]}");
        JSONObject root = new JSONObject(body);
        double sol = root.getJSONObject("result").optDouble("value") / 1e9;
        return "✅ Alamat Solana kebaca (watch-only).\n• SOL: " + fmt(sol)
            + "\nToken lain nggak ditampilkan di sini.";
    }

    static String fmt(double v) {
        if (v >= 1000) return String.format(Locale.US, "%,.2f", v);
        if (v >= 1) return String.format(Locale.US, "%.4f", v);
        return String.format(Locale.US, "%.8f", v);
    }
}
