package com.ion.batterymonitor;

import android.content.Context;

/** Local UI choice only; selecting Root does not grant or request superuser access. */
final class AccessMode {
    private static final String PREF="access_mode", KEY="root";
    private AccessMode(){}
    static boolean root(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getBoolean(KEY,false);}
    static void setRoot(Context c,boolean enabled){if(root(c)!=enabled)RootSnapshots.clear();c.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().putBoolean(KEY,enabled).apply();}
    static String label(Context c){return root(c)?"Root":"Standard";}
}
