package com.aetherium.control;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Cadenas en el formato de Minecraft: longitud VarInt y UTF-8. */
final class Wire {
    private Wire() {}

    static byte[] encode(String value) {
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int length = data.length;
        while ((length & ~0x7F) != 0) {
            out.write((length & 0x7F) | 0x80);
            length >>>= 7;
        }
        out.write(length);
        out.writeBytes(data);
        return out.toByteArray();
    }

    /** null si el mensaje está mal formado o supera 256 bytes. */
    static String decode(byte[] message) {
        int length = 0, offset = 0, shift = 0, part;
        do {
            if (offset >= message.length || shift > 7) return null;
            part = message[offset++];
            length |= (part & 0x7F) << shift;
            shift += 7;
        } while ((part & 0x80) != 0);
        if (length > 256 || length != message.length - offset) return null;
        return new String(message, offset, length, StandardCharsets.UTF_8);
    }
}
