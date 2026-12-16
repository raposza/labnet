// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * A tar archive, written one regular file after the other.
 *
 * WHY LABNET WRITES TAR ITSELF: a server bundle ({@link SetupBundle}) is
 * unpacked on a machine that may have nothing but its operating system, so
 * it is the one format `tar` of every Linux reads; the JDK writes zip, which
 * loses the executable bit of the Splice launcher and of Java itself; and a
 * library for it would be a new dependency.
 *
 * THE FORMAT IS GNU'S: the old `ustar` header, and a path longer than 100
 * bytes carried in a `L` record before its file - the Splice bundle's
 * documentation has many. Only regular files are written; `tar` makes the
 * directories above them. A file is at most 8 GiB, what eleven octal digits
 * hold. The owner is 0 and unnamed, so whoever unpacks it owns it.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:05:55Z
 */
final class TarOut implements Closeable {

    static final int N_BLOCK = 512;

    static final int N_NAME_MAX = 100;

    static final String STR_NAME_LONG = "././@LongLink";

    static final int N_MODE_EXEC = 0755;

    static final int N_MODE_PLAIN = 0644;

    /** What eleven octal digits hold. */
    static final long N_SIZE_MAX = 077777777777L;

    private static final byte[] ARR_MAGIC = "ustar  ".getBytes(StandardCharsets.US_ASCII);

    private final OutputStream out;


    /**
     * @param out where the archive goes; closed with this
     */
    TarOut(OutputStream out) {
        this.out = out;
    }


    /**
     * @param strPath the file's path in the archive, with `/`
     * @param file the file
     * @param flagExec whether it is unpacked executable
     * @throws IOException when it cannot be read or changes size meanwhile
     */
    void file(String strPath, Path file, boolean flagExec) throws IOException {
        long nSize = Files.size(file);
        header(strPath, nSize, flagExec, Files.getLastModifiedTime(file).toMillis() / 1000L);
        long nCopied;
        try (InputStream in = Files.newInputStream(file)) {
            nCopied = in.transferTo(out);
        }
        if (nCopied != nSize)
            throw new IOException(file + " changed while it was packed");
        pad(nSize);
    }


    /**
     * @param strPath the file's path in the archive, with `/`
     * @param arrContent what it holds
     * @param flagExec whether it is unpacked executable
     * @param nSecModified its modification time, seconds since 1970
     */
    void bytes(String strPath, byte[] arrContent, boolean flagExec, long nSecModified)
            throws IOException {
        header(strPath, arrContent.length, flagExec, nSecModified);
        out.write(arrContent);
        pad(arrContent.length);
    }


    private void header(String strPath, long nSize, boolean flagExec, long nSecModified)
            throws IOException {
        byte[] arrName = strPath.getBytes(StandardCharsets.UTF_8);
        if (arrName.length > N_NAME_MAX) {
            // THE WHOLE PATH FIRST, NUL-terminated, as a record of its own.
            byte[] arrLong = Arrays.copyOf(arrName, arrName.length + 1);
            out.write(arrHeader(STR_NAME_LONG.getBytes(StandardCharsets.US_ASCII),
                    arrLong.length, 'L', N_MODE_PLAIN, 0L));
            out.write(arrLong);
            pad(arrLong.length);
            arrName = Arrays.copyOf(arrName, N_NAME_MAX);
        }
        out.write(arrHeader(arrName, nSize, '0', flagExec ? N_MODE_EXEC : N_MODE_PLAIN,
                nSecModified));
    }


    private void pad(long nSize) throws IOException {
        int cntOver = (int) (nSize % N_BLOCK);
        if (cntOver != 0)
            out.write(new byte[N_BLOCK - cntOver]);
    }


    /**
     * @param arrName the name field, at most {@link #N_NAME_MAX} bytes of it used
     * @param nSize the size of what follows
     * @param chType `0` a regular file, `L` a long name
     * @param nMode the permission bits
     * @param nSecModified seconds since 1970
     * @return one header block, its checksum set
     */
    static byte[] arrHeader(byte[] arrName, long nSize, char chType, int nMode,
            long nSecModified) {
        if (nSize < 0 || nSize > N_SIZE_MAX)
            throw new IllegalArgumentException("a file of " + nSize
                    + " bytes does not fit a tar archive");
        byte[] arr = new byte[N_BLOCK];
        System.arraycopy(arrName, 0, arr, 0, Math.min(arrName.length, N_NAME_MAX));
        octal(arr, 100, 8, nMode);
        octal(arr, 108, 8, 0);
        octal(arr, 116, 8, 0);
        octal(arr, 124, 12, nSize);
        octal(arr, 136, 12, Math.max(0L, nSecModified));
        // THE CHECKSUM IS TAKEN WITH ITS OWN FIELD AS SPACES.
        Arrays.fill(arr, 148, 156, (byte) ' ');
        arr[156] = (byte) chType;
        System.arraycopy(ARR_MAGIC, 0, arr, 257, ARR_MAGIC.length);
        int nSum = 0;
        for (byte b : arr) {
            nSum += b & 0xff;
        }
        octal(arr, 148, 7, nSum);
        arr[155] = (byte) ' ';
        return arr;
    }


    /** Zero-padded octal digits, the field's last byte NUL. */
    private static void octal(byte[] arr, int nAt, int cntField, long nValue) {
        String strOctal = Long.toOctalString(nValue);
        int cntDigit = cntField - 1;
        if (strOctal.length() > cntDigit)
            throw new IllegalArgumentException(nValue + " does not fit a tar header's field");
        Arrays.fill(arr, nAt, nAt + cntDigit, (byte) '0');
        for (int idx = 0; idx < strOctal.length(); idx++) {
            arr[nAt + cntDigit - strOctal.length() + idx] = (byte) strOctal.charAt(idx);
        }
        arr[nAt + cntDigit] = 0;
    }


    /** Ends the archive with its two empty blocks and closes the stream. */
    @Override
    public void close() throws IOException {
        try {
            out.write(new byte[2 * N_BLOCK]);
        }
        finally {
            out.close();
        }
    }
}
