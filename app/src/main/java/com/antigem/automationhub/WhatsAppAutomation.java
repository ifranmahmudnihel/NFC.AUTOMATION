package com.antigem.automationhub;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class WhatsAppAutomation {
    public static boolean trySend(AccessibilityService svc) {
        if (svc == null) return false;
        AccessibilityNodeInfo root = svc.getRootInActiveWindow();
        if (root == null) return false;
        try {
            // Common WhatsApp send button ids/descriptions across versions
            String[] ids = new String[]{"com.whatsapp:id/send", "com.whatsapp:id/send_container", "com.whatsapp:id/conversation_entry_action_button"};
            for (String id : ids) {
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(id);
                if (nodes != null) {
                    for (AccessibilityNodeInfo n : nodes) {
                        if (n != null && n.isClickable()) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true; }
                        AccessibilityNodeInfo p = n == null ? null : n.getParent();
                        if (p != null && p.isClickable()) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true; }
                    }
                }
            }
            // Fallback by content description
            List<AccessibilityNodeInfo> byDesc = root.findAccessibilityNodeInfosByText("Send");
            if (byDesc != null) {
                for (AccessibilityNodeInfo n : byDesc) {
                    if (clickClickable(n)) return true;
                }
            }
            // Try Hindi/other common desc (best-effort)
            CharSequence desc = root.getContentDescription();
            return clickByDesc(root, "send") || clickByDesc(root, "भेजें");
        } catch (Exception e) {
            return false;
        } finally {
            try { root.recycle(); } catch (Exception ignored) {}
        }
    }

    private static boolean clickByDesc(AccessibilityNodeInfo node, String needle) {
        if (node == null) return false;
        try {
            CharSequence d = node.getContentDescription();
            if (d != null && d.toString().toLowerCase().contains(needle.toLowerCase())) {
                if (clickClickable(node)) return true;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                if (clickByDesc(node.getChild(i), needle)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static boolean clickClickable(AccessibilityNodeInfo n) {
        if (n == null) return false;
        if (n.isClickable()) { n.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true; }
        AccessibilityNodeInfo p = n.getParent();
        int depth = 0;
        while (p != null && depth < 4) {
            if (p.isClickable()) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true; }
            p = p.getParent(); depth++;
        }
        return false;
    }
}
