package dev.budlog;

import java.io.DataInputStream;
import java.io.IOException;

/** All reading arrays use case, right, left order. -1 means absent. */
final class Reading {
    static final long HOUR = 3600000L;

    static String age(long elapsed) {
        return elapsed <= HOUR ? "<1h" : (elapsed / HOUR) + "h";
    }

    static int color(int level) {
        if (level <= 20) return 0xffab3b40;
        if (level <= 50) return 0xff997000;
        return 0xff25834a;
    }

    static int[] air(byte[] data) {
        if (data == null || data.length < 27 || data[0] != 7 || data[1] != 25 ||
            data[2] != 1 || data[3] != 0x13 || data[4] != 0x20) return null;
        int low = decile(data[6] & 15), high = decile((data[6] & 255) >> 4);
        boolean leftLow = (data[5] & 32) != 0;
        return new int[]{decile(data[7] & 15), leftLow ? high : low, leftLow ? low : high};
    }

    private static int decile(int nibble) { return nibble <= 10 ? 10 * nibble : -1; }

    static int[] buds(DataInputStream stream) throws IOException {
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
        return new int[]{valid(frame[7 + offset]), valid(frame[3 + offset]), valid(frame[2 + offset])};
    }

    private static int valid(byte value) { return (value & 255) <= 100 ? value & 255 : -1; }
}
