// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A cluster another PostgreSQL major created is refused before anything
 * starts, and the user is told how to found a new one - his decision of
 * 2026-12-13. Nothing is migrated.
 *
 * Author Claude/bentzn
 * Generated 2026-12-13T17:20:17Z
 */
class LocalNetRunnerPgVersionTest {

    @Test
    void aClusterOfAnotherMajorIsRefusedWithTheWayOut(@TempDir Path dirTmp) throws IOException {
        Path dirPg = dirTmp.resolve(LocalNetRunner.STR_DIR_PG);
        Files.createDirectories(dirPg);
        Files.writeString(dirPg.resolve(LocalNetRunner.STR_FILE_PG_VERSION), "14\n",
                StandardCharsets.ISO_8859_1);

        String strWhy = LocalNetRunner.strWhyNotPgData(dirPg, 17);

        assertNotNull(strWhy);
        assertTrue(strWhy.contains("PostgreSQL 14"), strWhy);
        assertTrue(strWhy.contains("PostgreSQL 17"), strWhy);
        assertTrue(strWhy.contains("--fresh"), strWhy);
        assertTrue(strWhy.contains(dirPg.toString()), strWhy);
    }


    @Test
    void aClusterOfTheSameMajorOrNoneStarts(@TempDir Path dirTmp) throws IOException {
        Path dirPg = dirTmp.resolve(LocalNetRunner.STR_DIR_PG);
        assertNull(LocalNetRunner.strWhyNotPgData(dirPg, 17));

        Files.createDirectories(dirPg);
        assertNull(LocalNetRunner.strWhyNotPgData(dirPg, 17));

        Files.writeString(dirPg.resolve(LocalNetRunner.STR_FILE_PG_VERSION), "17\n",
                StandardCharsets.ISO_8859_1);
        assertNull(LocalNetRunner.strWhyNotPgData(dirPg, 17));
    }
}
