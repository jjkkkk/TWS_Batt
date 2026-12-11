package dev.budlog;
import android.app.Notification;
import android.service.notification.*;
import java.util.regex.*;

public class Capod extends NotificationListenerService {
    private static final String PACKAGE="eu.darken.capod";
    private static final String FIELD="(\\d{1,3}%|N/A|값 없음|—)";
    private static final Pattern FORMAT=Pattern.compile("^"+FIELD+" +"+FIELD+" +"+FIELD+" ~ .+$");
    @Override public void onListenerConnected() {
        StatusBarNotification[] current=getActiveNotifications();
        if(current!=null) for(StatusBarNotification item:current) onNotificationPosted(item);
    }
    @Override public void onNotificationPosted(StatusBarNotification item) {
        if(item==null || !PACKAGE.equals(item.getPackageName()) || !Store.prefs(this).getBoolean("enabled",false)) return;
        Notification n=item.getNotification();
        String channel=PACKAGE+".notification.channel.device.status";
        if(!channel.equals(n.getChannelId()) && !(channel+".connected").equals(n.getChannelId())) return;
        String address=Store.address(this,1);
        if(address.isEmpty()) return;
        String title=String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TITLE));
        Matcher match=FORMAT.matcher(title);
        if(!match.matches()) return;
        int[] levels={-1,-1,-1};
        int[] order={2,0,1};
        long time=item.getPostTime();
        for(int i=0;i<3;i++) {
            String value=match.group(i+1);
            if(!value.endsWith("%")) continue;
            int percent=Integer.parseInt(value.substring(0,value.length()-1));
            int slot=order[i];
            if(percent<=100 && time>Store.prefs(this).getLong(Store.key(1,slot)+"time",0)) levels[slot]=percent;
        }
        if(levels[0]<0 && levels[1]<0 && levels[2]<0) return;
        Store.record(this,1,address,levels,new long[]{time,time,time});
        Store.prefs(this).edit().putString("note1","CAPod 알림에서 마지막 잔량 확인").apply();
    }
}
