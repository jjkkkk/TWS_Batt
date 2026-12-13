package dev.budlog;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import java.io.*;

final class CaseIcon {
    static final String[] names={"자동","버즈4 · 플랫형","버즈3 · 투명 덮개형","버즈2 / 라이브 · 스퀘어형",
        "버즈 / 플러스 · 캡슐형","에어팟 1 / 2 · 세로형","에어팟 3 · 가로형","에어팟 4 · 컴팩트형",
        "에어팟 프로 · 와이드형","기본 케이스","내 사진","버즈4 오픈형","에어팟 3세대"};
    static final int PHOTO=10, BUDS4=11, AIR3=12, LEGACY=13;
    static String title(int style){
        return style>=LEGACY?Store.ICONS[style-LEGACY]:names[style];
    }
    static int selected(Context c,int n){
        android.content.SharedPreferences prefs=Store.prefs(c);
        int old=prefs.getInt("icon"+n,-1);
        return prefs.getInt("caseStyle"+n,old>0&&old<Store.ICONS.length?LEGACY+old:0);
    }
    static int resolve(Context c,int n,int style){
        if(style!=0)return style;
        String s=Store.prefs(c).getString("cachedName"+n,"").toLowerCase(java.util.Locale.ROOT).replace(" ","");
        if(Store.kind(c,n)==0){
            if(s.contains("3"))return 2;
            if(s.contains("2")||s.contains("live")||s.contains("라이브")||s.contains("fe"))return 3;
            if(s.contains("+")||s.contains("plus"))return 4;
            return BUDS4;
        }
        if(Store.kind(c,n)==1){
            if(s.contains("pro")||s.contains("프로"))return 8;
            if(s.contains("4"))return 7;
            if(s.contains("1")||s.contains("2"))return 5;
            return AIR3;
        }
        return 9;
    }
    static String thumbnail(Context c,Uri uri)throws IOException{
        Bitmap image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(decoder,info,src)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            float k=Math.min(1f,192f/Math.max(w,h));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetSize(Math.max(1,Math.round(w*k)),Math.max(1,Math.round(h*k)));
        });
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        if(!image.compress(Bitmap.CompressFormat.PNG,100,bytes))throw new IOException();
        return Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
    }
    static Bitmap decode(String data){
        byte[] bytes=Base64.decode(data,Base64.DEFAULT);
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length);
    }
    static Bitmap preview(Context c,int n,int style){
        Bitmap b=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);
        draw(c,n,style,new Canvas(b),64,64,62,0xff203957);
        return b;
    }
    static void draw(Context c,int n,int style,Canvas g,float x,float y,float r,int color){
        int type=resolve(c,n,style);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        if(type>=BUDS4){
            int old=type-LEGACY;
            if(old>=4){
                p.setColor(color);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(r*1.6f);
                g.drawText(Store.ICONS[old],x,y-(p.ascent()+p.descent())/2,p);
                return;
            }
            int resource=type==BUDS4?R.drawable.buds4_open:type==AIR3?R.drawable.airpods3_open:Store.DRAWABLES[old];
            android.graphics.drawable.Drawable drawable=c.getDrawable(resource).mutate();
            drawable.setTint(color);
            drawable.setBounds(Math.round(x-r),Math.round(y-r),Math.round(x+r),Math.round(y+r));
            drawable.draw(g);
            return;
        }
        if(type==PHOTO){
            Bitmap b=decode(Store.prefs(c).getString("casePhoto"+n,""));
            if(b!=null){
                float scale=r/Math.max(b.getWidth(),b.getHeight());
                float w=b.getWidth()*scale,h=b.getHeight()*scale;
                RectF dst=new RectF(x-w,y-h,x+w,y+h);
                Path mask=new Path();mask.addRoundRect(dst,r*.38f,r*.38f,Path.Direction.CW);
                g.save();g.clipPath(mask);g.drawBitmap(b,null,dst,p);g.restore();return;
            }
            type=9;
        }
        g.save();g.translate(x,y);g.scale(r/12,r/12);
        p.setColor(color);p.setStrokeCap(Paint.Cap.ROUND);
        float w=type==5?8:type==3||type==7?10:11.5f;
        float h=new float[]{0,6,10,10,5.5f,11.5f,9,10,8,9}[type];
        float radius=type==1?3:type==4?6:type==3?7:5;
        float seam=type==2?0:type<=4?-1:-h*.32f;
        g.save();g.clipRect(-12,-12,12,seam-1);
        if(type==2||type==1){
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);
            g.drawRoundRect(-w+1,-h+1,w-1,h-1,radius,radius,p);
            p.setStyle(Paint.Style.FILL);
            for(int side:new int[]{-1,1})g.drawCircle(side*4,-h*.5f, type==1?1.6f:2.6f,p);
        }else g.drawRoundRect(-w,-h,w,h,radius,radius,p);
        g.restore();
        g.save();g.clipRect(-12,seam+1,12,12);
        Path body=new Path();body.setFillType(Path.FillType.EVEN_ODD);
        body.addRoundRect(-w,-h,w,h,radius,radius,Path.Direction.CW);
        float led=(seam+h+1)/2;
        if(type<=4)body.addRoundRect(-2.6f,led-1,2.6f,led+1,1,1,Path.Direction.CW);
        else body.addCircle(0,led,1.4f,Path.Direction.CW);
        g.drawPath(body,p);g.restore();g.restore();
    }
}
