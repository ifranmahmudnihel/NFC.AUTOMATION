package com.antigem.automationhub;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

public class ShizukuBridge {
    public static class CmdResult {
        public final boolean ok;
        public final String output;
        public final int exitCode;
        public CmdResult(boolean ok, String output, int exitCode) { this.ok = ok; this.output = output; this.exitCode = exitCode; }
    }

    public static boolean isInstalled(Context ctx) {
        try { ctx.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0); return true; } catch (Exception e) { return false; }
    }

    public static boolean binderAlive() {
        try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; }
    }

    public static boolean hasPermission() {
        try {
            if (!binderAlive()) return false;
            if (Shizuku.isPreV11()) return false;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }

    public static void requestPermission(int requestCode) {
        try {
            if (!binderAlive()) return;
            if (Shizuku.isPreV11()) return;
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(requestCode);
            }
        } catch (Throwable ignored) {}
    }

    public static String status(Context ctx) {
        boolean installed = false;
        try { installed = isInstalled(ctx); } catch (Exception ignored) {}
        String s = "installed=" + installed;
        try {
            boolean binder = Shizuku.pingBinder();
            s += " binder=" + binder;
            if (binder) {
                s += " preV11=" + Shizuku.isPreV11();
                try { s += " permission=" + (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED); } catch (Throwable ignored) {}
                try { s += " uid=" + Shizuku.getUid(); } catch (Throwable ignored) {}
                try { s += " api=" + Shizuku.getVersion(); } catch (Throwable ignored) {}
                try { s += " patch=" + Shizuku.getServerPatchVersion(); } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            s += " error=" + t.getClass().getSimpleName() + ":" + t.getMessage();
        }
        return s;
    }

    public static CmdResult exec(String command, int timeoutSec) {
        if (!binderAlive()) return new CmdResult(false, "Shizuku binder not running. Open Shizuku and start it.", -1);
        if (!hasPermission()) return new CmdResult(false, "Shizuku permission not granted.", -1);
        Process p = null;
        try {
            String[] cmd = new String[]{"sh", "-c", command};
            // Shizuku.newProcess is private in API 13.1.5; invoke via reflection.
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Object proc = m.invoke(null, cmd, null, null);
            if (!(proc instanceof Process)) {
                return new CmdResult(false, "Shizuku newProcess returned unexpected type", -1);
            }
            p = (Process) proc;
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            BufferedReader er = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) { sb.append(line).append("\n"); }
            while ((line = er.readLine()) != null) { sb.append(line).append("\n"); }
            int code = p.waitFor();
            String out = sb.toString().trim();
            if (out.isEmpty()) out = "(exit " + code + ")";
            else out = out + "\n(exit " + code + ")";
            return new CmdResult(code == 0, out, code);
        } catch (Throwable t) {
            return new CmdResult(false, "Shizuku exec failed: " + t.getClass().getSimpleName() + ": " + t.getMessage(), -1);
        } finally {
            try { if (p != null) p.destroy(); } catch (Exception ignored) {}
        }
    }
}
