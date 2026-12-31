package com.github.thiagokokada.meowprinter.print;

import java.io.ByteArrayOutputStream;
import java.util.Locale;

/** Fixed CP-01 profile: 15 x 30 mm precut stock. No inferred motor commands. */
public final class Cplm10Protocol {
    public static final int WIDTH = 96, HEIGHT = 240, ROW_BYTES = 12;
    public static final int TRAILING_ZERO_BYTES = 161;
    private Cplm10Protocol() {}

    public static int crc8(byte[] data) {
        int crc = 0;
        for (byte b : data) {
            crc ^= b & 255;
            for (int i = 0; i < 8; i++)
                crc = ((crc << 1) ^ ((crc & 128) != 0 ? 7 : 0)) & 255;
        }
        return crc;
    }

    public static byte[] frame(int opcode, int... values) {
        byte[] data = new byte[values.length];
        for (int i = 0; i < values.length; i++) data[i] = (byte) values[i];
        return frameData(opcode, data);
    }

    private static byte[] frameData(int opcode, byte[] data) {
        byte[] out = new byte[data.length + 8];
        out[0] = 0x51; out[1] = 0x78; out[2] = (byte) opcode;
        out[4] = (byte) data.length; out[5] = (byte) (data.length >>> 8);
        System.arraycopy(data, 0, out, 6, data.length);
        out[out.length - 2] = (byte) crc8(data);
        out[out.length - 1] = (byte) 0xff;
        return out;
    }

    public static byte[] versionQuery() { return frame(0xa8, 0); }
    public static byte[] statusQuery() { return frame(0xa3, 0); }

    /** Exact application frames in the CP-01 job, before transport padding. */
    public static byte[] jobFrames(byte[][] rows) {
        if (rows.length != HEIGHT) throw new IllegalArgumentException("Expected 240 rows");
        ByteArrayOutputStream out = new ByteArrayOutputStream(4886);
        append(out, frame(0xa4, 0x33));
        append(out, frame(0xac, 0x64, 0));
        append(out, frame(0xa6, 0x10, 2));
        append(out, frame(0xaf, 0xf0, 0x0a));
        append(out, frame(0xbe, 3));
        append(out, frame(0xbd, 10));
        for (int y = 0; y < HEIGHT; y++) {
            if (y == 200) append(out, frame(0xbd, 10));
            if (rows[y].length != ROW_BYTES) throw new IllegalArgumentException("Expected 12 bytes per row");
            append(out, frameData(0xa2, rows[y]));
        }
        append(out, frame(0xa1, 0xf4, 1, 0x11));
        append(out, statusQuery());
        return out.toByteArray();
    }

    /** All 5 observed jobs also had exactly 161 zero bytes after their final A3. */
    public static byte[] wireJob(byte[][] rows) {
        byte[] frames = jobFrames(rows);
        return java.util.Arrays.copyOf(frames, frames.length + TRAILING_ZERO_BYTES);
    }

    private static void append(ByteArrayOutputStream out, byte[] data) {
        out.write(data, 0, data.length);
    }

    /** User's captured Test 1 bitmap; preserves its exact orientation. */
    public static byte[][] referenceRows() {
        byte[][] rows = new byte[HEIGHT][ROW_BYTES];
        int[] indices = {24,25,26,27,28,29,30,31,33,34,35,36,37,38,41,42,43,44,45,47,48,49,50,57,58,59};
        int[] first = {0,0,0,0,0xf0,0,0,0,0xe0,0xb0,0x90,0x90,0x90,0xa0,0x30,0x10,0x90,0x90,0xf0,0,0,0xf0,0x10,0,0,0xf0};
        int[] second = {0x20,0x20,0x20,0x20,0x3f,0x20,0x20,0x20,3,4,9,9,5,7,7,9,8,0x0c,6,8,8,0x3f,8,0x10,0x20,0x3f};
        for (int i = 0; i < indices.length; i++) {
            rows[indices[i]][9] = (byte) first[i];
            rows[indices[i]][10] = (byte) second[i];
        }
        return rows;
    }

    /** Asymmetric fiducials; raster coordinates, not assumed physical orientation. */
    public static byte[][] orientationRows() {
        byte[][] rows = new byte[HEIGHT][ROW_BYTES];
        for (int x = 5; x < 91; x++) { pixel(rows,x,8); pixel(rows,x,HEIGHT-9); }
        for (int y = 8; y <= HEIGHT-9; y++) { pixel(rows,5,y); pixel(rows,90,y); }
        // Four distinguishable corners: 1, 2, 3 and 4 square markers.
        for (int i = 0; i < 1; i++) square(rows,12+i*8,16);
        for (int i = 0; i < 2; i++) square(rows,64+i*8,16);
        for (int i = 0; i < 3; i++) square(rows,12+i*8,216);
        for (int i = 0; i < 4; i++) square(rows,56+i*8,216);
        // Arrow points toward raster row zero.
        for (int y=65; y<170; y++) for (int x=46; x<=49; x++) pixel(rows,x,y);
        for (int y=0;y<23;y++) for(int x=47-y;x<=48+y;x++) pixel(rows,x,43+y);
        return rows;
    }

    private static void square(byte[][] rows,int x,int y) {
        for(int dy=0;dy<5;dy++) for(int dx=0;dx<5;dx++) pixel(rows,x+dx,y+dy);
    }
    private static void pixel(byte[][] rows,int x,int y) {
        rows[y][x/8] |= (byte)(1 << (x%8));
    }

    public static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) {
            if (text.length() != 0) text.append(' ');
            text.append(String.format(Locale.US, "%02X", b & 255));
        }
        return text.toString();
    }
}
