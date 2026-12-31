package com.github.thiagokokada.meowprinter.print;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.Test;
import static org.junit.Assert.*;

public class Cplm10QrLabelTest {
    @Test public void sampleQrDecodesFromActualRaster() throws Exception {
        Cplm10LabelRaster label=Cplm10QrLabel.render("HTD-000123","HTD-000123","$149.99");
        assertEquals(3,label.moduleDots);
        assertEquals("HTD-000123",decode(label));
        assertEquals(5047,Cplm10Protocol.wireJob(label.rows()).length);
        assertQuietZone(label);
    }

    @Test public void payloadCaseAndVisibleIdAreIndependent() throws Exception {
        String payload="Inventory:abC-000123";
        Cplm10LabelRaster label=Cplm10QrLabel.render(payload,"ITEM-123","BAT");
        assertEquals(payload,decode(label));
        assertQuietZone(label);
    }

    @Test public void landscapeMappingMatchesObservedRotation() {
        boolean[][] symbol=new boolean[21][21];
        symbol[0][0]=true;
        Cplm10LabelRaster r=Cplm10LabelRaster.create(symbol,"","");
        int x=r.qrX+4*r.moduleDots, y=r.qrY+4*r.moduleDots;
        assertTrue(r.black(x,y));
        int bit=95-y;
        assertTrue((r.rows()[x][bit/8] & (1<<(bit%8)))!=0);
        assertFalse(r.black(x-1,y));
        assertFalse(r.black(x,y-1));
    }

    @Test(expected=IllegalArgumentException.class)
    public void tooDenseFailsBeforePrinting() throws Exception {
        Cplm10QrLabel.render("x".repeat(180),"ID","");
    }

    @Test(expected=IllegalArgumentException.class)
    public void excessiveVisibleTextFailsInsteadOfClipping() throws Exception {
        Cplm10QrLabel.render("HTD-000123","ABCDEFGHIJKL1234567890123456789","");
    }

    private static String decode(Cplm10LabelRaster label) throws Exception {
        return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                new RGBLuminanceSource(Cplm10LabelRaster.WIDTH,Cplm10LabelRaster.HEIGHT,
                        label.landscapeArgb())))).getText();
    }

    private static void assertQuietZone(Cplm10LabelRaster label) {
        int q=4*label.moduleDots;
        for(int y=0;y<label.qrSize;y++) for(int x=0;x<label.qrSize;x++)
            if(x<q || y<q || x>=label.qrSize-q || y>=label.qrSize-q)
                assertFalse(label.black(label.qrX+x,label.qrY+y));
    }
}
