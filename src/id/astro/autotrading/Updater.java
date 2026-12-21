package id.astro.autotrading;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Update via GitHub Releases dari repo yang diatur pengguna (format owner/repo).
 * Hanya mengunduh aset .apk dari release repo itu (github.com / objects.githubusercontent.com).
 */
public class Updater {
    public static class Info {
        public String tag, name, notes, apkUrl, commitSha;
        public long apkSize;
        public int versionCode;
    }

    public static String currentVersion(Context ctx) {
        try { return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName; }
        catch (Exception e) { return "1.0.1"; }
    }

    static boolean validRepo(String repo) {
        return repo != null && repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+");
    }

    public static Info check(String repo) throws Exception {
        if (!validRepo(repo)) throw new Exception("Repo belum diatur. Isi format owner/repo di Pengaturan.");
        Info info = new Info();
        try {
            String commits = Engine.httpGet("https://api.github.com/repos/" + repo + "/commits?per_page=1");
            JSONArray arr = new JSONArray(commits);
            if (arr.length() > 0) { String sha = arr.getJSONObject(0).optString("sha", ""); info.commitSha = sha.substring(0, Math.min(7, sha.length())); }
        } catch (Exception ignored) {}
        // Utama: version.json di branch main (raw.githubusercontent)
        try {
            String body = Engine.httpGet("https://raw.githubusercontent.com/" + repo + "/main/version.json");
            JSONObject v = new JSONObject(body);
            info.tag = v.optString("versionName", "");
            info.versionCode = v.optInt("versionCode", 0);
            info.name = "v" + info.tag;
            info.notes = v.optString("changelog", "");
            String apk = v.optString("apk", "releases/auto-trading-crypto-gold.apk");
            if (!apk.matches("[A-Za-z0-9_./-]+") || apk.contains("..")) throw new Exception("Path APK di version.json tidak valid.");
            info.apkUrl = "https://raw.githubusercontent.com/" + repo + "/main/" + apk;
            if (!info.tag.isEmpty()) return info;
        } catch (Exception e) {
            if (e.getMessage() != null && e.getMessage().contains("tidak valid")) throw e;
        }
        // Cadangan: GitHub Releases
        String body = Engine.httpGet("https://api.github.com/repos/" + repo + "/releases/latest");
        JSONObject rel = new JSONObject(body);
        info.tag = rel.optString("tag_name", "");
        info.name = rel.optString("name", info.tag);
        info.notes = rel.optString("body", "");
        JSONArray assets = rel.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (a.optString("name", "").toLowerCase().endsWith(".apk")) {
                    info.apkUrl = a.optString("browser_download_url", "");
                    info.apkSize = a.optLong("size", 0);
                    break;
                }
            }
        }
        if (info.apkUrl == null || info.apkUrl.isEmpty())
            throw new Exception("Belum ada version.json / release APK di repo " + repo + ".");
        return info;
    }

    public static boolean isNewer(String current, String tag) {
        String t = tag == null ? "" : tag.trim().replaceFirst("^[vV]", "");
        String c = current == null ? "0" : current.trim().replaceFirst("^[vV]", "");
        String[] tp = t.split("[^0-9]+"), cp = c.split("[^0-9]+");
        for (int i = 0; i < Math.max(tp.length, cp.length); i++) {
            int tv = i < tp.length && !tp[i].isEmpty() ? Integer.parseInt(tp[i]) : 0;
            int cv = i < cp.length && !cp[i].isEmpty() ? Integer.parseInt(cp[i]) : 0;
            if (tv != cv) return tv > cv;
        }
        return false;
    }

    /** Unduh APK update; tolak host selain GitHub. Return file. */
    public static File download(Context ctx, String repo, Info info) throws Exception {
        if (!validRepo(repo)) throw new Exception("Repo tidak valid.");
        boolean okUrl = info.apkUrl != null && (info.apkUrl.startsWith("https://github.com/" + repo + "/releases/download/")
            || info.apkUrl.startsWith("https://raw.githubusercontent.com/" + repo + "/"));
        if (!okUrl)
            throw new Exception("URL APK bukan dari repo " + repo + ". Dibatalkan demi keamanan.");
        URL url = new URL(info.apkUrl);
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setConnectTimeout(20000); con.setReadTimeout(60000);
        con.setInstanceFollowRedirects(true);
        con.setRequestProperty("User-Agent", "AutoTradingCryptoGold/1.0.1");
        int code = con.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("Unduh gagal HTTP " + code);
        String host = con.getURL().getHost();
        if (!host.equals("github.com") && !host.endsWith(".githubusercontent.com"))
            throw new Exception("Redirect ke host asing (" + host + "). Dibatalkan.");
        File out = ApkProvider.updateFile(ctx);
        try (InputStream in = con.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
        }
        if (info.apkUrl.endsWith(".b64")) {
            // APK disimpan sebagai teks base64 di repo (push API hanya teks UTF-8)
            byte[] raw = java.nio.file.Files.readAllBytes(out.toPath());
            byte[] decoded = android.util.Base64.decode(new String(raw, "UTF-8").replaceAll("\\s", ""), android.util.Base64.DEFAULT);
            try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(decoded); }
        }
        if (out.length() < 10000) throw new Exception("File APK hasil unduhan terlalu kecil, kemungkinan rusak.");
        return out;
    }

    /** Buka installer Android. Return pesan bila izin install belum diberikan. */
    public static String install(Context ctx) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return "Izinkan dulu \"Install aplikasi tidak dikenal\" untuk aplikasi ini, lalu tekan tombol install lagi.";
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ApkProvider.updateUri(), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
        return "Installer Android dibuka. Pastikan versi dan tanda tangan sama, lalu konfirmasi install.";
    }
}
