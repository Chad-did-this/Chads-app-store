package com.sett.livetxt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Read the current contents, not just a timestamp: Android providers can cache metadata. */
final class TextFile {
    static final int LIMIT = 4 * 1024 * 1024;
    static final class TooLarge extends IOException {}
    static final class NotText extends IOException {}

    static String read(InputStream in) throws IOException {
        if (in == null) throw new IOException("Not available");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] block = new byte[16384];
        for (int n; (n = in.read(block)) != -1;) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Stopped");
            if (n + buffer.size() > LIMIT) throw new TooLarge();
            buffer.write(block, 0, n);
        }
        byte[] b = buffer.toByteArray();
        int start = 0;
        Charset charset = StandardCharsets.UTF_8;
        if (b.length >= 2 && ((b[0] == -1 && b[1] == -2) || (b[0] == -2 && b[1] == -1))) {
            charset = StandardCharsets.UTF_16;
        } else if (b.length >= 3 && b[0] == -17 && b[1] == -69 && b[2] == -65) {
            start = 3;
        }
        String s = new String(b, start, b.length - start, charset);
        if (s.indexOf('\0') >= 0) throw new NotText();
        return s.indexOf('\r') == -1 ? s : s.replace("\r\n","\n").replace('\r','\n');
    }

    // Earlier readers used wider fallback strokes. A full border drawn short
    // to compensate should reach the walls of its adjacent row in the viewer.
    static int borderColumns(String s, int start, int end) {
        int n=end-start;
        if (n<3 || (start>0 && s.charAt(start-1)!='\n') ||
                (end<s.length() && s.charAt(end)!='\n')) return n;
        int kind="┌├└".indexOf(s.charAt(start));
        if (kind<0 || s.charAt(end-1)!="┐┤┘".charAt(kind)) return n;
        for (int i=start+1;i<end-1;i++) if (s.charAt(i)!='─') return n;
        int a,b;
        if(kind==2) {
            if(start==0) return n;
            b=start-1; a=s.lastIndexOf('\n',b-1)+1;
        } else {
            if(end==s.length()) return n;
            a=end+1; b=s.indexOf('\n',a);
            if(b<0) b=s.length();
        }
        if (b-a<=n || b-a>n+n/4 || s.charAt(a)!='│' || s.charAt(b-1)!='│') return n;
        for (int i=a+1;i<b-1;i++) if (s.charAt(i)=='\t'||s.charAt(i)=='│') return n;
        return b-a;
    }

    // The unchanged prefix and suffix let us keep the paragraph at the top in view.
    static final class Edit {
        final int start, before, after;
        Edit(String old, String fresh) {
            int first = 0, a = old.length(), b = fresh.length();
            while (first < a && first < b && old.charAt(first) == fresh.charAt(first)) first++;
            while (a > first && b > first && old.charAt(a-1) == fresh.charAt(b-1)) {
                a--; b--;
            }
            start = first; before = a; after = b;
        }
        int move(int anchor) {
            if (anchor <= start) return anchor;
            if (anchor >= before) return anchor + after - before;
            return Math.min(anchor, after);
        }
        int target(String fresh) {
            int p = after;
            while (p > start && Character.isWhitespace(fresh.charAt(p-1))) p--;
            return p > start ? p-1 : Math.min(start, fresh.length());
        }
    }

    // Don't flash a briefly truncated or half-written document on screen.
    static final class Samples {
        String shown;
        private String candidate;
        private int pending;
        Samples(String shown) { this.shown = shown; }
        boolean offer(String value) {
            if (value.equals(shown)) {
                reset();
                return false;
            }
            if (shown == null || value.equals(candidate) || pending >= 6) {
                shown = value;
                reset();
                return true;
            }
            candidate = value;
            pending++;
            return false;
        }
        boolean confirming() { return candidate != null; }
        void reset() { candidate = null; pending = 0; }
    }
}
