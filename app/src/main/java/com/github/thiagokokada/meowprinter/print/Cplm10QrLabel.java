package com.github.thiagokokada.meowprinter.print;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

/** Standard QR encoding; the payload is preserved exactly, not normalized to printed text. */
public final class Cplm10QrLabel {
    private Cplm10QrLabel() {}
    public static Cplm10LabelRaster render(String payload,String id,String detail) throws WriterException {
        if(payload==null || payload.isBlank()) throw new IllegalArgumentException("Enter QR data.");
        if(payload.getBytes(StandardCharsets.UTF_8).length>200)
            throw new IllegalArgumentException("QR data is too long; use a shorter identifier.");
        Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");
        hints.put(EncodeHintType.MARGIN,0); // Raster explicitly adds a four-module quiet zone.
        BitMatrix raw=new QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,1,1,hints);
        boolean[][] symbol=new boolean[raw.getHeight()][raw.getWidth()];
        for(int y=0;y<raw.getHeight();y++) for(int x=0;x<raw.getWidth();x++)
            symbol[y][x]=raw.get(x,y);
        return Cplm10LabelRaster.create(symbol,id,detail);
    }
}
