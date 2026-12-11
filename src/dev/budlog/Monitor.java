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
    private BluetoothProfile audio, leAudio;
    private Runnable finishAir;
    private volatile BluetoothSocket socket;
    private int budsRun, airRun;
    private ScanCallback scan;
    private BluetoothLeScanner scanner;
    private boolean closed;

    private void note(int id, String message) {
        Store.prefs(this).edit().putString("note"+id,message).apply();
    }
    private final BroadcastReceiver links = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d == null) return;
            int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE,-1);
            for (int i=0; i<2; i++) {
                if (!Store.address(c,i).equals(d.getAddress())) continue;
                if (state == BluetoothProfile.STATE_CONNECTED) schedule();
                if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    if (i == 0) stopBuds();
                    else if (finishAir != null) finishAir.run();
                    note(i,"연결 해제 · 마지막 수신값 보관");
                }
            }
        }
    };
    private final BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
        public void onServiceConnected(int profile,BluetoothProfile proxy) {
            if (closed) { adapter.closeProfileProxy(profile,proxy); return; }
            if (profile == BluetoothProfile.A2DP) audio = proxy; else leAudio = proxy;
            schedule();
        }
        public void onServiceDisconnected(int profile) { if (profile == BluetoothProfile.A2DP) audio = null; else leAudio = null; }
    };
    private final Runnable refresh = () -> {
        if (audio == null && leAudio == null) return;
        try {
            List<BluetoothDevice> devices = new ArrayList<>();
            if (audio != null) devices.addAll(audio.getConnectedDevices());
            if (leAudio != null) devices.addAll(leAudio.getConnectedDevices());
            for (int id=0; id<2; id++) {
                String address = Store.address(this,id);
                if (address.isEmpty()) continue;
                BluetoothDevice selected = null;
                for (BluetoothDevice d : devices) if (address.equals(d.getAddress())) selected = d;
                if (selected == null) { note(id,"이어폰 연결 대기"); continue; }
                if (id == 0) readBuds(selected); else readAir(selected);
            }
        } catch (SecurityException e) { stopSelf(); }
    };
    private void schedule() { main.removeCallbacks(refresh); main.postDelayed(refresh,700); }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("monitor","이어폰 연결 감지",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this,0,new Intent(this,Home.class),PendingIntent.FLAG_IMMUTABLE);
        startForeground(1,new Notification.Builder(this,"monitor").setSmallIcon(R.drawable.icon)
            .setContentTitle("버즈 로그").setContentText("이어폰 연결 시 배터리 기록").setContentIntent(open).setOngoing(true).build());
        adapter = getSystemService(BluetoothManager.class).getAdapter();
        IntentFilter filter = new IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) filter.addAction(BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(links,filter,Context.RECEIVER_EXPORTED);
        else registerReceiver(links,filter);
        if (adapter != null) {
            try { adapter.getProfileProxy(this,listener,BluetoothProfile.A2DP);
                  if (Build.VERSION.SDK_INT >= 33) adapter.getProfileProxy(this,listener,BluetoothProfile.LE_AUDIO); }
            catch (SecurityException e) { stopSelf(); }
        }
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent != null && REFRESH.equals(intent.getAction())) { stopAir(); stopBuds(); }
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
        final int run = ++budsRun;
        final BluetoothSocket channel;
        try {
            channel = device.createRfcommSocketToServiceRecord(UUID.fromString("2e73a4ad-332d-41fc-90e2-16bef06523f2"));
        } catch (IOException | SecurityException e) { note(0,"버즈 상태 채널을 열 수 없어요"); return; }
        socket = channel;
        note(0,"버즈 상태 패킷 대기");
        final boolean[] received = {false}; // Only accessed on main thread.
        main.postDelayed(() -> {
            if (run != budsRun) return;
            stopBuds();
            if (!received[0]) note(0,"수신 없음 · 케이스를 열고 다시 측정하세요");
        },20000);
        new Thread(() -> {
            try (BluetoothSocket s = channel) {
                s.connect();
                DataInputStream input = new DataInputStream(s.getInputStream());
                while (true) {
                    int[] levels = Reading.buds(input);
                    if (levels == null) continue;
                    main.post(() -> {
                        if (run != budsRun) return;
                        received[0] = true;
                        Store.record(this,0,address,levels,null);
                    });
                }
            } catch (IOException | SecurityException e) {
                main.post(() -> {
                    if (run != budsRun) return;
                    stopBuds();
                    if (!received[0]) note(0,"상태 채널 수신 실패 · 다시 측정하세요");
                });
            }
        },"buds-status").start();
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
        final int run = ++airRun;
        Map<String,Sample> nearby = new HashMap<>();
        final Sample exact = new Sample();
        final boolean[] matched = {false};
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { note(1,"블루투스를 켜고 다시 측정하세요"); return; }
        note(1,"15초간 수신 중 · 에어팟 케이스를 폰 옆에서 여세요");
        scan = new ScanCallback() {
            @Override public void onScanResult(int type, ScanResult result) {
                if (airRun != run || result.getScanRecord()==null) return;
                int[] values = Reading.air(result.getScanRecord().getManufacturerSpecificData(0x004c));
                if (values == null) return;
                String source = result.getDevice().getAddress();
                boolean known = address.equals(source);
                if (!known && result.getRssi() < -60) return;
                Sample latest = known ? exact : nearby.computeIfAbsent(source,k -> new Sample());
                latest.merge(values);
                if (known) matched[0]=true;
            }
            @Override public void onScanFailed(int code) {
                if (airRun != run) return;
                stopAir(); note(1,"BLE 검색 오류 "+code+" · 잠시 후 다시 측정하세요");
            }
        };
        ScanFilter f = new ScanFilter.Builder().setManufacturerData(0x4c,new byte[]{7,25,1,0x13,0x20}).build();
        try {
            scanner.startScan(Collections.singletonList(f),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scan);
        } catch (RuntimeException e) { stopAir(); note(1,"BLE 검색을 시작할 수 없어요"); return; }
        finishAir = () -> {
            if (run != airRun) return;
            stopAir();
            if (!Store.address(this,1).equals(address)) return;
            Sample chosen = matched[0] ? exact : (nearby.size()==1 ? nearby.values().iterator().next() : null);
            if (chosen != null) Store.record(this,1,address,chosen.levels,chosen.seen);
            else note(1,nearby.isEmpty() ? "신호 없음 · 케이스를 가까이 열고 다시 측정하세요" : "여러 에어팟 감지 · 내 케이스만 가까이 두세요");
        };
        main.postDelayed(finishAir,15000);
    }
    @Override public void onDestroy() {
        closed=true;
        main.removeCallbacksAndMessages(null);
        stopAir(); stopBuds();
        unregisterReceiver(links);
        if (audio != null) adapter.closeProfileProxy(BluetoothProfile.A2DP,audio);
        if (leAudio != null && Build.VERSION.SDK_INT >= 33) adapter.closeProfileProxy(BluetoothProfile.LE_AUDIO,leAudio);
        super.onDestroy();
    }
}
