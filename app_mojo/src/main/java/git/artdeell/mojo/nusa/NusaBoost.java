package git.artdeell.mojo.nusa;

import android.app.Activity;
import android.os.Build;
import android.os.Process;
import android.view.Display;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import git.artdeell.mojo.prefs.LauncherPreferences;

/**
 * Mode Optimasi Nusa.
 * - Sisi Android: layar tetap menyala, refresh rate tertinggi, prioritas thread UI.
 * - Sisi game: menurunkan beberapa opsi grafis di options.txt, dan mengembalikan nilai asli
 *   saat mode dimatikan.
 * Catatan: ini tidak mengubah clock CPU/GPU (butuh root). Hasilnya bervariasi per HP.
 */
public final class NusaBoost {
    private NusaBoost() {}

    // ---------- sisi Android ----------
    public static void applyWindowBoost(Activity a) {
        if (!LauncherPreferences.PREF_NUSA_BOOST_MODE) return;
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY);
        } catch (Throwable ignored) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Display d = a.getWindowManager().getDefaultDisplay();
                Display.Mode cur = d.getMode();
                Display.Mode best = cur;
                for (Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() == cur.getPhysicalWidth()
                            && m.getPhysicalHeight() == cur.getPhysicalHeight()
                            && m.getRefreshRate() > best.getRefreshRate()) {
                        best = m;
                    }
                }
                WindowManager.LayoutParams lp = a.getWindow().getAttributes();
                lp.preferredDisplayModeId = best.getModeId();
                a.getWindow().setAttributes(lp);
            } catch (Throwable ignored) {}
        }
    }

    // ---------- sisi game (options.txt) ----------
    private static final String[] KEYS = {
            "renderDistance", "simulationDistance", "particles", "graphicsMode",
            "mipmapLevels", "biomeBlendRadius", "entityDistanceScaling",
            "entityShadows", "fancyGraphics", "ao", "bobView"
    };

    /** Terapkan atau kembalikan opsi grafis sebelum game membaca options.txt. */
    public static void sync(File gameDir) {
        try {
            File opt = new File(gameDir, "options.txt");
            File orig = new File(gameDir, "options.nusa_orig");
            if (LauncherPreferences.PREF_NUSA_BOOST_MODE) apply(opt, orig);
            else restore(opt, orig);
        } catch (Throwable ignored) {
            // jangan sampai gagal baca/tulis opsi menghentikan game
        }
    }

    private static void apply(File opt, File orig) throws Exception {
        if (!opt.exists()) return; // belum pernah dijalankan: pakai bawaan game
        List<String> lines = readLines(opt);
        Map<String, String> saved = orig.exists() ? readMap(orig) : new LinkedHashMap<String, String>();
        boolean changed = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int c = line.indexOf(':');
            if (c <= 0) continue;
            String key = line.substring(0, c);
            if (!isTweakKey(key)) continue;
            String cur = line.substring(c + 1);
            String next = tweak(key, cur);
            if (next.equals(cur)) continue;
            if (!saved.containsKey(key)) saved.put(key, cur);
            lines.set(i, key + ":" + next);
            changed = true;
        }
        if (changed) {
            writeMap(orig, saved);
            writeLines(opt, lines);
        }
    }

    private static void restore(File opt, File orig) throws Exception {
        if (!orig.exists()) return;
        Map<String, String> saved = readMap(orig);
        if (opt.exists()) {
            List<String> lines = readLines(opt);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                int c = line.indexOf(':');
                if (c <= 0) continue;
                String key = line.substring(0, c);
                if (saved.containsKey(key)) lines.set(i, key + ":" + saved.get(key));
            }
            writeLines(opt, lines);
        }
        //noinspection ResultOfMethodCallIgnored
        orig.delete();
    }

    private static boolean isTweakKey(String key) {
        for (String k : KEYS) if (k.equals(key)) return true;
        return false;
    }

    private static boolean isBool(String v) {
        return "true".equals(v) || "false".equals(v);
    }

    private static boolean isNumber(String v) {
        try { Float.parseFloat(v); return true; } catch (NumberFormatException e) { return false; }
    }

    private static String tweak(String key, String cur) {
        switch (key) {
            case "renderDistance": return capInt(cur, 6);
            case "simulationDistance": return capInt(cur, 5);
            case "particles": return isNumber(cur) ? "2" : cur;
            case "graphicsMode": return isNumber(cur) ? "0" : cur;
            case "mipmapLevels":
            case "biomeBlendRadius": return isNumber(cur) ? "0" : cur;
            case "entityDistanceScaling": return capFloat(cur, 0.5f);
            case "entityShadows":
            case "fancyGraphics":
            case "ao":
            case "bobView":
                if (isBool(cur)) return "false";
                return isNumber(cur) ? "0" : cur;
            default: return cur;
        }
    }

    private static String capInt(String cur, int cap) {
        try { return String.valueOf(Math.min(Integer.parseInt(cur.trim()), cap)); }
        catch (NumberFormatException e) { return cur; }
    }

    private static String capFloat(String cur, float cap) {
        try { return String.format(Locale.US, "%s", Math.min(Float.parseFloat(cur.trim()), cap)); }
        catch (NumberFormatException e) { return cur; }
    }

    // ---------- util file ----------
    private static List<String> readLines(File f) throws Exception {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) out.add(l);
        }
        return out;
    }

    private static void writeLines(File f, List<String> lines) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static Map<String, String> readMap(File f) throws Exception {
        Map<String, String> m = new LinkedHashMap<>();
        for (String l : readLines(f)) {
            int c = l.indexOf(':');
            if (c > 0) m.put(l.substring(0, c), l.substring(c + 1));
        }
        return m;
    }

    private static void writeMap(File f, Map<String, String> m) throws Exception {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : m.entrySet()) lines.add(e.getKey() + ":" + e.getValue());
        writeLines(f, lines);
    }
}
