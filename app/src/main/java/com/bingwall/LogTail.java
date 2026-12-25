package com.bingwall;

import android.content.Context;

import java.io.File;
import java.io.RandomAccessFile;

/** Reads the last N lines of our private log file (for status / UI / CLI). */
public final class LogTail {

    private LogTail() {
    }

    public static String tail(Context context, int maxLines) {
        File f = new File(context.getFilesDir(), "bingwall.log");
        if (!f.isFile()) {
            return "";
        }
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(f, "r");
            long length = raf.length();
            long window = Math.min(length, 64 * 1024L);
            raf.seek(length - window);
            byte[] buf = new byte[(int) window];
            raf.readFully(buf);
            String text = new String(buf, "UTF-8");
            String[] lines = text.split("\n");
            int start = Math.max(0, lines.length - maxLines);
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < lines.length; i++) {
                if (lines[i].length() > 0) {
                    sb.append(lines[i]).append('\n');
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            Digest.close(raf);
        }
    }
}
