package com.deliciousdiamond.deepexplorer;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class HistoryStore {
    private static final String FILE = "deepexplorer_history";
    private static final int MAX = 200;
    static final class Item { final String title, url; Item(String t,String u){title=t;url=u;} }
    private static SharedPreferences prefs(Context c){ return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
    static List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("items", "[]"));
            for (int i=0;i<a.length();i++){ JSONObject o=a.optJSONObject(i); if(o!=null){String u=o.optString("url"); if(!u.isEmpty()) out.add(new Item(o.optString("title",u),u));}}
        } catch (Throwable ignored) {}
        return out;
    }
    static void add(Context c, String title, String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        List<Item> items = list(c);
        List<Item> next = new ArrayList<>();
        next.add(new Item(title == null || title.isEmpty() ? url : title, url));
        for (Item it : items) if (!url.equals(it.url) && next.size() < MAX) next.add(it);
        JSONArray a = new JSONArray();
        for (Item it : next) { try { JSONObject o=new JSONObject(); o.put("title",it.title); o.put("url",it.url); a.put(o);} catch(Throwable ignored){} }
        prefs(c).edit().putString("items", a.toString()).apply();
    }
    static JSONArray toJson(Context c) {
        JSONArray a = new JSONArray();
        for (Item it : list(c)) { try { JSONObject o=new JSONObject(); o.put("title",it.title); o.put("url",it.url); a.put(o);} catch(Throwable ignored){} }
        return a;
    }
    static void mergeFromJson(Context c, JSONArray cloud) {
        if (cloud == null) return;
        List<Item> local = list(c);
        List<Item> merged = new ArrayList<>(local);
        for (int i=0;i<cloud.length();i++){ JSONObject o=cloud.optJSONObject(i); if(o==null)continue; String u=o.optString("url"); if(u.isEmpty())continue; boolean found=false; for(Item it:merged) if(u.equals(it.url)){found=true;break;} if(!found && merged.size()<MAX) merged.add(new Item(o.optString("title",u),u)); }
        JSONArray a = new JSONArray();
        for (Item it : merged) { try { JSONObject o=new JSONObject(); o.put("title",it.title); o.put("url",it.url); a.put(o);} catch(Throwable ignored){} }
        prefs(c).edit().putString("items", a.toString()).apply();
    }
}
