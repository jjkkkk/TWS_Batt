package dev.budlog;

import android.content.Context;
import android.content.SharedPreferences;

final class Store {
    static final String[] NAMES = {"갤럭시 버즈4", "에어팟 3세대"};
    static final String[] PARTS = {"케이스", "R", "L"};
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("readings", 0); }
    static String address(Context c, int id) { return prefs(c).getString("device" + id, ""); }

    static void select(Context c, int id, String address) {
        if (address(c,id).equals(address)) return;
        SharedPreferences.Editor e = prefs(c).edit().putString("device" + id, address);
        for (int part = 0; part < 3; part++) e.remove(key(id,part)).remove(key(id,part)+"time");
        e.remove("note"+id).apply();
        Widget.update(c);
    }

    static String key(int device, int part) { return device + "." + part; }

    static void record(Context c, int id, String address, int[] levels, long[] seen) {
        if (!address(c,id).equals(address)) return;
        SharedPreferences.Editor edit = prefs(c).edit();
        long now = System.currentTimeMillis();
        boolean received = false;
        for (int i=0; i<3; i++) {
            if (levels[i] < 0 || levels[i] > 100) continue;
            String k = key(id,i);
            edit.putInt(k, levels[i]).putLong(k+"time", seen == null ? now : seen[i]);
            received = true;
        }
        if (received) {
            edit.putString("note"+id, id == 0 ? "블루투스 상태 패킷 수신" : seen==null ? "에어팟 직접 수신 · AAP" : "근거리 BLE 신호 수신 · 10% 단위").apply();
            Widget.update(c);
        }
    }
}
