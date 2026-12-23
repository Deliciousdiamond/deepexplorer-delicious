package com.deliciousdiamond.deepexplorer;

import android.content.Context;
import android.content.SharedPreferences;

final class AccountStore {
    private static final String FILE = "deepexplorer_account";
    static boolean isLoggedIn(Context c) { return !token(c).isEmpty(); }
    static String token(Context c) { return prefs(c).getString("access", ""); }
    static String refreshToken(Context c) { return prefs(c).getString("refresh", ""); }
    static String identifier(Context c) { return prefs(c).getString("identifier", ""); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
    static void save(Context c, String access, String refresh, String identifier) {
        prefs(c).edit().putString("access", access).putString("refresh", refresh)
                .putString("identifier", identifier).apply();
    }
    static void clear(Context c) { prefs(c).edit().clear().apply(); }
}
