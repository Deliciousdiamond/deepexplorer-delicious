package com.deliciousdiamond.deepexplorer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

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

    static File imageFile(Context c) {
        return new File(c.getFilesDir(), "profile_avatar.jpg");
    }

    static boolean hasCustomImage(Context c) {
        return prefs(c).getBoolean("custom_image", false) && imageFile(c).exists();
    }

    static Bitmap loadImage(Context c) {
        if (!hasCustomImage(c)) return null;
        try { return BitmapFactory.decodeFile(imageFile(c).getAbsolutePath()); }
        catch (Throwable ignored) { return null; }
    }

    static boolean setCustomImage(Context c, Uri uri) {
        if (uri == null) return false;
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(imageFile(c))) {
            if (in == null) return false;
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            prefs(c).edit().putBoolean("custom_image", true).putBoolean("customized", true).apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static void clearCustomImage(Context c) {
        try { imageFile(c).delete(); } catch (Throwable ignored) {}
        prefs(c).edit().putBoolean("custom_image", false).apply();
    }

    static void setUseEmoji(Context c) {
        prefs(c).edit().putBoolean("custom_image", false).putBoolean("customized", true).apply();
    }

    static void importFromCloud(Context c, String nickname, String avatar, int colorIndex) {
        prefs(c).edit().putString("nickname", nickname == null ? "" : nickname.trim())
                .putString("avatar", avatar == null ? AVATARS[0] : avatar)
                .putInt("color", Math.max(0, Math.min(colorIndex, COLORS.length - 1))).apply();
    }
}
