package com.nuvio.tv.iptv;

import java.io.IOException;
import java.io.StringReader;
import org.junit.Test;
import static org.junit.Assert.*;

public class M3uPreviewTest {
    @Test public void groupedEntries() throws IOException {
        M3uPreview result = M3uPreview.inspect(new StringReader(
            "\uFEFF#EXTM3U\r\n#EXTINF:-1 group-title=\"TV, MX\",Uno\r\nhttps://demo.test/1\n" +
            "#EXTINF:-1 group-title='TV, MX',Dos\n#EXTVLCOPT:network-caching=100\nhttps://demo.test/2|User-Agent=Demo\n" +
            "#EXTINF:-1,Tres\n#EXTGRP:Noticias\nhttp://demo.test/3"));
        assertEquals(3, result.entries);
        assertEquals(2, result.groups);
        assertEquals(0, result.skipped);
    }

    @Test public void rejectIncompleteOrUnsupported() throws IOException {
        M3uPreview result = M3uPreview.inspect(new StringReader(
            "#EXTINF:-1,Uno\nfile:///demo\n#EXTINF:-1,Dos\n#EXTINF:-1,Tres"));
        assertEquals(0, result.entries);
        assertEquals(3, result.skipped);
    }

    @Test public void boundedAndPrivate() {
        for (String source : new String[]{"#EXTM3U\n#EXT-X-TARGETDURATION:5\nprivate",
                "private" + new String(new char[65536]).replace((char) 0, 'x')}) {
            IOException error = assertThrows(IOException.class,
                () -> M3uPreview.inspect(new StringReader(source)));
            assertFalse(error.getMessage().contains("private"));
        }
    }

    @Test public void largeList() throws IOException {
        StringBuilder input = new StringBuilder();
        for (int i = 0; i < 52000; i++) {
            input.append("#EXTINF:-1 group-title=TV,Demo\nhttps://demo.test/").append(i).append('\n');
        }
        M3uPreview result = M3uPreview.inspect(new StringReader(input.toString()));
        assertEquals(52000, result.entries);
        assertEquals(1, result.groups);
    }
}
