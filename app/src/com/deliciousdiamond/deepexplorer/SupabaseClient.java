package com.deliciousdiamond.deepexplorer;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class SupabaseClient {
    static final String BASE = "https://joceomghsvuhvdrrlnpd.supabase.co";
    static final String KEY = "sb_publishable_-i3tH12mzKQRnLSsn9uAig_g13eZuvP";
    interface Callback { void ok(JSONObject body); void fail(String message); }
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private SupabaseClient() {}
    private static JSONObject request(String method, String path, String bearer, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000); c.setReadTimeout(15000);
        c.setRequestProperty("apikey", KEY);
        c.setRequestProperty("Authorization", "Bearer " + (bearer == null || bearer.isEmpty() ? KEY : bearer));
        c.setRequestProperty("Content-Type", "application/json");
        if (body != null) { c.setDoOutput(true); byte[] out=body.toString().getBytes(StandardCharsets.UTF_8); c.getOutputStream().write(out); }
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) { try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) { String l; while((l=r.readLine())!=null) sb.append(l); } }
        String text = sb.toString();
        if (c.getResponseCode() >= 400) throw new Exception(extractError(text));
        return text.trim().isEmpty() ? new JSONObject() : new JSONObject(text);
    }
    private static String extractError(String text) {
        try { JSONObject o=new JSONObject(text); String m=o.optString("msg",o.optString("error_description",o.optString("message", ""))); if(!m.isEmpty()) return m; } catch(Throwable ignored) {}
        return "请求失败";
    }
    private static void run(final Callback cb, final String method, final String path, final String bearer, final JSONObject body) {
        IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    final JSONObject r = request(method, path, bearer, body);
                    MAIN.post(new Runnable() { @Override public void run() { cb.ok(r); } });
                } catch (Throwable t) {
                    final String msg = t.getMessage() == null ? "网络错误" : t.getMessage();
                    MAIN.post(new Runnable() { @Override public void run() { cb.fail(msg); } });
                }
            }
        });
    }
    static void sendOtp(boolean email, String identifier, String password, Callback cb) {
        try {
            JSONObject body = new JSONObject();
            if (email) { body.put("email", identifier); body.put("create_user", true); }
            else { body.put("phone", identifier); body.put("create_user", true); }
            run(cb, "POST", "/auth/v1/otp", null, body);
        } catch (Throwable t) { cb.fail(t.getMessage()); }
    }
    static void verify(Context c, boolean email, String identifier, String code, Callback cb) {
        try {
            JSONObject body = new JSONObject();
            body.put("type", email ? "email" : "sms");
            if (email) body.put("email", identifier); else body.put("phone", identifier);
            body.put("token", code);
            run(new Callback() {
                @Override public void ok(JSONObject r) {
                    try {
                        String access = r.optString("access_token", "");
                        String refresh = r.optString("refresh_token", "");
                        if (access.isEmpty()) { cb.fail("验证成功但没有返回会话"); return; }
                        AccountStore.save(c, access, refresh, identifier);
                        sync(c, access);
                        cb.ok(r);
                    } catch (Throwable t) { cb.fail(t.getMessage()); }
                }
                @Override public void fail(String m) { cb.fail(m); }
            }, "POST", "/auth/v1/verify", null, body);
        } catch (Throwable t) { cb.fail(t.getMessage()); }
    }
    static void syncIfLoggedIn(Context c) {
        String token = AccountStore.token(c);
        if (!token.isEmpty()) sync(c, token);
    }
    private static void sync(Context c, String token) {
        IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject user = request("GET", "/auth/v1/user", token, null);
                    JSONObject meta = user.optJSONObject("user_metadata");
                    JSONArray cloudBookmarks = meta == null ? null : meta.optJSONArray("bookmarks");
                    JSONArray cloudHistory = meta == null ? null : meta.optJSONArray("history");
                    if (cloudBookmarks != null) BookmarkStore.mergeJson(c, cloudBookmarks);
                    if (cloudHistory != null) HistoryStore.mergeFromJson(c, cloudHistory);
                    if (meta != null && !AccountProfile.isCustomized(c)) {
                        String cloudAvatar = meta.optString("avatar", "");
                        if (!cloudAvatar.isEmpty()) {
                            AccountProfile.importFromCloud(c, meta.optString("nickname", ""),
                                    cloudAvatar, meta.optInt("avatar_color", 0));
                        }
                    }
                    JSONObject data = new JSONObject();
                    data.put("bookmarks", BookmarkStore.toJson(c));
                    data.put("history", HistoryStore.toJson(c));
                    data.put("nickname", AccountProfile.nickname(c));
                    data.put("avatar", AccountProfile.avatar(c));
                    data.put("avatar_color", AccountProfile.colorIndex(c));
                    JSONObject update = new JSONObject(); update.put("data", data);
                    request("PUT", "/auth/v1/user", token, update);
                } catch (Throwable ignored) {
                }
            }
        });
    }
}
