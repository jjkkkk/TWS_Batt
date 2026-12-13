package dev.budlog;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.View;
import java.util.*;
import org.json.*;

final class History extends View {
    final JSONArray points;
    final int days;
    static final int[] colors={0xff9266cc,0xff00836c,0xff276ac5};
    History(Context c,int id,int days){super(c);this.days=days;points=read(c,id);}
    static JSONArray read(Context c,int id){
        try{return new JSONArray(c.getSharedPreferences("graphs",0).getString("p"+id,"[]"));}
        catch(JSONException e){return new JSONArray();}
    }
    static void save(Context c,int id,int[] values,long now){
        JSONArray list=read(c,id);
        long bucket=now/900000;
        JSONArray row=list.optJSONArray(list.length()-1);
        if(row==null||row.optLong(0)!=bucket){
            row=new JSONArray().put(bucket).put(-1).put(-1).put(-1);
            list.put(row);
        }
        while(list.length()>2880||list.optJSONArray(0).optLong(0)<bucket-2879)list.remove(0);
        try{for(int j=0;j<3;j++)if(values[j]>=0&&values[j]<=100)row.put(j+1,values[j]);}
        catch(JSONException e){return;}
        c.getSharedPreferences("graphs",0).edit().putString("p"+id,list.toString()).apply();
    }
    protected void onDraw(Canvas g){
        float d=getResources().getDisplayMetrics().density,w=getWidth()/d,h=getHeight()/d;
        g.scale(d,d);Paint p=new Paint(3);p.setTextSize(11);p.setColor(0xff687d92);
        for(int i=0;i<=2;i++){
            float y=12+i*(h-34)/2;
            g.drawText(""+(100-i*50),0,y+4,p);g.drawLine(28,y,w,y,p);
        }
        g.drawText(days+"일 전",28,h-4,p);g.drawText("현재",w-24,h-4,p);
        long now=System.currentTimeMillis()/900000;
        for(int j=0;j<3;j++){
            long prev=-1;float px=0,py=0;p.setColor(colors[j]);p.setStrokeWidth(1.6f);
            for(int i=0;i<points.length();i++){
                JSONArray row=points.optJSONArray(i);
                long t=row.optLong(0);int v=row.optInt(j+1);
                if(v<0||now-t>days*96||t>now)continue;
                float x=w-3-(w-31)*(now-t)/(days*96),y=12+(h-34)*(100-v)/100;
                if(prev>=0&&t-prev<=24)g.drawLine(px,py,x,y,p);
                g.drawCircle(x,y,2,p);prev=t;px=x;py=y;
            }
        }
    }
    static void alerts(Context c,int id){
        SharedPreferences p=Store.prefs(c);
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(!m.areNotificationsEnabled())return;
        long newest=0;
        for(int j=0;j<4;j++){
            String k=Store.key(id,j);
            int v=p.getInt(k,-1),hours=p.getInt("stale"+id,0);
            long time=p.getLong(k+"time",0);
            newest=Math.max(newest,time);
            boolean total=Store.kind(c,id)==2;
            boolean show=j==3?hours>0&&newest>0&&System.currentTimeMillis()-newest>=hours*Reading.HOUR:
                p.getBoolean((j==0&&!total?"box":"low")+id,false)&&v>=0&&v<=(j==0&&!total?20:10)&&System.currentTimeMillis()-time<Reading.HOUR;
            if(show==p.getBoolean("sent"+k,false))continue;
            int code=100+id*4+j;
            if(show){
                m.createNotificationChannel(new NotificationChannel("levels","잔량과 기록",3));
                m.notify(code,new Notification.Builder(c,"levels").setSmallIcon(R.drawable.icon)
                  .setContentTitle(Store.displayName(c,id)).setAutoCancel(true)
                  .setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE))
                  .setContentText(j==3?hours+"시간 이상 새 기록 없음":(total?"전체":Store.PARTS[j])+" "+v+"%").build());
            }else m.cancel(code);
            p.edit().putBoolean("sent"+k,show).apply();
        }
    }
}
