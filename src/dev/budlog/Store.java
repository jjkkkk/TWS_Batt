package dev.budlog;

import android.content.Context;
import android.content.SharedPreferences;

final class Store {
    static final String[] NAMES = {"Galaxy Buds", "AirPods", "이어폰 3", "이어폰 4", "이어폰 5", "이어폰 6"};
    static final String[] PARTS = {"케이스", "R", "L"};
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("readings", 0); }
    static String address(Context c, int id) { return prefs(c).getString("device" + id, ""); }

    static final String[] ICONS={"케이스","이어버드","스템형","헤드폰","🎧","🎵","⭐","💚"};
    static final int[] DRAWABLES={R.drawable.charging_case,R.drawable.buds,R.drawable.stem,R.drawable.headset};

    static int find(Context c,String address) {
        if (!address.isEmpty()) for (int i=0;i<NAMES.length;i++)
            if (address.equals(address(c,i))) return i;
        return -1;
    }

    static java.util.List<Integer> registered(Context c) {
        java.util.List<Integer> ids=new java.util.ArrayList<>();
        for (int i=0;i<NAMES.length;i++) if (!address(c,i).isEmpty()) ids.add(i);
        return ids;
    }

    static String displayName(Context c,int id) {
        String address=address(c,id);
        if (address.isEmpty()) return NAMES[id];
        String custom=prefs(c).getString("title"+id,"");
        if (!custom.isEmpty()) return custom;
        String key="cachedName"+id;
        try {
            android.bluetooth.BluetoothAdapter adapter=c.getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
            if (adapter!=null && adapter.isEnabled()) {
                android.bluetooth.BluetoothDevice device=adapter.getRemoteDevice(address);
                String name=device.getAlias();
                if (name==null || name.trim().isEmpty()) name=device.getName();
                if (name!=null && !name.trim().isEmpty()) {
                    if (!name.equals(prefs(c).getString(key,""))) prefs(c).edit().putString(key,name).apply();
                    return name;
                }
            }
        } catch (SecurityException ignored) { /* Permission may be revoked while offline. */ }
        return prefs(c).getString(key,NAMES[id]);
    }

    static void select(Context c, int id, String address) {
        if (address(c,id).equals(address)) return;
        SharedPreferences.Editor e = prefs(c).edit().putString("device" + id, address);
        for (int part = 0; part < 3; part++) e.remove(key(id,part)).remove(key(id,part)+"time");
        e.remove("icon"+id).remove("note"+id).remove("title"+id).remove("cachedName"+id).apply();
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
            edit.putString("note"+id, id>=2 ? "블루투스 전체 잔량" : id == 0 ? "블루투스 상태 패킷 수신" : seen==null ? "에어팟 직접 수신 · AAP" : "근거리 BLE 신호 수신 · 10% 단위").apply();
            Widget.update(c);
        }
    }
}
