package com.antigem.automationhub;

import android.content.Context;

public class AppCtx {
    private static Context app;
    public static void init(Context c) { if (c != null) app = c.getApplicationContext(); }
    public static Context get() { return app; }
}
