package dev.budlog;

import java.io.DataInputStream;
import java.io.IOException;

/** All reading arrays use case, right, left order. -1 means absent. */
final class Reading {
    static final long HOUR = 3600000L;

    static String caseAge(long now,long lastCase,boolean enabled) {
        return enabled && lastCase>0 ? age(now-lastCase) : "";
    }

    static String age(long elapsed) {
        if (elapsed>=24*HOUR) return elapsed/(24*HOUR)+"d";
        return elapsed <= HOUR ? "" : (elapsed / HOUR) + "h";
    }

    static int color(int level) {
        if (level <= 20) return 0xffec3947;
        if (level <= 50) return 0xffe5a311;
        return 0xff28b95e;
    }

    static int[] direct(byte[] frame,int size) {
        if (size<7 || size>frame.length || frame[0]!=4 || frame[1]!=0 ||
            frame[2]!=4 || frame[3]!=0 || frame[4]!=4 || frame[5]!=0) return null;
        int count=frame[6]&255;
        if (7+count*5>size) return null;
        int[] levels={-1,-1,-1};
        boolean any=false;
        for (int i=0;i<count;i++) {
            int offset=7+i*5;
            int level=frame[offset+2]&255;
            if (level>100 || frame[offset+3]==4) continue;
            switch (frame[offset]) {
                case 8: levels[0]=level; break;
                case 2: levels[1]=level; break;
                case 4: levels[2]=level; break;
                default: continue;
            }
            any=true;
        }
        return any ? levels : null;
    }

    static int[] air(byte[] data) {
        if (data == null) return null;
        for (int type=0; type+2<=data.length; ) {
            int length = data[type+1] & 255;
            int start = type+2;
            if (length > data.length-start) return null;
            if (data[type]==7 && length==25 && data[start]==1 &&
                data[start+1]==0x13 && data[start+2]==0x20) {
                int low = decile(data[start+4] & 15);
                int high = decile((data[start+4] & 255) >> 4);
                boolean leftLow = (data[start+3] & 32) != 0;
                return new int[]{decile(data[start+5] & 15), leftLow ? high : low, leftLow ? low : high};
            }
            type = start+length;
        }
        return null;
    }

    private static int decile(int nibble) { return nibble <= 10 ? 10 * nibble : -1; }

    static final class BudsStatus {
        final int[] levels;
        final int placement;
        final int type;
        BudsStatus(int[] levels,int placement,int type) {
            this.levels=levels; this.placement=placement; this.type=type;
        }
        String summary() {
            return "type="+type+" Case/R/L="+java.util.Arrays.toString(levels)+
                " placement(R/L)="+(placement&15)+"/"+(placement>>4);
        }
    }

    static BudsStatus buds(DataInputStream stream) throws IOException {
        while (stream.readUnsignedByte() != 0xfd) { /* Find next frame. */ }
        int low = stream.readUnsignedByte(), high = stream.readUnsignedByte();
        int size = low | ((high & 3) << 8);
        if (size < 3) return null;
        byte[] frame = new byte[size];
        stream.readFully(frame);
        if (stream.readUnsignedByte() != 0xdd || (high & 32) != 0) return null;
        int crc = 0;
        for (int i = 0; i < size - 2; i++) {
            crc ^= (frame[i] & 255) << 8;
            for (int bit = 0; bit < 8; bit++)
                crc = ((crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1) & 0xffff;
        }
        if (crc != ((frame[size - 2] & 255) | ((frame[size - 1] & 255) << 8))) return null;
        int offset;
        if (frame[0] == 0x60) offset = 0;
        else if (frame[0] == 0x61) offset = 1;
        else return null;
        if (size < 10 + offset) return null;
        int placement=frame[6+offset] & 255;
        int right=valid(frame[3+offset]), left=valid(frame[2+offset]);
        // A disconnected side may use zero as a placeholder.
        if ((placement&15)==0 && right==0) right=-1;
        if ((placement>>4)==0 && left==0) left=-1;
        int box=valid(frame[7+offset]);
        if(box==0 && (placement&15)!=3 && (placement>>4)!=3) box=-1;
        return new BudsStatus(new int[]{box,right,left},placement,frame[0]);
    }

    private static int valid(byte value) { return (value & 255) <= 100 ? value & 255 : -1; }
}
