package dev.budlog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.graphics.*;
import android.text.*;
import android.text.style.*;
import android.widget.RemoteViews;
import android.util.TypedValue;
import android.view.View;
import android.os.Bundle;

public class Widget extends AppWidgetProvider {
    private static RemoteViews layout(Context c, int id) { return new RemoteViews(c.getPackageName(), id); }

    static int previewHeight(Context c) {
        return Math.max(120,Store.registered(c).size()*94+24);
    }

    static RemoteViews render(Context c) {
        return render(c,320,previewHeight(c),-1);
    }

    private static RemoteViews render(Context c,int width,int height,int widgetId) {
        SharedPreferences p=Store.prefs(c);
        java.util.List<Integer> devices=Store.registered(c);
        int pin=p.getInt("pin"+widgetId,p.getInt("pin0",-1));
        if (widgetId>=0 && devices.contains(pin)) devices=java.util.Collections.singletonList(pin);
        if (devices.isEmpty()) devices.add(0);
        boolean narrow=width<116;
        boolean compact=width<210 || height<160;
        boolean names=(widgetId<0 || p.getBoolean("names",true)) && height>=62;
        int padding=narrow ? 5 : width<150 ? 6 : 10;
        int vertical=height<110 ? 3 : height<160 ? 6 : 10;
        int gap=height<135 ? 1 : 3;
        int separation=height<135 ? 4 : 8;
        int title=names ? (compact ? 15 : 18) : 0;
        int remaining=height-2*vertical;
        int count=0, lines=0;
        for (int device:devices) {
            int rows=device>=2 ? 1 : narrow ? 3 : 2;
            int cost=title+rows*14+(rows-1)*gap+(count==0 ? 0 : separation);
            if (count>0 && cost>remaining) break;
            remaining-=cost;
            count++;
            lines+=rows;
        }
        int barHeight=Math.max(10,Math.min(compact ? 28 : 31,14+remaining/lines));
        float density=c.getResources().getDisplayMetrics().density;
        int inset=Math.round(density*padding);
        RemoteViews panel = layout(c, R.layout.widget);
        int top=Math.round(vertical*density);
        panel.setViewPadding(R.id.panel,inset,top,inset,top);
        panel.removeAllViews(R.id.sections);

        int[] slots = {R.id.caseBar,R.id.rightBar,R.id.leftBar};
        for (int index=0; index<count; index++) {
            int device=devices.get(index);
            int icon=p.getInt("icon"+device,device>=2 ? 1 : 0);
            RemoteViews row = layout(c, R.layout.device);
            row.setViewVisibility(R.id.name,names ? View.VISIBLE : View.GONE);
            row.setViewVisibility(R.id.pair,device>=2 || narrow ? View.GONE : View.VISIBLE);
            int topGap=index==0 ? 0 : separation;
            row.setViewLayoutMargin(names ? R.id.name : R.id.caseBar,RemoteViews.MARGIN_TOP,topGap,TypedValue.COMPLEX_UNIT_DIP);
            row.setViewLayoutHeight(R.id.caseBar,device<2 && narrow ? 3*barHeight+2*gap : barHeight,TypedValue.COMPLEX_UNIT_DIP);
            row.setViewLayoutHeight(R.id.pair,barHeight,TypedValue.COMPLEX_UNIT_DIP);
            row.setViewLayoutMargin(R.id.pair,RemoteViews.MARGIN_TOP,gap,TypedValue.COMPLEX_UNIT_DIP);

            row.setTextViewTextSize(R.id.name,TypedValue.COMPLEX_UNIT_DIP,compact ? 10 : 12);
            row.setTextViewText(R.id.name, Store.displayName(c,device));
            for (int part=0; part<(device>=2 ? 1 : 3); part++) {
                int i=part==0 ? 0 : 3-part;
                RemoteViews bar = layout(c,R.layout.bar);
                bar.setViewLayoutHeight(R.id.barRoot,barHeight,TypedValue.COMPLEX_UNIT_DIP);
                if (narrow && i!=0) bar.setViewLayoutMargin(R.id.barRoot,RemoteViews.MARGIN_TOP,gap,TypedValue.COMPLEX_UNIT_DIP);
                String k = Store.key(device,i);
                int level = p.getInt(k,-1);
                String age = Reading.age(System.currentTimeMillis()-p.getLong(k+"time",0));
                int horizontal=Math.round(density);
                boolean drawable=i==0 && icon<Store.DRAWABLES.length;
                bar.setViewVisibility(R.id.caseIcon,drawable ? View.VISIBLE : View.GONE);
                bar.setViewVisibility(R.id.side,drawable ? View.GONE : View.VISIBLE);
                if (drawable) {
                    bar.setViewLayoutWidth(R.id.caseIcon,width<70 ? 10 : 15,TypedValue.COMPLEX_UNIT_DIP);
                    bar.setImageViewResource(R.id.caseIcon,Store.DRAWABLES[icon]);
                    bar.setContentDescription(R.id.caseIcon,device>=2 ? "전체 잔량" : "케이스");
                }
                bar.setTextViewText(R.id.side,i==0 ? Store.ICONS[icon] : Store.PARTS[i]);
                bar.setTextViewTextSize(R.id.side,TypedValue.COMPLEX_UNIT_DIP,compact ? 9 : 11);
                bar.setViewPadding(R.id.side,horizontal,0,0,0);
                bar.setViewPadding(R.id.value,Math.round(2*density),0,horizontal,0);
                bar.setViewLayoutMargin(R.id.caseIcon,RemoteViews.MARGIN_LEFT,0,TypedValue.COMPLEX_UNIT_DIP);
                SpannableStringBuilder label=new SpannableStringBuilder();
                label.append(level<0 ? "—" : level+"%");
                if (level>=0 && !age.isEmpty() && (!narrow || width>=70)) {
                    int from=label.length();
                    label.append(width<150 ? " " : "   ").append(age);
                    label.setSpan(new RelativeSizeSpan(0.73f),from,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    label.setSpan(new ForegroundColorSpan(0xff94abc2),from,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                bar.setTextViewText(R.id.value,new SpannedString(label));
                int thickness=barHeight<19 ? 2 : compact ? 4 : 5;
                bar.setViewLayoutHeight(R.id.fill,thickness,TypedValue.COMPLEX_UNIT_DIP);
                int trackWidth=narrow || i==0 ? width-2*padding : (width-2*padding-8)/2;
                bar.setImageViewBitmap(R.id.fill,meter(trackWidth,thickness,level));
                row.addView(narrow ? R.id.caseBar : slots[i],bar);
            }
            panel.addView(R.id.sections,row);
        }
        PendingIntent open = PendingIntent.getActivity(c,widgetId,new Intent(c,Home.class).putExtra("widget",widgetId),PendingIntent.FLAG_IMMUTABLE);
        panel.setOnClickPendingIntent(R.id.panel,open);
        return panel;
    }

    private static Bitmap meter(int width,int height,int value) {
        int pixels=Math.max(44,Math.min(800,Math.round(10f*width/height)));
        Bitmap bitmap=Bitmap.createBitmap(pixels,10,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xff374c63);
        canvas.drawRoundRect(0,0,pixels,10,5,5,paint);
        if (value>0) {
            float end=pixels*value/100f;
            int start=value<=20 ? 0xffff7565 : value<=50 ? 0xffffd348 : 0xff79ca46;
            paint.setShader(new LinearGradient(0,0,end,0,start,Reading.color(value),Shader.TileMode.CLAMP));
            canvas.clipRect(0,0,end,10);
            canvas.drawRoundRect(0,0,Math.max(10,end),10,5,5,paint);
        }
        return bitmap;
    }

    static void update(Context c) {
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        for (int id:manager.getAppWidgetIds(new ComponentName(c,Widget.class)))
            draw(c,manager,id,manager.getAppWidgetOptions(id));
    }

    private static void draw(Context c,AppWidgetManager manager,int id,Bundle options) {
        java.util.ArrayList<android.util.SizeF> sizes=options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
        if (sizes!=null && !sizes.isEmpty() && sizes.size()<=16) {
            java.util.Map<android.util.SizeF,RemoteViews> variants=new java.util.HashMap<>();
            for (android.util.SizeF size:sizes)
                variants.put(size,render(c,(int)size.getWidth(),(int)size.getHeight(),id));
            manager.updateAppWidget(id,new RemoteViews(variants));
            return;
        }
        int width=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,240);
        int height=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,168);
        manager.updateAppWidget(id,render(c,width,height,id));
    }

    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options) {
        draw(c,m,id,options);
    }
    @Override public void onDeleted(Context c,int[] ids) {
        SharedPreferences.Editor edit=Store.prefs(c).edit();
        for (int id:ids) edit.remove("pin"+id);
        edit.apply();
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) {
        for (int id:ids) draw(c,m,id,m.getAppWidgetOptions(id));
    }
}
