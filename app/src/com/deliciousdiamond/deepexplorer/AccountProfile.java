package com.deliciousdiamond.deepexplorer;

import android.content.Context;
import android.content.SharedPreferences;

/** Local account profile (nickname + emoji avatar + color), synced via user_metadata. */
final class AccountProfile {
    static final String[] AVATARS = {"🙂", "🐱", "🦊", "🐼", "🚀", "🌙", "⭐", "🐳"};
    static final int[] COLORS = {0xFFD6E3FF, 0xFFFFDBC8, 0xFFD8F2DA, 0xFFF6D5F7,
            0xFFE3D9FF, 0xFFFFE9A8, 0xFFCDE7FF, 0xFFFFD7E4};
    private static final String FILE = "deepexplorer_profile";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean isCustomized(Context c) {
        return prefs(c).getBoolean("customized", false);
    }

    static String nickname(Context c) {
        String value = prefs(c).getString("nickname", "");
        return value == null || value.trim().isEmpty() ? AccountStore.identifier(c) : value;
    }

    static String avatar(Context c) {
        return prefs(c).getString("avatar", AVATARS[0]);
    }

    static int colorIndex(Context c) {
        return Math.max(0, Math.min(prefs(c).getInt("color", 0), COLORS.length - 1));
    }

    static int color(Context c) {
        return COLORS[colorIndex(c)];
    }

    static void save(Context c, String nickname, String avatar, int colorIndex) {
        prefs(c).edit().putString("nickname", nickname == null ? "" : nickname.trim())
                .putString("avatar", avatar == null ? AVATARS[0] : avatar)
                .putInt("color", Math.max(0, Math.min(colorIndex, COLORS.length - 1)))
                .putBoolean("customized", true).apply();
    }

    static void importFromCloud(Context c, String nickname, String avatar, int colorIndex) {
        prefs(c).edit().putString("nickname", nickname == null ? "" : nickname.trim())
                .putString("avatar", avatar == null ? AVATARS[0] : avatar)
                .putInt("color", Math.max(0, Math.min(colorIndex, COLORS.length - 1))).apply();
    }
}
