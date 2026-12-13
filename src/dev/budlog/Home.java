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
    private LinearLayout page, preview;
    private TextView status;
    private final Button[] deviceButtons = new Button[Store.NAMES.length];
    private Button measure,stop;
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
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xffeff3f6);
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(8),dp(18),dp(24));
        if (Build.VERSION.SDK_INT>=35) scroll.setOnApplyWindowInsetsListener((v,insets) -> {
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            scroll.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets;
        });
        scroll.addView(page); setContentView(scroll);
        label("배터리 히스토리",26);
        preview=new LinearLayout(this); page.addView(preview);
        label("연결 기기",15);
        for (int i=0;i<deviceButtons.length;i++) {
            final int id=i;
            deviceButtons[i]=button("",v -> select(id));
            deviceButtons[i].setOnLongClickListener(v -> {
                new AlertDialog.Builder(this).setTitle("기기와 기록을 삭제할까요?")
                    .setMessage(Store.displayName(this,id)).setNegativeButton("취소",null)
                    .setPositiveButton("삭제",(box,which) -> Store.select(this,id,"")).show();
                return true;
            });
        }
        button("＋ 이어폰 추가 · 전체 잔량",v -> {
            for (int i=2;i<deviceButtons.length;i++) {
                if (Store.address(this,i).isEmpty()) { select(i); return; }
            }
            Toast.makeText(this,"최대 6대까지 등록할 수 있어요.",0).show();
        });
        int widgetId=getIntent().getIntExtra("widget",0);
        button(widgetId==0 ? "위젯 기본 표시 기기" : "이 위젯의 표시 기기",v -> {
            List<Integer> ids=Store.registered(this);
            List<String> choices=new ArrayList<>();
            choices.add("높이에 맞춰 자동 표시");
            for (int id:ids) choices.add(Store.displayName(this,id)+" 한 대만");
            new AlertDialog.Builder(this).setTitle("표시 기기").setItems(choices.toArray(new String[0]),(dialog,index) -> {
                int selected=index==0 ? -1 : ids.get(index-1);
                SharedPreferences.Editor editor=Store.prefs(this).edit().putInt("pin"+widgetId,selected);
                editor.apply();
                Widget.update(this);
            }).show();
        });
        Switch namesToggle=new Switch(this);
        namesToggle.setText("위젯에 이어폰 이름 표시");
        namesToggle.setPadding(dp(10),dp(12),dp(10),dp(12));
        namesToggle.setChecked(Store.prefs(this).getBoolean("names",true));
        namesToggle.setOnCheckedChangeListener((view,checked) -> {
            Store.prefs(this).edit().putBoolean("names",checked).apply();
            Widget.update(this);
        });
        page.addView(namesToggle);
        button("이어폰 아이콘",v -> {
            List<Integer> ids=Store.registered(this);
            String[] labels=new String[ids.size()];
            for (int i=0;i<labels.length;i++) labels[i]=Store.displayName(this,ids.get(i));
            if (ids.isEmpty()) { Toast.makeText(this,"먼저 이어폰을 지정하세요.",0).show(); return; }
            new AlertDialog.Builder(this).setTitle("기기 선택").setItems(labels,(dialog,index) -> {
                int id=ids.get(index);
                new AlertDialog.Builder(this).setTitle(labels[index]).setItems(Store.ICONS,(box,icon) -> {
                    Store.prefs(this).edit().putInt("icon"+id,icon).apply();
                    Widget.update(this);
                }).show();
            }).show();
        });
        button("표시 이름 설정",v -> {
            String[] names=new String[deviceButtons.length];
            for (int i=0;i<names.length;i++) names[i]=Store.displayName(this,i);
            new AlertDialog.Builder(this).setTitle("이름을 바꿀 기기").setItems(names,(dialog,id) -> {
                if (Store.address(this,id).isEmpty()) { select(id); return; }
                EditText input=new EditText(this);
                input.setSingleLine(true);
                input.setHint("블루투스 이름 자동 사용");
                input.setText(Store.prefs(this).getString("title"+id,""));
                input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
                new AlertDialog.Builder(this).setTitle(names[id]).setView(input)
                    .setPositiveButton("저장",(box,which) -> rename(id,input.getText().toString().trim()))
                    .setNeutralButton("자동",(box,which) -> rename(id,""))
                    .setNegativeButton("취소",null).show();
            }).show();
        });
        measure=button("자동 기록 켜기",v -> start());
        stop=button("자동 기록 끄기",v -> {
            Store.prefs(this).edit().putBoolean("enabled",false).apply();
            stopService(new Intent(this,Monitor.class)); render();
        });
        button("홈 화면에 위젯 추가",v -> {
            AppWidgetManager m=AppWidgetManager.getInstance(this);
            if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this,Widget.class),null,null))
                Toast.makeText(this,"홈 화면을 길게 누른 뒤 위젯에서 배터리 히스토리를 선택하세요.",Toast.LENGTH_LONG).show();
        });
        status=label("",14);
        button("진단 로그 저장",v -> {
            Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"bud-log-diagnostics.txt");
            startActivityForResult(save,2);
        });
        if (!allowed() && state==null) requestAccess();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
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
        new AlertDialog.Builder(this).setTitle(Store.NAMES[id]+" 선택").setItems(names,(dialog,index) -> {
            Store.select(this,id,devices.get(index).getAddress());
            if (Store.prefs(this).getBoolean("enabled",false)) start();
            render();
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
        Store.prefs(this).edit().putBoolean("enabled",true).apply(); render();
    }
    private void render() {
        preview.removeAllViews();
        preview.addView(Widget.render(this).apply(this,preview),new LinearLayout.LayoutParams(-1,dp(Widget.previewHeight(this))));
        StringBuilder notes=new StringBuilder();
        for (int i=0;i<deviceButtons.length;i++) {
            String address=Store.address(this,i);
            deviceButtons[i].setVisibility(i>=2 && address.isEmpty() ? View.GONE : View.VISIBLE);
            if (i>=2 && address.isEmpty()) continue;
            String name="지정하기";
            if (!address.isEmpty() && allowed() && adapter()!=null) {
                String alias=adapter().getRemoteDevice(address).getAlias();
                name=alias==null ? address.substring(12) : alias;
            }
            deviceButtons[i].setText(Store.NAMES[i]+"   ·   "+name);
            notes.append(Store.displayName(this,i)).append("   ").append(Store.prefs(this).getString("note"+i,"수신 기록 없음")).append("\n");
        }
        status.setText(notes.toString().trim());
        boolean active=Store.prefs(this).getBoolean("enabled",false);
        measure.setText(active ? "지금 다시 측정" : "자동 기록 켜기"); stop.setEnabled(active);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (!allowed()) Toast.makeText(this,"주변 기기 권한이 있어야 배터리를 읽을 수 있어요.",1).show();
        render();
    }
    @Override protected void onResume() { super.onResume(); Store.prefs(this).registerOnSharedPreferenceChangeListener(this); render(); }
    @Override protected void onPause() { Store.prefs(this).unregisterOnSharedPreferenceChangeListener(this); main.removeCallbacks(repaint); super.onPause(); }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key) {
        main.removeCallbacks(repaint); main.post(repaint);
    }
}
