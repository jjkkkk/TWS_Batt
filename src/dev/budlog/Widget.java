package dev.budlog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.graphics.*;
import android.text.*;
import android.text.style.*;
import android.widget.RemoteViews;

public class Widget extends AppWidgetProvider {
    private static RemoteViews layout(Context c, int id) { return new RemoteViews(c.getPackageName(), id); }

    static RemoteViews render(Context c) {
        RemoteViews panel = layout(c, R.layout.widget);
        panel.removeAllViews(R.id.sections);
        SharedPreferences p = Store.prefs(c);
        int[] slots = {R.id.caseBar,R.id.rightBar,R.id.leftBar};
        for (int device=0; device<2; device++) {
            RemoteViews row = layout(c, R.layout.device);
            row.setTextViewText(R.id.name, Store.displayName(c,device));
            for (int i=0; i<3; i++) {
                RemoteViews bar = layout(c,R.layout.bar);
                String k = Store.key(device,i);
                int level = p.getInt(k,-1);
                String age = Reading.age(System.currentTimeMillis()-p.getLong(k+"time",0));
                SpannableStringBuilder label=new SpannableStringBuilder(Store.PARTS[i]+"  ");
                label.append(level<0 ? "—" : level+"%");
                if (level>=0 && !age.isEmpty()) {
                    int from=label.length();
                    label.append("  ").append(age);
                    label.setSpan(new RelativeSizeSpan(0.8f),from,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    label.setSpan(new ForegroundColorSpan(0xcaffffff),from,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                bar.setTextViewText(R.id.value,new SpannedString(label));
                bar.setImageViewBitmap(R.id.fill, meter(i==0 ? 540 : 264,level));
                row.addView(slots[i],bar);
            }
            panel.addView(R.id.sections,row);
        }
        PendingIntent open = PendingIntent.getActivity(c,0,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE);
        panel.setOnClickPendingIntent(R.id.panel,open);
        return panel;
    }

    private static Bitmap meter(int width, int value) {
        Bitmap bitmap = Bitmap.createBitmap(width,44,Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xff40536b);
        canvas.drawRoundRect(0,0,width,44,22,22,paint);
        if (value >= 0) {
            paint.setColor(Reading.color(value));
            canvas.clipRect(0,0,width*value/100f,44);
            canvas.drawRoundRect(0,0,width,44,22,22,paint);
        }
        return bitmap;
    }

    static void update(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c,Widget.class));
        if (ids.length > 0) m.updateAppWidget(ids,render(c));
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle options) {
        m.updateAppWidget(id,render(c));
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids,render(c));
    }
}
