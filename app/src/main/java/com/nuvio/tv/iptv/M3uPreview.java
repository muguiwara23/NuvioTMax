package com.nuvio.tv.iptv;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Inspección de listas extendidas. No retiene títulos, enlaces ni credenciales. */
public final class M3uPreview {
    private static final int MAX_LINE = 65536;
    private static final long MAX_CHARS = 32L * 1024 * 1024;
    private static final Pattern GROUP = Pattern.compile(
        "(?:^|\\s)group-title\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^,\\s]+))",
        Pattern.CASE_INSENSITIVE
    );

    public final int entries;
    public final int groups;
    public final int skipped;

    private M3uPreview(int entries, int groups, int skipped) {
        this.entries = entries;
        this.groups = groups;
        this.skipped = skipped;
    }

    public static M3uPreview inspect(Reader source) throws IOException {
        Parser parser = new Parser();
        StringBuilder line = new StringBuilder();
        char[] block = new char[8192];
        long total = 0;
        int n;
        while ((n = source.read(block)) != -1) {
            total += n;
            if (total > MAX_CHARS || Thread.currentThread().isInterrupted()) {
                throw new IOException("Lectura interrumpida o lista demasiado grande.");
            }
            for (int i = 0; i < n; i++) {
                char c = block[i];
                if (c == '\n' || c == '\r') {
                    if (line.length() > 0) parser.accept(line.toString());
                    line.setLength(0);
                } else {
                    if (line.length() >= MAX_LINE) throw new IOException("Línea demasiado larga.");
                    line.append(c);
                }
            }
        }
        if (line.length() > 0) parser.accept(line.toString());
        return new M3uPreview(parser.count, parser.groups.size(), parser.skipped + (parser.pending ? 1 : 0));
    }

    private static final class Parser {
        final Set<String> groups = new HashSet<>();
        int count, skipped;
        boolean pending;
        String group = "";

        void accept(String raw) throws IOException {
            String s = (raw.startsWith("\uFEFF") ? raw.substring(1) : raw).trim();
            if (s.isEmpty()) return;
            if (s.regionMatches(true, 0, "#EXT-X-", 0, 7)) {
                throw new IOException("Manifiesto de reproducción HLS.");
            }
            if (s.regionMatches(true, 0, "#EXTINF:", 0, 8)) {
                if (pending) skipped++;
                pending = true;
                group = "";
                Matcher match = GROUP.matcher(s);
                if (match.find()) {
                    for (int i = 1; i <= 3; i++) {
                        if (match.group(i) != null) group = match.group(i).trim();
                    }
                }
            } else if (s.regionMatches(true, 0, "#EXTGRP:", 0, 8) && pending) {
                group = s.substring(8).trim();
            } else if (!s.startsWith("#")) {
                if (pending && validAddress(s)) {
                    count++;
                    if (!group.isEmpty() && group.length() <= 256) {
                        groups.add(group);
                        if (groups.size() > 10000) throw new IOException("Demasiados grupos.");
                    }
                } else {
                    skipped++;
                }
                pending = false;
            }
        }

        private static boolean validAddress(String s) {
            try {
                int pipe = s.indexOf('|');
                URI address = URI.create(pipe < 0 ? s : s.substring(0, pipe).trim());
                return address.getHost() != null && ("https".equalsIgnoreCase(address.getScheme())
                    || "http".equalsIgnoreCase(address.getScheme()));
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }
    }
}
