package com.bingwall;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Minimal JPEG header parser used to validate downloads without decoding the
 * whole bitmap (cheap, pure Java, works on ancient Android versions).
 * <p>
 * Returns {width, height} from the first SOFn marker, or null when the file is
 * not a JPEG / is truncated / is a placeholder.
 */
public final class Jpeg {

    private Jpeg() {
    }

    public static int[] dimensions(File file) throws IOException {
        InputStream in = null;
        try {
            in = new BufferedInputStream(new FileInputStream(file), 32 * 1024);
            int b0 = in.read();
            int b1 = in.read();
            if (b0 != 0xFF || b1 != 0xD8) {
                return null; // no SOI
            }
            int guard = 0;
            while (guard++ < 4096) {
                int x = in.read();
                if (x < 0) {
                    return null;
                }
                if (x != 0xFF) {
                    continue;
                }
                int m = in.read();
                while (m == 0xFF) {
                    m = in.read();
                }
                if (m < 0) {
                    return null;
                }
                if (m == 0xD9 || m == 0xDA) {
                    return null; // EOI / start of scan before any SOF
                }
                if ((m >= 0xD0 && m <= 0xD7) || m == 0x01 || m == 0x00) {
                    continue; // standalone markers, no length field
                }
                int lenH = in.read();
                int lenL = in.read();
                if (lenH < 0 || lenL < 0) {
                    return null;
                }
                int len = (lenH << 8) | lenL;
                if (len < 2) {
                    return null;
                }
                boolean isSof = (m >= 0xC0 && m <= 0xCF)
                        && m != 0xC4 && m != 0xC8 && m != 0xCC;
                if (isSof) {
                    int precision = in.read();
                    int hH = in.read();
                    int hL = in.read();
                    int wH = in.read();
                    int wL = in.read();
                    if (precision < 0 || hH < 0 || hL < 0 || wH < 0 || wL < 0) {
                        return null;
                    }
                    int h = (hH << 8) | hL;
                    int w = (wH << 8) | wL;
                    if (w <= 0 || h <= 0) {
                        return null;
                    }
                    return new int[]{w, h};
                }
                long skip = len - 2L;
                while (skip > 0) {
                    long s = in.skip(skip);
                    if (s <= 0) {
                        if (in.read() < 0) {
                            return null;
                        }
                        s = 1;
                    }
                    skip -= s;
                }
            }
            return null;
        } finally {
            Digest.close(in);
        }
    }

    /**
     * Quick completeness check: the file must end with the JPEG EOI marker
     * (0xFF 0xD9). Catches downloads truncated without an exception.
     */
    public static boolean hasEndMarker(File file) {
        java.io.RandomAccessFile raf = null;
        try {
            raf = new java.io.RandomAccessFile(file, "r");
            long len = raf.length();
            if (len < 4) {
                return false;
            }
            raf.seek(len - 2);
            int a = raf.read();
            int b = raf.read();
            return a == 0xFF && b == 0xD9;
        } catch (Throwable t) {
            return false;
        } finally {
            Digest.close(raf);
        }
    }
}
