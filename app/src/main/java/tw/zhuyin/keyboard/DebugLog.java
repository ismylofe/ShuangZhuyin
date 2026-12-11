package tw.zhuyin.keyboard;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Small ring-buffer log of IME events, saved to a private file so the settings screen can show
 * and copy it. Never records committed text, only zhuyin being composed and lengths.
 */
final class DebugLog {
    private static final int MAX = 400;
    private static final String FILE = "debug.log";
    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private static Context app;
    private static boolean enabled = true;
    private static int unsaved;

    static synchronized void init(Context ctx) {
        app = ctx.getApplicationContext();
        enabled = Prefs.get(ctx).getBoolean(Prefs.DEBUG_LOG, false);
        if (lines.isEmpty()) {
            String old = readFile(app);
            if (!old.isEmpty()) for (String l : old.split("\n")) add(l);
        }
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        if (!(prev instanceof Handler)) Thread.setDefaultUncaughtExceptionHandler(new Handler(prev));
    }

    private static final class Handler implements Thread.UncaughtExceptionHandler {
        private final Thread.UncaughtExceptionHandler prev;

        Handler(Thread.UncaughtExceptionHandler prev) {
            this.prev = prev;
        }

        @Override
        public void uncaughtException(Thread t, Throwable e) {
            error("CRASH", e);
            save();
            if (prev != null) prev.uncaughtException(t, e);
        }
    }

    static synchronized void setEnabled(boolean on) {
        enabled = on;
    }

    private static void add(String l) {
        lines.addLast(l);
        while (lines.size() > MAX) lines.removeFirst();
    }

    static synchronized void log(String msg) {
        if (!enabled) return;
        add(fmt.format(new Date()) + " " + msg);
        if (++unsaved >= 25) save();
    }

    static synchronized void error(String where, Throwable e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String s = sw.toString();
        if (s.length() > 2500) s = s.substring(0, 2500);
        add(fmt.format(new Date()) + " !! " + where + ": " + s);
        save();
    }

    static synchronized void save() {
        unsaved = 0;
        if (app == null) return;
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        try (FileOutputStream o = new FileOutputStream(new File(app.getFilesDir(), FILE))) {
            o.write(sb.toString().getBytes("UTF-8"));
        } catch (Exception ignored) {
        }
    }

    static synchronized void clear(Context ctx) {
        lines.clear();
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getFilesDir(), FILE).delete();
    }

    static String readFile(Context ctx) {
        File f = new File(ctx.getFilesDir(), FILE);
        if (!f.exists()) return "";
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return new String(b, 0, n, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private DebugLog() {}
}
