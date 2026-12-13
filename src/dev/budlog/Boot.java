package dev.budlog;
import android.content.*;
public class Boot extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())&&Store.prefs(c).getBoolean("enabled",false)
           &&c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")==0&&c.checkSelfPermission("android.permission.BLUETOOTH_SCAN")==0)
            try{c.startForegroundService(new Intent(c,Monitor.class));}
            catch(RuntimeException e){Diagnostics.add(c,"자동 시작 제한");}
    }
}
