package dev.budlog;

import android.Manifest;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.text.SimpleDateFormat;
import java.util.*;

/** Local bounded history. Callers supply only event labels, numeric status and levels. */
final class Diagnostics {
    private static final int LIMIT = 100;
    private static final SimpleDateFormat CLOCK = new SimpleDateFormat("MM-dd HH:mm:ss",Locale.US);

    static synchronized void add(Context c,String message) {
        SharedPreferences p=c.getSharedPreferences("diagnostics",0);
        int next=p.getInt("next",0);
        String line=CLOCK.format(new Date())+"  "+message;
        p.edit().putString("line"+next,line).putInt("next",(next+1)%LIMIT).apply();
    }

    static synchronized String report(Context c) {
        SharedPreferences p=c.getSharedPreferences("diagnostics",0);
        int next=p.getInt("next",0);
        boolean connect=c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
        boolean scan=c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED;
        BluetoothAdapter adapter=c.getSystemService(BluetoothManager.class).getAdapter();
        StringBuilder out=new StringBuilder("배터리 히스토리 0.9.5 · Android ").append(Build.VERSION.SDK_INT)
            .append(" · ").append(Build.MODEL).append("\nCONNECT=").append(connect)
            .append(" SCAN=").append(scan).append(" Bluetooth=").append(connect && adapter!=null && adapter.isEnabled())
            .append(" 자동기록=").append(Store.prefs(c).getBoolean("enabled",false)).append('\n');
        for (int d=0;d<Store.NAMES.length;d++) {
            out.append("기기 "+(d+1)+" 모드="+Store.kind(c,d)).append(" 지정=").append(!Store.address(c,d).isEmpty());
            for (int i=0;i<3;i++) {
                String k=Store.key(d,i);
                int level=Store.prefs(c).getInt(k,-1);
                out.append(" ").append(Store.PARTS[i]).append("=");
                if (level<0) out.append("—");
                else out.append(level).append("%@").append(CLOCK.format(new Date(Store.prefs(c).getLong(k+"time",0))));
            }
            out.append('\n');
        }
        for (int i=0;i<LIMIT;i++) {
            String line=p.getString("line"+((next+i)%LIMIT),null);
            if (line!=null) out.append(line).append('\n');
        }
        return out.toString();
    }
}
