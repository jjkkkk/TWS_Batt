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

    static RemoteViews render(Context c) {
        return render(c,320,212);
    }

    private static RemoteViews render(Context c,int width,int height) {
        boolean compact=width<210 || height<160;
        int padding=width<150 ? 5 : compact ? 10 : 13;
        int vertical=height<135 ? 6 : compact ? 10 : 13;
        int gap=height<135 ? 2 : 4;
        int separation=height<135 ? 4 : 10;
        float density=c.getResources().getDisplayMetrics().density;
        int inset=Math.round(density*padding);
        int available=height-2*vertical-2*(compact ? 16 : 19)-2*gap-separation;
        int barHeight=Math.max(12,Math.min(compact ? 27 : 31,available/4));
        RemoteViews panel = layout(c, R.layout.widget);
        int top=Math.round(vertical*density);
        panel.setViewPadding(R.id.panel,inset,top,inset,top);
        panel.removeAllViews(R.id.sections);
        SharedPreferences p = Store.prefs(c);
        int[] slots = {R.id.caseBar,R.id.rightBar,R.id.leftBar};
        for (int device=0; device<2; device++) {
            RemoteViews row = layout(c, R.layout.device);
            row.setViewLayoutHeight(R.id.caseBar,barHeight,TypedValue.COMPLEX_UNIT_DIP);
            row.setViewLayoutHeight(R.id.pair,barHeight,TypedValue.COMPLEX_UNIT_DIP);
            row.setViewLayoutMargin(R.id.pair,RemoteViews.MARGIN_TOP,gap,TypedValue.COMPLEX_UNIT_DIP);
            if (device==1) row.setViewLayoutMargin(R.id.name,RemoteViews.MARGIN_TOP,separation,TypedValue.COMPLEX_UNIT_DIP);
            row.setTextViewTextSize(R.id.name,TypedValue.COMPLEX_UNIT_DIP,compact ? 10 : 12);
            row.setTextViewText(R.id.name, Store.displayName(c,device));
            for (int i=0; i<3; i++) {
                RemoteViews bar = layout(c,R.layout.bar);
                String k = Store.key(device,i);
                int level = p.getInt(k,-1);
                String age = Reading.age(System.currentTimeMillis()-p.getLong(k+"time",0));
                int horizontal=Math.round(density);
                bar.setViewVisibility(R.id.caseIcon,i==0 ? View.VISIBLE : View.GONE);
                bar.setViewVisibility(R.id.side,i==0 ? View.GONE : View.VISIBLE);
                bar.setTextViewText(R.id.side,Store.PARTS[i]);
                bar.setTextViewTextSize(R.id.side,TypedValue.COMPLEX_UNIT_DIP,compact ? 9 : 11);
                bar.setViewPadding(R.id.side,horizontal,0,0,0);
                bar.setViewPadding(R.id.value,Math.round(2*density),0,horizontal,0);
                bar.setViewLayoutMargin(R.id.caseIcon,RemoteViews.MARGIN_LEFT,0,TypedValue.COMPLEX_UNIT_DIP);
                SpannableStringBuilder label=new SpannableStringBuilder();
                label.append(level<0 ? "—" : level+"%");
                if (level>=0 && !age.isEmpty()) {
                    int from=label.length();
                    label.append(width<150 ? " " : "   ").append(age);
                    label.setSpan(new RelativeSizeSpan(0.73f),from,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    label.setSpan(new ForegroundColorSpan(0xff94abc2),from,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                bar.setTextViewText(R.id.value,new SpannedString(label));
                int thickness=barHeight<17 ? 2 : compact ? 4 : 5;
                bar.setViewLayoutHeight(R.id.fill,thickness,TypedValue.COMPLEX_UNIT_DIP);
                int trackWidth=i==0 ? width-2*padding : (width-2*padding-8)/2;
                bar.setImageViewBitmap(R.id.fill,meter(trackWidth,thickness,level));
                row.addView(slots[i],bar);
            }
            panel.addView(R.id.sections,row);
        }
        PendingIntent open = PendingIntent.getActivity(c,0,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE);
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
                variants.put(size,render(c,(int)size.getWidth(),(int)size.getHeight()));
            manager.updateAppWidget(id,new RemoteViews(variants));
            return;
        }
        int width=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,240);
        int height=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,168);
        manager.updateAppWidget(id,render(c,width,height));
    }

    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options) {
        draw(c,m,id,options);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) {
        for (int id:ids) draw(c,m,id,m.getAppWidgetOptions(id));
    }
}
