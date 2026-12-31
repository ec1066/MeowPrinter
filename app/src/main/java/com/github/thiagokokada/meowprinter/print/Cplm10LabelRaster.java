package com.github.thiagokokada.meowprinter.print;

import java.util.Locale;

/** 30 x 15 mm landscape layout mapped to the experimentally verified raster orientation. */
public final class Cplm10LabelRaster {
    public static final int WIDTH = Cplm10Protocol.HEIGHT;  // landscape: 240
    public static final int HEIGHT = Cplm10Protocol.WIDTH;  // landscape: 96
    private static final int QUIET = 4;
    private static final int MARGIN = 4;

    public final int moduleDots, modules, qrX, qrY, qrSize;
    private final byte[][] rows = new byte[Cplm10Protocol.HEIGHT][Cplm10Protocol.ROW_BYTES];

    private Cplm10LabelRaster(boolean[][] symbol, String id, String detail) {
        modules = symbol.length;
        if (modules < 21 || (modules-21)%4 != 0)
            throw new IllegalArgumentException("Invalid QR module matrix.");
        for (boolean[] row : symbol)
            if (row == null || row.length != modules)
                throw new IllegalArgumentException("Expected square QR module matrix.");
        moduleDots = Math.min(3, (HEIGHT-2*MARGIN)/(modules+2*QUIET));
        if (moduleDots < 2)
            throw new IllegalArgumentException("QR payload is too long for this label at two dots per module; use a shorter identifier.");
        qrSize = (modules+2*QUIET)*moduleDots;
        qrX = MARGIN;
        qrY = (HEIGHT-qrSize)/2;
        for (int y=0;y<modules;y++) for (int x=0;x<modules;x++) {
            if (!symbol[y][x]) continue;
            int left=qrX+(QUIET+x)*moduleDots, top=qrY+(QUIET+y)*moduleDots;
            for(int dy=0;dy<moduleDots;dy++) for(int dx=0;dx<moduleDots;dx++)
                pixel(left+dx,top+dy);
        }
        int textX=qrX+qrSize+7;
        text("HIT THE DECK", textX, 13, 1);
        text(id, textX, 35, 2);
        text(detail, textX, 66, 2);
    }

    public static Cplm10LabelRaster create(boolean[][] symbol,String id,String detail) {
        return new Cplm10LabelRaster(symbol,
                id==null?"":id.toUpperCase(Locale.ROOT),
                detail==null?"":detail.toUpperCase(Locale.ROOT));
    }
    public byte[][] rows() {
        byte[][] copy=new byte[rows.length][];
        for(int i=0;i<rows.length;i++) copy[i]=rows[i].clone();
        return copy;
    }
    public boolean black(int x,int y) {
        if(x<0||x>=WIDTH||y<0||y>=HEIGHT) throw new IndexOutOfBoundsException();
        int bit=HEIGHT-1-y;
        return ((rows[x][bit/8] & 255) & (1<<(bit%8)))!=0;
    }
    public int[] landscapeArgb() {
        int[] result=new int[WIDTH*HEIGHT];
        for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++)
            result[y*WIDTH+x]=black(x,y)?0xff000000:0xffffffff;
        return result;
    }

    /** User's arrow test established landscape x = raster row, landscape y = 95-raster bit. */
    private void pixel(int x,int y) {
        if(x<0||x>=WIDTH||y<0||y>=HEIGHT) throw new IllegalArgumentException("Label content overflow.");
        int bit=HEIGHT-1-y;
        rows[x][bit/8]|=(byte)(1<<(bit%8));
    }
    private void text(String content,int x,int y,int maxScale) {
        if(content.isEmpty()) return;
        int available=WIDTH-MARGIN-x;
        // Permit only the explicit printable font; never silently truncate inventory IDs.
        if(content.length()>40) throw new IllegalArgumentException("Visible label text is too long.");
        int units=content.length()*6-1;
        int scale=Math.min(maxScale,available/units);
        if(scale<1) throw new IllegalArgumentException("Visible label text is too long; shorten it.");
        int at=x;
        for(int i=0;i<content.length();i++){
            String glyph=glyph(content.charAt(i));
            if(glyph==null) throw new IllegalArgumentException("Unsupported visible character: "+content.charAt(i));
            for(int gy=0;gy<7;gy++){
                int bits=Integer.parseInt(glyph.substring(gy*2,gy*2+2),16);
                for(int gx=0;gx<5;gx++) if((bits & (1<<(4-gx)))!=0)
                    for(int dy=0;dy<scale;dy++) for(int dx=0;dx<scale;dx++)
                        pixel(at+gx*scale+dx,y+gy*scale+dy);
            }
            at+=6*scale;
        }
    }

    private static String glyph(char c) {
        switch(c){
            case 'A': return "0E11111F111111";
            case 'B': return "1E11111E11111E";
            case 'C': return "0E11101010110E";
            case 'D': return "1E11111111111E";
            case 'E': return "1F10101E10101F";
            case 'F': return "1F10101E101010";
            case 'G': return "0E11101711110F";
            case 'H': return "1111111F111111";
            case 'I': return "0E04040404040E";
            case 'J': return "0702020212120C";
            case 'K': return "11121418141211";
            case 'L': return "1010101010101F";
            case 'M': return "111B1515111111";
            case 'N': return "11191915131311";
            case 'O': return "0E11111111110E";
            case 'P': return "1E11111E101010";
            case 'Q': return "0E11111115120D";
            case 'R': return "1E11111E141211";
            case 'S': return "0F10100E01011E";
            case 'T': return "1F040404040404";
            case 'U': return "1111111111110E";
            case 'V': return "11111111110A04";
            case 'W': return "11111115151B11";
            case 'X': return "11110A040A1111";
            case 'Y': return "11110A04040404";
            case 'Z': return "1F01020408101F";
            case '0': return "0E11131519110E";
            case '1': return "040C040404040E";
            case '2': return "0E11010204081F";
            case '3': return "1E01010601011E";
            case '4': return "02060A121F0202";
            case '5': return "1F10101E01011E";
            case '6': return "0610101E11110E";
            case '7': return "1F010204080808";
            case '8': return "0E11110E11110E";
            case '9': return "0E11110F01010E";
            case ' ': return "00000000000000";
            case '-': return "0000001F000000";
            case '_': return "0000000000001F";
            case '.': return "00000000000404";
            case '/': return "01010204081010";
            case '$': return "040F141E050F04";
            case '#': return "0A0A1F0A1F0A0A";
            case ':': return "00040400040400";
            case '+': return "0004041F040400";
            default: return null;
        }
    }
}
