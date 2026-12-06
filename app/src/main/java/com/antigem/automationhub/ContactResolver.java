package com.antigem.automationhub;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

import java.util.ArrayList;
import java.util.List;

public class ContactResolver {
    public static class ContactMatch {
        public final String name;
        public final String number;
        public ContactMatch(String name, String number) { this.name = name; this.number = number; }
    }

    public static List<ContactMatch> findByName(Context ctx, String query) {
        List<ContactMatch> out = new ArrayList<ContactMatch>();
        if (query == null) return out;
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return out;
        Cursor c = null;
        try {
            Uri uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI;
            String[] proj = new String[]{
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
            };
            c = ctx.getContentResolver().query(uri, proj, null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (c == null) return out;
            while (c.moveToNext()) {
                String name = c.getString(0);
                String num = c.getString(1);
                if (name == null || num == null) continue;
                String nl = name.toLowerCase();
                if (nl.equals(q) || nl.startsWith(q) || nl.contains(q) || q.contains(nl)) {
                    out.add(new ContactMatch(name, normalize(num, AppStore.getRule(ctx, "default_country_code", "+880"))));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
        // dedupe by number
        List<ContactMatch> dedup = new ArrayList<ContactMatch>();
        for (ContactMatch m : out) {
            boolean seen = false;
            for (ContactMatch d : dedup) { if (d.number.equals(m.number)) { seen = true; break; } }
            if (!seen) dedup.add(m);
        }
        return dedup;
    }

    public static String normalize(String raw, String defaultCountryCode) {
        if (raw == null) return "";
        String s = raw.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "");
        if (s.startsWith("00")) s = "+" + s.substring(2);
        if (s.startsWith("+")) return s;
        // local number
        if (s.startsWith("0") && defaultCountryCode != null && !defaultCountryCode.trim().isEmpty()) {
            String cc = defaultCountryCode.trim();
            if (!cc.startsWith("+")) cc = "+" + cc;
            return cc + s.substring(1);
        }
        if (defaultCountryCode != null && !defaultCountryCode.trim().isEmpty() && s.length() >= 6 && s.length() <= 12) {
            String cc = defaultCountryCode.trim();
            if (!cc.startsWith("+")) cc = "+" + cc;
            // if it already looks like it includes country code without +, don't double-add crudely
            if (s.startsWith(cc.substring(1))) return "+" + s;
            return cc + s;
        }
        return s;
    }

    public static String digitsOnly(String num) {
        if (num == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < num.length(); i++) {
            char ch = num.charAt(i);
            if (ch >= '0' && ch <= '9') sb.append(ch);
        }
        return sb.toString();
    }
}
