package dev.budlog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.graphics.*;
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
            row.setTextViewText(R.id.name, Store.NAMES[device]);
            for (int i=0; i<3; i++) {
                RemoteViews bar = layout(c,R.layout.bar);
                String k = Store.key(device,i);
                int level = p.getInt(k,-1);
                String age = Reading.age(System.currentTimeMillis()-p.getLong(k+"time",0));
                String value = level < 0 ? "—" : level+"%  ·  "+age;
                bar.setTextViewText(R.id.value,Store.PARTS[i]+"   "+value);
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
        paint.setColor(0xff40546a);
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
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids,render(c));
    }
}
