package dev.budlog;

import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;

public class Monitor extends Service {
    static final String REFRESH = "dev.budlog.REFRESH";
    private final Handler main = new Handler(Looper.getMainLooper());
    private BluetoothAdapter adapter;
    private final Map<Integer,BluetoothProfile> profiles = new HashMap<>();
    private String budsLink = "";
    private String budsAddress = "";
    private String scanAddress = "";
    private int budsRetries;
    private long lastAirStart = -60000;
    private final DirectAir direct=new DirectAir(this);
    private boolean airConnected;
    private final boolean[] precise=new boolean[3];

    void directReading(String address,int[] levels) {
        for (int i=0;i<3;i++) if (levels[i]>=0) precise[i]=true;
        Store.record(this,1,address,levels,null);
    }

    private String profileSummary="";
    private String lastBudsFrame="";
    private final Runnable retryBuds = () -> checkProfiles();
    private Runnable finishAir;
    private volatile BluetoothSocket socket;
    private int budsRun, airRun;
    private ScanCallback scan;
    private BluetoothLeScanner scanner;
    private boolean closed;

    private void note(int id, String message) {
        if (!message.equals(Store.prefs(this).getString("note"+id,""))) {
            Diagnostics.add(this,Store.NAMES[id]+" "+message);
            Store.prefs(this).edit().putString("note"+id,message).apply();
        }
    }
    private final BroadcastReceiver links = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d == null) return;
            String address = d.getAddress();
            int id = Store.find(c,address);
            if (id < 0) return;
            String action = intent.getAction();
            if ("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED".equals(action)) {
                int percent=intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1);
                if (id>=2) Store.record(c,id,address,new int[]{percent,-1,-1},null);
                if (percent>=0 && percent<=100)
                    Diagnostics.add(c,Store.NAMES[id]+" Android 전체 잔량="+percent+"% (좌우 구분 없음)");
                return;
            }
            if (id>=2) { schedule(); return; }
            boolean aclUp = BluetoothDevice.ACTION_ACL_CONNECTED.equals(action);
            boolean aclDown = BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action);
            int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE,-1);
            Diagnostics.add(c,Store.NAMES[id]+" "+action+" state="+state);
            if (aclUp || state == BluetoothProfile.STATE_CONNECTED) {
                if (id==0) {
                    if (aclUp) budsLink=address;
                    budsRetries=0;
                    readBuds(d);
                } else {
                    if (state==BluetoothProfile.STATE_CONNECTED) airConnected=true;
                    beginAir(address,false);
                }
            }
            if (aclDown && id==0) budsLink="";
            // One profile can disconnect while another is still connected.
            schedule();
        }
    };
    private final BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
        public void onServiceConnected(int profile,BluetoothProfile proxy) {
            if (closed) { adapter.closeProfileProxy(profile,proxy); return; }
            profiles.put(profile,proxy);
            schedule();
        }
        public void onServiceDisconnected(int profile) { profiles.remove(profile); schedule(); }
    };
    private final Runnable refresh = () -> checkProfiles();

    private void checkProfiles() {
        if (closed || adapter==null || profiles.isEmpty()) return;
        String buds=Store.address(this,0), air=Store.address(this,1);
        boolean budsOnline=false, airOnline=false;
        try {
            Set<String> sampled=new HashSet<>();
            for (BluetoothProfile profile : profiles.values()) {
                for (BluetoothDevice d : profile.getConnectedDevices()) {
                    int extra=Store.find(this,d.getAddress());
                    if (extra>=2 && sampled.add(d.getAddress())) {
                        try {
                            int level=(Integer)BluetoothDevice.class.getMethod("getBatteryLevel").invoke(d);
                            Store.record(this,extra,d.getAddress(),new int[]{level,-1,-1},null);
                        } catch (ReflectiveOperationException | RuntimeException ignored) {
                            note(extra,"블루투스 잔량 알림 대기");
                        }
                    }
                    if (buds.equals(d.getAddress())) budsOnline=true;
                    if (air.equals(d.getAddress())) airOnline=true;
                }
            }
            String summary="프로필 조회 "+profiles.keySet()+" · 버즈="+budsOnline+" 에어팟="+airOnline;
            if (!summary.equals(profileSummary)) { Diagnostics.add(this,summary); profileSummary=summary; }
            if (!buds.isEmpty() && (budsOnline || buds.equals(budsLink))) {
                if (budsRetries <= 2 && !main.hasCallbacks(retryBuds)) readBuds(adapter.getRemoteDevice(buds));
            } else if (!budsAddress.isEmpty()) {
                // Keep a live status channel until the actual socket closes.
                if (socket==null) note(0,"연결 해제 · 마지막 수신값 보관");
            }
            if (airOnline && !airConnected) beginAir(air,false);
            if (airOnline) direct.connect(adapter,adapter.getRemoteDevice(air));
            else if (airConnected) direct.close();
            airConnected=airOnline;
        } catch (SecurityException e) {
            Diagnostics.add(this,"프로필 조회 권한 없음"); stopSelf();
        }
    }

    private void schedule() { main.removeCallbacks(refresh); main.postDelayed(refresh,500); }
    private void beginAir(String address,boolean manual) {
        if (address.isEmpty() || adapter==null) return;
        if (scan!=null && !address.equals(scanAddress)) stopAir();
        if (scan!=null) return;
        long now=SystemClock.elapsedRealtime();
        if (!manual && now-lastAirStart<5000) return;
        lastAirStart=now;
        Diagnostics.add(this,manual ? "AirPods 수동 BLE 검색 (오디오 연결 불필요)" : "AirPods 연결 감지 BLE 검색");
        readAir(adapter.getRemoteDevice(address));
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("monitor","이어폰 연결 감지",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this,0,new Intent(this,Home.class),PendingIntent.FLAG_IMMUTABLE);
        startForeground(1,new Notification.Builder(this,"monitor").setSmallIcon(R.drawable.icon)
            .setContentTitle("배터리 히스토리").setContentText("이어폰 연결 시 배터리 기록").setContentIntent(open).setOngoing(true).build());
        adapter = getSystemService(BluetoothManager.class).getAdapter();
        IntentFilter filter = new IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) filter.addAction(BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(links,filter,Context.RECEIVER_EXPORTED);
        else registerReceiver(links,filter);
        if (adapter != null) {
            try { adapter.getProfileProxy(this,listener,BluetoothProfile.A2DP);
                  adapter.getProfileProxy(this,listener,BluetoothProfile.HEADSET);
                  if (Build.VERSION.SDK_INT >= 33) adapter.getProfileProxy(this,listener,BluetoothProfile.LE_AUDIO); }
            catch (SecurityException e) { stopSelf(); }
        }
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent != null && REFRESH.equals(intent.getAction())) {
            main.removeCallbacks(retryBuds);
            budsRetries=0;
            String buds=Store.address(this,0);
            if (!budsAddress.equals(buds)) budsLink="";
            stopBuds();
            if (!buds.isEmpty() && adapter!=null) readBuds(adapter.getRemoteDevice(buds));
            String air=Store.address(this,1);
            if (!air.equals(scanAddress)) { direct.close(); stopAir(); airConnected=false; }
            beginAir(air,true);
            Diagnostics.add(this,"측정 요청 · 오디오 프로필 "+profiles.size()+"개 준비됨");
        }
        schedule();
        return START_STICKY;
    }
    @Override public IBinder onBind(Intent i) { return null; }

    private void stopBuds() {
        budsRun++;
        BluetoothSocket current = socket;
        socket = null;
        if (current != null) try { current.close(); } catch (IOException ignored) { }
    }
    private void readBuds(BluetoothDevice device) {
        if (socket != null) return;
        final String address = device.getAddress();
        budsAddress=address;
        final int run = ++budsRun;
        final BluetoothSocket channel;
        try {
            channel = device.createRfcommSocketToServiceRecord(UUID.fromString("2e73a4ad-332d-41fc-90e2-16bef06523f2"));
        } catch (IOException | SecurityException e) { note(0,"버즈 상태 채널을 열 수 없어요"); return; }
        socket = channel;
        note(0,"버즈 상태 패킷 대기");
        final boolean[] received = {false}; // Only accessed on main thread.
        main.postDelayed(() -> {
            if (run != budsRun || received[0]) return;
            stopBuds();
            note(0,"상태 패킷 대기 시간 초과");
            retryAfterClose(address,"첫 패킷 시간 초과");
        },20000);
        new Thread(() -> {
            try (BluetoothSocket s = channel) {
                s.connect();
                DataInputStream input = new DataInputStream(s.getInputStream());
                while (true) {
                    Reading.BudsStatus packet = Reading.buds(input);
                    if (packet == null) continue;
                    main.post(() -> {
                        if (run != budsRun) return;
                        if (!received[0]) Diagnostics.add(this,"버즈 첫 상태 패킷 수신 · 연결 유지");
                        received[0] = true;
                        budsRetries=0;
                        String summary=packet.summary();
                        if (!summary.equals(lastBudsFrame)) { Diagnostics.add(this,"버즈 "+summary); lastBudsFrame=summary; }
                        Store.record(this,0,address,packet.levels,null);
                    });
                }
            } catch (IOException | SecurityException e) {
                main.post(() -> {
                    if (run != budsRun) return;
                    stopBuds();
                    note(0,received[0] ? "상태 채널 종료 · 마지막 수신값 보관" : "상태 채널 수신 실패");
                    retryAfterClose(address,e.getClass().getSimpleName());
                });
            }
        },"buds-status").start();
    }

    private void retryAfterClose(String address,String reason) {
        Diagnostics.add(this,"버즈 상태 채널 종료 · "+reason);
        if (closed || !Store.address(this,0).equals(address)) return;
        main.removeCallbacks(retryBuds);
        if (++budsRetries<=2) main.postDelayed(retryBuds,2000L*budsRetries);
    }

    private void stopAir() {
        airRun++;
        if (finishAir != null) main.removeCallbacks(finishAir);
        finishAir = null;
        if (scan != null && scanner != null) {
            try { scanner.stopScan(scan); } catch (RuntimeException ignored) { }
        }
        scan = null;
    }
    private static final class Sample {
        final int[] levels = {-1,-1,-1};
        final long[] seen = new long[3];
        void merge(int[] values) {
            long now = System.currentTimeMillis();
            for (int i=0; i<3; i++) {
                if (values[i]<0) continue;
                levels[i]=values[i];
                seen[i]=now;
            }
        }
    }
    private void readAir(BluetoothDevice device) {
        if (scan != null) return;
        final String address = device.getAddress();
        scanAddress=address;
        Arrays.fill(precise,false);
        final int run = ++airRun;
        final int[] counts = new int[3]; // Apple reports, Gen3 frames, weak Gen3 frames.
        final int[] strongest = {-127};
        Map<String,Sample> nearby = new HashMap<>();
        final Sample exact = new Sample();
        final boolean[] matched = {false};
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { note(1,"블루투스를 켜고 다시 측정하세요"); return; }
        note(1,"15초간 수신 중 · 에어팟 케이스를 폰 옆에서 여세요");
        scan = new ScanCallback() {
            @Override public void onScanResult(int type, ScanResult result) {
                if (airRun != run || result.getScanRecord()==null) return;
                counts[0]++;
                int[] values = Reading.air(result.getScanRecord().getManufacturerSpecificData(0x004c));
                if (values == null) return;
                counts[1]++;
                strongest[0]=Math.max(strongest[0],result.getRssi());
                String source = result.getDevice().getAddress();
                boolean known = address.equals(source);
                if (!known && result.getRssi() < -65) { counts[2]++; return; }
                Sample latest = known ? exact : nearby.computeIfAbsent(source,k -> new Sample());
                latest.merge(values);
                if (known) matched[0]=true;
            }
            @Override public void onScanFailed(int code) {
                if (airRun != run) return;
                Diagnostics.add(Monitor.this,"BLE 검색 실패 code="+code);
                stopAir(); note(1,"BLE 검색 오류 "+code+" · 잠시 후 다시 측정하세요");
            }
        };
        ScanFilter f = new ScanFilter.Builder().setManufacturerData(0x4c,new byte[0]).build();
        try {
            scanner.startScan(Collections.singletonList(f),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scan);
        } catch (RuntimeException e) { stopAir(); note(1,"BLE 검색을 시작할 수 없어요"); return; }
        finishAir = () -> {
            if (run != airRun) return;
            stopAir();
            if (!Store.address(this,1).equals(address)) return;
            Sample chosen = matched[0] ? exact : (nearby.size()==1 ? nearby.values().iterator().next() : null);
            Diagnostics.add(this,"BLE 종료 Apple="+counts[0]+" Gen3="+counts[1]+" weak="+counts[2]+
                " maxRSSI="+(counts[1]==0 ? "—" : strongest[0])+" exact="+matched[0]+" nearby="+nearby.size());
            if (precise[0] || precise[1] || precise[2]) {
                if (chosen!=null && matched[0]) {
                    for (int i=0;i<3;i++) if (precise[i]) chosen.levels[i]=-1;
                    Store.record(this,1,address,chosen.levels,chosen.seen);
                }
                note(1,"에어팟 직접 수신 · AAP");
                return;
            }
            if (chosen != null && (chosen.levels[0]>=0 || chosen.levels[1]>=0 || chosen.levels[2]>=0))
                Store.record(this,1,address,chosen.levels,chosen.seen);
            else if (chosen!=null) note(1,"에어팟 신호 수신 · 배터리 값 없음");
            else note(1,nearby.isEmpty() ? "신호 없음 · 케이스를 가까이 열고 다시 측정하세요" : "여러 에어팟 감지 · 내 케이스만 가까이 두세요");
        };
        main.postDelayed(finishAir,15000);
    }
    @Override public void onDestroy() {
        closed=true;
        main.removeCallbacksAndMessages(null);
        direct.close(); stopAir(); stopBuds();
        unregisterReceiver(links);
        for (Map.Entry<Integer,BluetoothProfile> entry : profiles.entrySet())
            adapter.closeProfileProxy(entry.getKey(),entry.getValue());
        super.onDestroy();
    }
}
