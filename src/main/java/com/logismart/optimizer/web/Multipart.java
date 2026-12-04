package com.logismart.optimizer.web;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Extracts the first uploaded file from a multipart/form-data body. */
final class Multipart {
    private Multipart() { }

    static final class FilePart {
        final String filename;
        final byte[] data;
        FilePart(String filename, byte[] data) { this.filename = filename; this.data = data; }
    }

    static FilePart firstFile(byte[] body, String contentType) {
        if (contentType == null || !contentType.contains("boundary=")) return null;
        String boundary = contentType.substring(contentType.indexOf("boundary=") + 9).replace("\"", "").trim();
        byte[] delim = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        int pos = indexOf(body, delim, 0);
        while (pos >= 0) {
            int headerStart = pos + delim.length + 2; // skip CRLF
            int headerEnd = indexOf(body, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1), headerStart);
            if (headerEnd < 0) return null;
            String headers = new String(body, headerStart, headerEnd - headerStart, StandardCharsets.ISO_8859_1);
            int next = indexOf(body, delim, headerEnd);
            if (next < 0) return null;
            int dataStart = headerEnd + 4;
            int dataEnd = next - 2; // strip CRLF before boundary
            int fn = headers.indexOf("filename=\"");
            if (fn >= 0) {
                String name = headers.substring(fn + 10, headers.indexOf('"', fn + 10));
                return new FilePart(name, Arrays.copyOfRange(body, dataStart, Math.max(dataStart, dataEnd)));
            }
            pos = next;
        }
        return null;
    }

    private static int indexOf(byte[] hay, byte[] needle, int from) {
        outer:
        for (int i = Math.max(0, from); i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }
}
