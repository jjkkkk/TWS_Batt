package dev.budlog;

import android.Manifest;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Home extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    private LinearLayout page;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable repaint = () -> render();
    private boolean allowed() {
        return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED &&
               checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED;
    }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private void requestAccess() {
        ArrayList<String> permissions = new ArrayList<>(Arrays.asList(Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN));
        if (Build.VERSION.SDK_INT>=33) permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(permissions.toArray(new String[0]),1);
    }
    private TextView label(String text, int size) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(size); t.setTextColor(Color.rgb(31,49,68));
        t.setPadding(0,dp(8),0,dp(6));
        page.addView(t); return t;
    }
    private Button button(String title,View.OnClickListener action) {
        Button b=new Button(this); b.setText(title); b.setAllCaps(false);
        page.addView(b); b.setOnClickListener(action); return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(state!=null){photoSlot=state.getInt("slot",-1);photoAddress=state.getString("target","");}
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xffeff3f6);
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(8),dp(18),dp(24));
        if (Build.VERSION.SDK_INT>=35) scroll.setOnApplyWindowInsetsListener((v,insets) -> {
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            scroll.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets;
        });
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);
        scroll.addView(page);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=new LinearLayout(this);root.addView(nav);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            root.setPadding(bars.left,bars.top,bars.right,bars.bottom);return WindowInsets.CONSUMED;
        });
        setContentView(root);
        widget=getIntent().getIntExtra("widget",0);tab=widget==0?0:1;
        for(int i=0;i<4;i++){
            int n=i;TextView t=new TextView(this);t.setText(titles[i]);t.setGravity(17);t.setTextSize(15);
            nav.addView(t,new LinearLayout.LayoutParams(0,dp(58),1));tabs[i]=t;
            t.setOnClickListener(v->{tab=n;render();scroll.scrollTo(0,0);});
        }
        if(!allowed()&&state==null)requestAccess();
    }
    int tab,widget,days=7;
    String[] titles={"홈","위젯","기록","설정"};
    TextView[] tabs=new TextView[4];
    SharedPreferences prefs(){return Store.prefs(this);}
    void widgets(){
        int[] ids=Widget.ids(this);
        button(widget==0?"기본 설정":"위젯 #"+widget,v->{
            String[] names=new String[ids.length+1];names[0]="기본 설정";
            for(int i=0;i<ids.length;i++)names[i+1]="위젯 #"+ids[i];
            choose("편집할 위젯",names,i->{widget=i==0?0:ids[i-1];render();});
        });
        android.util.SizeF size=Widget.size(this,widget,true);
        ImageView image=new ImageView(this);
        image.setImageBitmap(Widget.draw(this,widget,size));
        page.addView(image,new LinearLayout.LayoutParams(-1,dp(Math.min(280,(int)size.getHeight()))));
        List<Integer> list=Store.registered(this);
        int pin=option("pin",-1);
        button(list.contains(pin)?Store.displayName(this,pin)+" 한 대만":"높이에 맞춰 자동 표시",v->{
            String[] labels=new String[list.size()+1];labels[0]="자동";
            for(int i=0;i<list.size();i++)labels[i+1]=Store.displayName(this,list.get(i));
            choose("표시 기기",labels,i->set("pin",i==0?-1:list.get(i-1)));
        });
        button("표시 순서 변경",v->order(new ArrayList<>(list),""));
        toggle("기기 이름","names");toggle("경과 시간","time");
        String[] modes={"시스템","다크","라이트"};
        button("테마   ·   "+modes[option("theme",1)],v->choose("테마",modes,i->set("theme",i)));
        slider("배경 불투명도","alpha",0,100,95);
        slider("모서리","radius",0,32,18);
        slider("게이지 두께 · 0으로 숨기기","bar",0,6,3);
        slider("글자 크기","text",75,130,100);
        slider("아이콘 크기","icon",70,130,100);
        label("좁은 위젯의 시간은 가장 오래된 부품 기준입니다. 1시간 이하는 숨기고 하루 이상 지난 값은 흐리게 표시합니다.",13);
        button("홈 화면에 위젯 추가",v -> {
            AppWidgetManager m=AppWidgetManager.getInstance(this);
            if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this,Widget.class),null,null))
                Toast.makeText(this,"홈 화면을 길게 누른 뒤 위젯에서 배터리 히스토리를 선택하세요.",Toast.LENGTH_LONG).show();
        });
    }
    void settings(){
        label(Monitor.running?"자동 기록 중":prefs().getBoolean("enabled",false)?"자동 기록 중단됨 · 다시 켜 주세요":"자동 기록 꺼짐",16);
        label(allowed()?"주변 기기 허용됨":"주변 기기 권한 필요",16);
        button("주변 기기 및 알림 권한",v->requestAccess());
        if(prefs().getBoolean("enabled",false))button("자동 기록 끄기",v->{
            prefs().edit().putBoolean("enabled",false).apply();
            stopService(new Intent(this,Monitor.class));main.postDelayed(repaint,250);
        });
        button(Monitor.running?"지금 다시 측정":"자동 기록 켜기",v->start());
        label("기기별 알림 · 자동 기록 중 적용",17);
        for(int n:Store.registered(this)){
            label(Store.displayName(this,n),15);
            if(Store.kind(this,n)!=2)alert(n,"box","케이스 20% 이하");
            alert(n,"low","이어폰 10% 이하");
            int h=prefs().getInt("stale"+n,0);
            button("새 기록 없음 · "+(h==0?"끔":h+"시간"),v->choose("알림 기준",new String[]{"끔","6시간","12시간","24시간","48시간"},i->{
                prefs().edit().putInt("stale"+n,new int[]{0,6,12,24,48}[i]).apply();History.alerts(this,n);render();
            }));
        }
        button("진단 로그 저장",v -> {
            Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"bud-log-diagnostics.txt");
            startActivityForResult(save,2);
        });
    }
    void alert(int n,String key,String name){
        Switch sw=new Switch(this);sw.setText(name);sw.setChecked(prefs().getBoolean(key+n,false));
        sw.setOnCheckedChangeListener((v,on)->{prefs().edit().putBoolean(key+n,on).apply();History.alerts(this,n);});
        page.addView(sw,-1,dp(44));
    }
    void choose(String title,String[] items,java.util.function.IntConsumer fn){
        new AlertDialog.Builder(this).setTitle(title).setItems(items,(b,i)->fn.accept(i)).show();
    }
    int option(String k,int d){return Widget.opt(this,widget,k,d);}
    void set(String k,int v){prefs().edit().putInt("w"+widget+"/"+k,v).apply();Widget.update(this);render();}
    void order(List<Integer> ids,String prefix){
        if(ids.size()==0){
            for(int i=1;i<=6;i++)if(!prefix.contains(""+i))prefix+=i;
            set("order",Integer.parseInt(prefix));return;
        }
        String[] names=new String[ids.size()];
        for(int i=0;i<names.length;i++)names[i]=Store.displayName(this,ids.get(i));
        String selected=prefix;
        choose((prefix.length()+1)+"번째 기기",names,i->order(ids,selected+(ids.remove(i)+1)));
    }
    void toggle(String title,String key){
        Switch sw=new Switch(this);sw.setText(title);sw.setChecked(option(key,1)>0);
        sw.setOnCheckedChangeListener((v,on)->set(key,on?1:0));page.addView(sw,-1,dp(44));
    }
    void slider(String name,String key,int min,int max,int def){
        int current=option(key,def);
        Button btn=button(name+"   ·   "+current,null);
        btn.setOnClickListener(v->{
            LinearLayout box=new LinearLayout(this);box.setOrientation(1);
            ImageView preview=new ImageView(this);box.addView(preview,-1,dp(200));
            SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(current-min);box.addView(bar,-1,dp(58));
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(name+" "+current).setView(box)
                .setPositiveButton("저장",(b,i)->set(key,bar.getProgress()+min)).setNegativeButton("취소",null).show();
            android.util.SizeF size=Widget.size(this,widget,true);
            preview.setImageBitmap(Widget.draw(this,widget,size));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int progress,boolean user){
                    dialog.setTitle(name+" "+(progress+min));
                    preview.setImageBitmap(Widget.draw(Home.this,widget,size,key,progress+min));
                }
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
            });
        });
    }
    private int photoSlot=-1;
    private String photoAddress="";
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putInt("slot",photoSlot);out.putString("target",photoAddress);
    }
    private void saveCase(int n,int style,String data){
        SharedPreferences.Editor e=prefs().edit().putInt("caseStyle"+n,style);
        if(data!=null)e.putString("casePhoto"+n,data);
        e.apply();Widget.update(this);render();
    }
    private void casePicker(int n){
        String target=Store.address(this,n);
        LinearLayout list=new LinearLayout(this);list.setOrientation(1);
        ScrollView scroll=new ScrollView(this);scroll.addView(list);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("케이스 아이콘").setView(scroll)
            .setNegativeButton("닫기",null).create();
        boolean saved=prefs().contains("casePhoto"+n);
        for(int j=0;j<=CaseIcon.PHOTO;j++){
            final int style=j;
            if(j==CaseIcon.PHOTO&&!saved)break;
            String title=j==0?"자동 · "+CaseIcon.names[CaseIcon.resolve(this,n,0)].split(" · ")[0]:
                j==CaseIcon.PHOTO?"내 사진":CaseIcon.names[j];
            TextView row=labelWithCase(n,j,title+(CaseIcon.selected(this,n)==j?"   ✓":""));
            row.setPadding(dp(18),0,dp(10),0);
            row.setOnClickListener(v->{saveCase(n,style,null);dialog.dismiss();});
            list.addView(row,-1,dp(54));
        }
        Button pick=new Button(this);pick.setText(saved?"다른 사진 선택":"＋ 사진에서 선택");
        pick.setOnClickListener(v->{
            photoSlot=n;photoAddress=target;
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            try{startActivityForResult(intent,3);dialog.dismiss();}
            catch(ActivityNotFoundException e){Toast.makeText(this,"사진 선택기를 열 수 없어요.",1).show();}
        });
        list.addView(pick);
        if(saved){
            Button remove=new Button(this);remove.setText("저장한 사진 삭제");
            remove.setOnClickListener(v->{
                prefs().edit().remove("casePhoto"+n).apply();
                int style=CaseIcon.selected(this,n);
                saveCase(n,style==CaseIcon.PHOTO?0:style,null);dialog.dismiss();
            });list.addView(remove);
        }
        dialog.show();
    }
    private TextView labelWithCase(int n,int style,String text){
        TextView row=new TextView(this);row.setText(text);row.setTextSize(16);
        row.setTextColor(0xff203957);row.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.BitmapDrawable d=new android.graphics.drawable.BitmapDrawable(getResources(),CaseIcon.preview(this,n,style));
        d.setBounds(0,0,dp(32),dp(32));row.setCompoundDrawables(d,null,null,null);row.setCompoundDrawablePadding(dp(12));
        return row;
    }
    private void importCase(android.net.Uri uri,int n,String address){
        if(n<0||address.isEmpty())return;
        new Thread(()->{
            try{
                String data=CaseIcon.thumbnail(this,uri);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    ImageView image=new ImageView(this);image.setImageBitmap(CaseIcon.decode(data));
                    image.setAdjustViewBounds(true);image.setMaxHeight(dp(180));
                    new AlertDialog.Builder(this).setTitle("케이스 사진 미리보기").setView(image)
                        .setMessage("사진 전체를 축소해 저장합니다. 피사체가 크게 나온 사진이 잘 보여요.")
                        .setNegativeButton("취소",null).setPositiveButton("적용",(box,i)->{
                            if(address.equals(Store.address(this,n)))saveCase(n,CaseIcon.PHOTO,data);
                        }).show();
                });
            }catch(java.io.IOException|RuntimeException e){
                runOnUiThread(()->Toast.makeText(this,"사진을 읽을 수 없어요. 다른 사진을 선택하세요.",1).show());
            }
        },"case-thumbnail").start();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==3){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)importCase(data.getData(),photoSlot,photoAddress);
            return;
        }
        if (request!=2 || result!=RESULT_OK || data==null || data.getData()==null) return;
        try (java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) {
            if (out==null) throw new java.io.IOException();
            out.write(Diagnostics.report(this).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(this,"저장한 진단 로그를 대화에 첨부할 수 있어요.",1).show();
        } catch (java.io.IOException | SecurityException e) {
            Toast.makeText(this,"저장하지 못했어요. 다른 폴더를 선택해 주세요.",1).show();
        }
    }
    private BluetoothAdapter adapter() { return getSystemService(BluetoothManager.class).getAdapter(); }
    private void select(int id) {
        if (!allowed()) { requestAccess(); return; }
        if (adapter()==null || !adapter().isEnabled()) { Toast.makeText(this,"블루투스를 켜 주세요.",0).show(); return; }
        ArrayList<BluetoothDevice> devices=new ArrayList<>(adapter().getBondedDevices());
        devices.removeIf(d -> {
            int existing=Store.find(this,d.getAddress());
            return existing>=0 && existing!=id;
        });
        if (devices.isEmpty()) { Toast.makeText(this,"휴대전화 설정에서 이어폰을 먼저 페어링하세요.",1).show(); return; }
        String[] names=new String[devices.size()];
        for (int i=0;i<names.length;i++) {
            BluetoothDevice d=devices.get(i);
            names[i]=(d.getAlias()==null ? "이름 없음" : d.getAlias())+" · "+d.getAddress().substring(12);
        }
        new AlertDialog.Builder(this).setTitle("기기 선택").setItems(names,(dialog,index) -> {
            BluetoothDevice device=devices.get(index);
            String model=(device.getName()+" "+device.getAlias()).toLowerCase(Locale.ROOT);
            int guess=model.contains("airpods")||model.contains("에어팟")?1:model.contains("buds")||model.contains("버즈")?0:2;
            String[] types={"Galaxy Buds","AirPods","일반 · 전체 잔량"};
            types[guess]+="   ✓ 추천";
            choose("수신 방식",types,kind->{
            Store.select(this,id,device.getAddress());
            prefs().edit().putInt("kind"+id,kind).apply();Widget.update(this);
            if (Store.prefs(this).getBoolean("enabled",false)) start();
            render();});
        }).show();
    }
    private void rename(int id,String title) {
        Store.prefs(this).edit().putString("title"+id,title).apply();
        Widget.update(this);
    }
    private void start() {
        if (!allowed()) { requestAccess(); return; }
        if (adapter()==null || !adapter().isEnabled()) { Toast.makeText(this,"블루투스를 켜 주세요.",0).show(); return; }
        if (Store.registered(this).isEmpty()) {
            Toast.makeText(this,"먼저 이어폰을 지정하세요.",0).show(); return;
        }
        startForegroundService(new Intent(this,Monitor.class).setAction(Monitor.REFRESH));
        Store.prefs(this).edit().putBoolean("enabled",true).apply(); main.postDelayed(repaint,350);
    }
    String stamp(long t){return t==0?"—":android.text.format.DateFormat.format("MM/dd HH:mm",t).toString();}
    void edit(int n){
        choose(Store.displayName(this,n),new String[]{"표시 이름","기기 아이콘","케이스 아이콘 및 사진","기기 및 기록 삭제"},i->{
            if(i==0){
                EditText field=new EditText(this);field.setSingleLine(true);field.setHint("비우면 블루투스 이름 사용");field.setText(prefs().getString("title"+n,""));
                new AlertDialog.Builder(this).setTitle("표시 이름").setView(field).setPositiveButton("저장",(d,j)->rename(n,field.getText().toString().trim())).show();
            }else if(i==1)choose("아이콘",Store.ICONS,j->{prefs().edit().putInt("icon"+n,j).apply();Widget.update(this);});
            else if(i==2)casePicker(n);
            else new AlertDialog.Builder(this).setTitle("기기와 기록을 삭제할까요?").setNegativeButton("취소",null)
                .setPositiveButton("삭제",(d,j)->{
                    Store.select(this,n,"");
                    if(Monitor.running){
                        if(Store.registered(this).isEmpty()){prefs().edit().putBoolean("enabled",false).apply();stopService(new Intent(this,Monitor.class));}
                        else start();
                    }
                }).show();
        });
    }
    private void render(){
        page.removeAllViews();
        for(int i=0;i<4;i++)tabs[i].setTextColor(tab==i?0xff006dcc:0xff667689);
        label(tab==0?"배터리 히스토리":titles[tab],26).setTypeface(null,1);
        if(tab==1){widgets();return;}
        if(tab==3){settings();return;}
        if(tab==2)button("최근 "+days+"일   ▾",v->choose("조회 기간",new String[]{"7일","30일"},i->{days=i==0?7:30;render();}));
        else button(Monitor.running?"자동 기록 중   ·   다시 측정":"자동 기록 켜기",v->start());
        for(int n:Store.registered(this)){
            LinearLayout parent=page;page=new LinearLayout(this);page.setOrientation(1);
            page.setPadding(dp(16),dp(10),dp(16),dp(12));
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setColor(Color.WHITE);bg.setCornerRadius(dp(20));page.setBackground(bg);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);parent.addView(page,lp);
            TextView title=labelWithCase(n,CaseIcon.selected(this,n),Store.displayName(this,n));
            title.setTextSize(20);title.setTypeface(null,1);title.setOnClickListener(v->casePicker(n));
            page.addView(title,-1,dp(52));
            boolean total=Store.kind(this,n)==2;
            if(tab==2){
                label(total?"전체":"케이스 · 보라     L · 파랑     R · 초록",13);
                History graph=new History(this,n,days);page.addView(graph,-1,dp(160));
                if(graph.points.length()==0)label("새로 수신한 값부터 그래프에 표시됩니다.",13);
                int l=prefs().getInt(n+".2",-1),r=prefs().getInt(n+".1",-1);
                if(!total&&l>=0&&r>=0)label("마지막 좌우 차이   "+Math.abs(l-r)+"%p",15);
                label("연결   "+stamp(prefs().getLong("up"+n,0))+"     해제   "+stamp(prefs().getLong("down"+n,0)),13);
            }else{
                label((Monitor.online.contains(n)?"연결됨":"저장 기록")+"  ·  "+prefs().getString("note"+n,"수신 대기"),13);
                for(int j:new int[]{0,2,1}){
                    String k=Store.key(n,j);int value=prefs().getInt(k,-1);
                    label((total?"전체":Store.PARTS[j])+"     "+(value<0?"—":value+"%")+"      "+stamp(prefs().getLong(k+"time",0)),16);
                    ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Reading.color(value)));bar.setProgress(Math.max(0,value));page.addView(bar,-1,dp(8));
                    if(total)break;
                }
                button("기기 편집",v->edit(n));
            }
            page=parent;
        }
        if(tab==0)button("＋ 이어폰 추가",v->{
            for(int n=0;n<6;n++)if(Store.address(this,n).isEmpty()){select(n);return;}
            Toast.makeText(this,"최대 6대까지 등록할 수 있어요.",0).show();
        });
        else if(Store.registered(this).isEmpty())label("홈에서 기기를 추가하세요.",15);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (!allowed()) Toast.makeText(this,"주변 기기 권한이 있어야 배터리를 읽을 수 있어요.",1).show();
        render();
    }
    @Override protected void onResume() { super.onResume(); Store.prefs(this).registerOnSharedPreferenceChangeListener(this); render(); }
    @Override protected void onPause() { Store.prefs(this).unregisterOnSharedPreferenceChangeListener(this); main.removeCallbacks(repaint); super.onPause(); }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key) {
        if(tab==0||tab==2){main.removeCallbacks(repaint); main.postDelayed(repaint,120);}
    }
}
