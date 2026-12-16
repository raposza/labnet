// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The archive a server bundle is, read back block by block as `tar` reads
 * it: the name, the mode, the size, the checksum, a long name's record, and
 * the two empty blocks at the end.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:05:55Z
 */
class TarOutTest {

    @TempDir
    Path dirTmp;


    private static String strField(byte[] arr, int nAt, int cntMax) {
        int cnt = 0;
        while (cnt < cntMax && arr[nAt + cnt] != 0) {
            cnt++;
        }
        return new String(arr, nAt, cnt, StandardCharsets.UTF_8);
    }


    private static long nOctal(byte[] arr, int nAt, int cntMax) {
        return Long.parseLong(strField(arr, nAt, cntMax).trim(), 8);
    }


    /** The header's checksum, taken as `tar` takes it. */
    private static long nSum(byte[] arr, int nAt) {
        long nSum = 0;
        for (int idx = 0; idx < TarOut.N_BLOCK; idx++) {
            nSum += idx >= 148 && idx < 156 ? ' ' : arr[nAt + idx] & 0xff;
        }
        return nSum;
    }


    @Test
    void aShortNameAndALongOneAreWrittenAsTarReadsThem() throws IOException {
        Path file = dirTmp.resolve("page.html");
        Files.writeString(file, "hello");
        String strLong = "labnet-pontes/splice/0.11.0/splice-node/docs/html/" + "d/".repeat(40)
                + "version_information.html";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (TarOut tar = new TarOut(bytes)) {
            tar.bytes("labnet-pontes/bin/start.sh", "#!x\n".getBytes(StandardCharsets.UTF_8),
                    true, 1000L);
            tar.file(strLong, file, false);
        }
        byte[] arr = bytes.toByteArray();

        // header, 4 bytes, long-name header, the name, header, 5 bytes, the end.
        assertEquals(8 * TarOut.N_BLOCK, arr.length);

        assertEquals("labnet-pontes/bin/start.sh", strField(arr, 0, 100));
        assertEquals(0755, nOctal(arr, 100, 8));
        assertEquals(4, nOctal(arr, 124, 12));
        assertEquals(1000, nOctal(arr, 136, 12));
        assertEquals('0', arr[156]);
        assertEquals("ustar  ", strField(arr, 257, 8));
        assertEquals(nSum(arr, 0), nOctal(arr, 148, 8));
        assertEquals("#!x\n", new String(arr, 512, 4, StandardCharsets.UTF_8));

        int nAtLong = 2 * TarOut.N_BLOCK;
        assertEquals(TarOut.STR_NAME_LONG, strField(arr, nAtLong, 100));
        assertEquals('L', arr[nAtLong + 156]);
        assertEquals(strLong.length() + 1, nOctal(arr, nAtLong + 124, 12));
        assertEquals(nSum(arr, nAtLong), nOctal(arr, nAtLong + 148, 8));
        assertEquals(strLong, strField(arr, nAtLong + 512, 512));

        int nAtFile = 4 * TarOut.N_BLOCK;
        assertEquals(strLong.substring(0, 100), strField(arr, nAtFile, 100));
        assertEquals(0644, nOctal(arr, nAtFile + 100, 8));
        assertEquals(5, nOctal(arr, nAtFile + 124, 12));
        assertEquals(nSum(arr, nAtFile), nOctal(arr, nAtFile + 148, 8));
        assertEquals("hello", new String(arr, nAtFile + 512, 5, StandardCharsets.UTF_8));

        for (int idx = 6 * TarOut.N_BLOCK; idx < arr.length; idx++) {
            assertEquals(0, arr[idx]);
        }
    }


    @Test
    void aFileThatFitsNoHeaderIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> TarOut.arrHeader(
                "big".getBytes(StandardCharsets.UTF_8), TarOut.N_SIZE_MAX + 1, '0', 0644, 0L));
    }
}
