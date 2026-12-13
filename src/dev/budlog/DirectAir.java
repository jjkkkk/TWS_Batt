package dev.budlog;

import android.bluetooth.*;
import android.os.*;
import java.io.*;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

/** One AAP session per connected, user-selected AirPods pair. */
final class DirectAir {
    private final Monitor owner;
    private final Monitor.Session session;
    private final Handler main = new Handler(Looper.getMainLooper());
    private BluetoothSocket current;
    private String selected="";
    private boolean received;

    DirectAir(Monitor owner,Monitor.Session session) { this.owner=owner;this.session=session; }

    void close() {
        BluetoothSocket old=current;
        current=null;
        received=false;
        if (old!=null) try { old.close(); } catch (IOException ignored) {}
    }

    void connect(BluetoothAdapter adapter, BluetoothDevice device) {
        if (Build.VERSION.SDK_INT<37) return;
        String address=device.getAddress();
        if (current!=null && selected.equals(address)) return;
        close();
        selected=address;
        BluetoothSocket channel;
        try {
            // Android 17 classic L2CAP, authenticated and encrypted, Apple accessory service.
            ParcelUuid uuid=ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a");
            channel=(BluetoothSocket)HiddenApiBypass.newInstance(BluetoothSocket.class,
                    adapter,device,3,true,true,0x1001,uuid);
        } catch (Exception | LinkageError error) {
            Diagnostics.add(owner,"AAP 소켓 생성 실패 "+error.getClass().getSimpleName());
            return;
        }
        current=channel;
        Diagnostics.add(owner,"AAP 연결 시도");
        main.postDelayed(() -> {
            if (current==channel && !received) {
                Diagnostics.add(owner,"AAP 잔량 응답 시간 초과");
                close();session.retry();
            }
        },15000);
        new Thread(() -> listen(channel,address),"air-battery").start();
    }

    private void listen(BluetoothSocket channel,String address) {
        String stage="연결";
        try (BluetoothSocket socket=channel) {
            socket.connect();
            stage="상태 구독";
            OutputStream out=socket.getOutputStream();
            out.write(new byte[]{0,0,4,0,1,0,2,0,0,0,0,0,0,0,0,0});
            out.write(new byte[]{4,0,4,0,77,0,(byte)215,0,0,0,0,0,0,0});
            out.write(new byte[]{4,0,4,0,15,0,-1,-1,-1,-1});
            out.flush();
            stage="수신";
            InputStream in=socket.getInputStream();
            byte[] frame=new byte[Math.max(1024,socket.getMaxReceivePacketSize())];
            while (true) {
                int size=in.read(frame);
                if (size<0) throw new EOFException();
                int[] levels=Reading.direct(frame,size);
                if (levels==null) continue;
                main.post(() -> {
                    if (current!=channel || !Store.address(owner,session.id).equals(address)) return;
                    received=true;

                    session.directReading(address,levels);
                });
            }
        } catch (IOException | RuntimeException error) {
            String reason="AAP "+stage+" 종료 "+error.getClass().getSimpleName();
            main.post(() -> {
                if (current==channel) { Diagnostics.add(owner,reason); close();session.retry(); }
            });
        }
    }
}
