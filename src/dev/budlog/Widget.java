package dev.budlog;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.util.*;

public class Widget extends AppWidgetProvider {
    static int[] ids(Context c){return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,Widget.class));}
    static void update(Context c){new Widget().onUpdate(c,AppWidgetManager.getInstance(c),ids(c));}
    public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle b){onUpdate(c,m,new int[]{id});}
    public void onDeleted(Context c,int[] ids){
        SharedPreferences.Editor e=Store.prefs(c).edit();
        for(int id:ids){
            for(String k:Store.prefs(c).getAll().keySet()) if(k.startsWith("w"+id+"/")) e.remove(k);
            e.remove("pin"+id);
        }
        e.apply();
    }
    static int opt(Context c,int id,String key,int def){
        SharedPreferences p=Store.prefs(c);
        if(key.equals("names")) def=p.getBoolean("names",true)?1:0;
        if(key.equals("pin")) def=p.getInt("pin0",-1);
        def=p.getInt("w0/"+key,def);
        if(key.equals("pin") && id!=0) def=p.getInt("pin"+id,def);
        return p.getInt("w"+id+"/"+key,def);
    }
    static SizeF size(Context c,int id,boolean portrait){
        if(id==0)return new SizeF(168,180);
        Bundle b=AppWidgetManager.getInstance(c).getAppWidgetOptions(id);
        return new SizeF(Math.max(44,b.getInt(portrait?"appWidgetMinWidth":"appWidgetMaxWidth",150)),
            Math.max(44,b.getInt(portrait?"appWidgetMaxHeight":"appWidgetMinHeight",160)));
    }
    public void onUpdate(Context c,AppWidgetManager m,int[] ids){
        for(int id:ids){
            SizeF a=size(c,id,true), b=size(c,id,false);
            RemoteViews v=view(c,id,a);
            m.updateAppWidget(id,a.equals(b)?v:new RemoteViews(view(c,id,b),v));
        }
    }
    private RemoteViews view(Context c,int id,SizeF s){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);
        v.setImageViewBitmap(R.id.panel,draw(c,id,s));
        v.setContentDescription(R.id.panel,"배터리 히스토리 · 위젯 설정");
        v.setOnClickPendingIntent(R.id.panel,PendingIntent.getActivity(c,id,new Intent(c,Home.class).putExtra("widget",id),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }
    static Bitmap draw(Context c,int id,SizeF s){
        return draw(c,id,s,"",0);
    }
    static Bitmap draw(Context c,int id,SizeF s,String key,int value){
        float w=s.getWidth(),h=s.getHeight();
        float d=Math.min(c.getResources().getDisplayMetrics().density,(float)Math.sqrt(280000/(w*h)));
        Bitmap b=Bitmap.createBitmap(Math.round(w*d),Math.round(h*d),Bitmap.Config.ARGB_8888);
        Canvas g=new Canvas(b);g.scale(d,d);
        new Panel(c,id,g,w,h,key,value);
        return b;
    }
    static class Panel {
        Context c; int id,ink,muted; Canvas g; Paint p=new Paint(3);
        float text,icon,bar;
        String override;int value;
        int get(String k,int def){return k.equals(override)?value:opt(c,id,k,def);}
        void label(String s,float x,float y,float size,float width,int color,Paint.Align align){
            p.setTextAlign(align);p.setColor(color);p.setTextSize(size);
            if(p.measureText(s)>width)p.setTextSize(size*width/p.measureText(s));
            g.drawText(s,x,y-(p.ascent()+p.descent())/2,p);
        }
        void pic(int n,float x,float y,float r,int color){
            if(n>=4){label(Store.ICONS[n],x,y,r*1.65f,r*2,color,Paint.Align.CENTER);return;}
            Drawable a=c.getDrawable(Store.DRAWABLES[n]).mutate();a.setTint(color);
            a.setBounds(Math.round(x-r),Math.round(y-r),Math.round(x+r),Math.round(y+r));a.draw(g);
        }
        Panel(Context context,int widget,Canvas canvas,float w,float h,String key,int val){
            override=key;value=val;
            c=context;id=widget;g=canvas;
            int theme=get("theme",1);
            boolean light=theme==2||theme==0&&(c.getResources().getConfiguration().uiMode&48)==16;
            ink=light?0xff102540:0xfff5faff;muted=light?0xff526481:0xffaabdd4;
            text=get("text",100)/100f;icon=get("icon",100)/100f;bar=get("bar",3);
            p.setColor(light?0xfff6faff:0xff10263f);p.setAlpha(get("alpha",95)*255/100);
            float r=Math.min(get("radius",18),Math.min(w,h)*.27f);
            g.drawRoundRect(0,0,w,h,r,r,p);
            List<Integer> devices=Store.registered(c);
            int pin=get("pin",-1);
            if(devices.contains(pin))devices=Collections.singletonList(pin);
            else {
                int order=get("order",123456);
                devices.sort(Comparator.comparingInt(n->String.valueOf(order).indexOf(String.valueOf(n+1))));
            }
            boolean slim=w<116;
            int count=Math.min(devices.size(),Math.max(1,(int)(h/(slim?96:74))));
            if(count==0){label("＋",w/2,h/2,22,w,ink,Paint.Align.CENTER);return;}
            float row=h/count, pad=Math.min(14,w*.085f);
            for(int i=0;i<count;i++){
                int n=devices.get(i);
                float top=row*i;
                if(i>0){p.setColor(muted);p.setAlpha(90);g.drawRect(pad,top,w-pad,top+1,p);}
                boolean tiny=row<78&&slim;
                boolean vertical=slim||row>w*.85f;
                float head=Math.min(36,row*.24f),y=top+head*.63f;
                int accent=new int[]{0xff48aafa,0xffb392ff,0xff25b99d,0xffff9257,0xffe970a7,0xff70ba44}[n];
                if(Store.kind(c,n)==2&&CaseIcon.selected(c,n)!=0)CaseIcon.draw(c,n,CaseIcon.selected(c,n),g,pad+7,y,Math.min(9*icon,head*.43f),accent);
                else pic(Store.prefs(c).getInt("icon"+n,Store.kind(c,n)==1?2:1),pad+7,y,Math.min(9*icon,head*.43f),accent);
                long oldest=Long.MAX_VALUE;
                for(int j=0;j<3;j++){long t=Store.prefs(c).getLong(Store.key(n,j)+"time",0);if(t>0)oldest=Math.min(oldest,t);}
                String age=slim&&get("time",1)>0?Reading.age(System.currentTimeMillis()-oldest):"";
                float space=w-pad*2-17-(age.isEmpty()?0:20);
                if(get("names",1)>0&&space>20){
                    String name=Store.displayName(c,n);
                    p.setTextSize(Math.min(13*text,head*.58f));
                    if(p.measureText(name)>space)name=name.substring(0,p.breakText(name,true,Math.max(1,space-p.measureText("…")),null))+"…";
                    label(name,pad+17,y,p.getTextSize(),space,ink,Paint.Align.LEFT);
                }
                label(age,w-pad,y,10,20,muted,Paint.Align.RIGHT);
                int parts=Store.kind(c,n)==2?1:3;
                float height=(row-head)*.94f/(vertical?parts:1),width=(w-2*pad)/(vertical?1:parts);
                for(int j=0;j<parts;j++){
                    int part=new int[]{0,2,1}[j];
                    String k=Store.key(n,part);
                    long t=Store.prefs(c).getLong(k+"time",0);
                    int v=Store.prefs(c).getInt(k,-1);
                    float x=pad+(vertical?0:j*width),base=top+head+(vertical?j*height:0),len=width-(vertical||parts==1?0:4);
                    boolean gauge=bar>0&&!tiny&&height>17;
                    float mid=base+height*(gauge?.46f:.48f);
                    float font=Math.min(21*text,Math.min(height*(slim?.60f:.42f),len*.32f));
                    if(part==0&&parts==3)CaseIcon.draw(c,n,CaseIcon.selected(c,n),g,x+len*.13f,mid,Math.min(len*.14f,font*.62f*icon),ink);
                    else if(part!=0) label(Store.PARTS[part],x+len*.13f,mid,font*.78f,len*.23f,muted,Paint.Align.CENTER);
                    int color=v<0?muted:v<=20?0xfffa555f:v<=50?0xffffbc24:0xff43c977;
                    boolean old=t>0&&System.currentTimeMillis()-t>=86400000;
                    label(v<0?"—":v+"%",x+len,mid,font,len*(parts==1?1:.72f),old?muted:gauge?ink:color,Paint.Align.RIGHT);
                    if(gauge){
                        float line=base+height*.74f, thick=Math.min(bar,height*.17f);
                        p.setColor(muted);p.setAlpha(65);g.drawRoundRect(x,line,x+len,line+thick,3,3,p);
                        if(v>0){p.setColor(color);if(old)p.setAlpha(160);g.drawRoundRect(x,line,x+len*v/100,line+thick,3,3,p);}
                    }
                    if(!slim&&get("time",1)>0)label(t==0?"":Reading.age(System.currentTimeMillis()-t),x+len,base+height*.12f,Math.min(10,height*.22f),len*.5f,muted,Paint.Align.RIGHT);
                }
            }
        }
    }
}
