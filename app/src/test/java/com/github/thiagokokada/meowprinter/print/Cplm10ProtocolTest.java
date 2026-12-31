package com.github.thiagokokada.meowprinter.print;

import org.junit.Test;
import java.security.MessageDigest;
import java.util.Arrays;
import static org.junit.Assert.*;

public class Cplm10ProtocolTest {
    @Test public void exactCapturedReference() throws Exception {
        byte[][] rows = Cplm10Protocol.referenceRows();
        byte[] frames = Cplm10Protocol.jobFrames(rows);
        assertEquals(4886, frames.length);
        assertEquals("f1f1f9907891e15c044a62f5e7298ab5aeeb970ad3bab06d9b447ee0caeb2889",
                Cplm10Protocol.hex(MessageDigest.getInstance("SHA-256").digest(frames))
                        .replace(" ", "").toLowerCase(java.util.Locale.US));
        byte[] wire = Cplm10Protocol.wireJob(rows);
        assertEquals(5047, wire.length);
        assertArrayEquals(frames, Arrays.copyOf(wire, frames.length));
        assertArrayEquals(new byte[161], Arrays.copyOfRange(wire, frames.length, wire.length));
    }

    @Test public void frameOrderAndCrc() {
        byte[] data = Cplm10Protocol.jobFrames(Cplm10Protocol.referenceRows());
        int at = 0, rows = 0, bd = 0, frames = 0;
        while (at < data.length) {
            assertEquals(0x51, data[at] & 255);
            assertEquals(0x78, data[at+1] & 255);
            int op = data[at+2] & 255, length = (data[at+4] & 255) | ((data[at+5] & 255)<<8);
            byte[] payload = Arrays.copyOfRange(data,at+6,at+6+length);
            assertEquals(Cplm10Protocol.crc8(payload),data[at+6+length]&255);
            assertEquals(255,data[at+7+length]&255);
            if(op==0xa2) { assertEquals(12,length); rows++; }
            if(op==0xbd) { assertEquals(bd==0?0:200,rows); bd++; }
            if(op==0xa1) { assertEquals(240,rows); assertArrayEquals(new byte[]{(byte)0xf4,1,0x11},payload); }
            at += 8+length; frames++;
        }
        assertEquals(240,rows); assertEquals(2,bd); assertEquals(249,frames);
    }

    @Test public void orientationHasDifferentRasterButIdenticalLength() {
        byte[] reference = Cplm10Protocol.wireJob(Cplm10Protocol.referenceRows());
        byte[] orientation = Cplm10Protocol.wireJob(Cplm10Protocol.orientationRows());
        assertEquals(reference.length,orientation.length);
        assertFalse(Arrays.equals(reference,orientation));
    }
}
