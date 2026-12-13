package com.chad.usbterminal.terminal;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharsetDecoder;

public final class TerminalBuffer {
    private static final int LIMIT = 100000;
    private final StringBuilder text = new StringBuilder();
    private final CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE);
    private byte[] tail = new byte[0];

    public String append(byte[] bytes) {
        ByteBuffer input = ByteBuffer.allocate(tail.length + bytes.length);
        input.put(tail).put(bytes).flip();
        CharBuffer output = CharBuffer.allocate(input.remaining() + 1);
        decoder.decode(input, output, false);
        tail = new byte[input.remaining()];
        input.get(tail);
        output.flip();
        return appendText(output.toString());
    }

    public String appendText(String value) {
        text.append(value);
        if (text.length() > LIMIT) {
            int cut = text.length() - LIMIT;
            if (cut < text.length() && Character.isLowSurrogate(text.charAt(cut))) cut++;
            text.delete(0, cut);
        }
        return text.toString();
    }

    public void resetDecoder() {
        decoder.reset();
        tail = new byte[0];
    }

    public String clear() {
        text.setLength(0);
        resetDecoder();
        return "";
    }

    public String contents() { return text.toString(); }
}
