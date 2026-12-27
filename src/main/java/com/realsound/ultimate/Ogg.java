package com.realsound.ultimate;

import java.nio.*;

public final class Ogg {
    private Ogg() {}
    /** Duration in seconds of an Ogg Vorbis file, or -1 if it is not one. */
    public static double seconds(byte[] d) {
        if (d.length < 58 || d[0] != 'O' || d[1] != 'g' || d[2] != 'g' || d[3] != 'S') return -1;
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        int rate = 0;
        for (int i = 0; i < Math.min(d.length - 16, 512); i++)
            if (d[i] == 1 && new String(d, i + 1, 6).equals("vorbis")) { rate = b.getInt(i + 12); break; }
        if (rate <= 0) return -1;
        for (int i = d.length - 14; i >= 0; i--)
            if (d[i] == 'O' && d[i + 1] == 'g' && d[i + 2] == 'g' && d[i + 3] == 'S') return b.getLong(i + 6) / (double) rate;
        return -1;
    }
}
