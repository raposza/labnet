// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The pieces of a server bundle that need no Splice on the machine: what the
 * scripts read, the scripts themselves on the classpath, and a directory of
 * classes as a jar.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:05:55Z
 */
class SetupBundleTest {

    @TempDir
    Path dirTmp;


    @Test
    void aNameIsWrittenForAShellAndAnythingElseIsRefused() {
        assertEquals("SETUP='pontes'\n", SetupBundle.strEnvLine("SETUP", "pontes"));
        assertEquals("OIDC_JAR='raposza-oidc-server-0.3.0-app.jar'\n",
                SetupBundle.strEnvLine("OIDC_JAR", "raposza-oidc-server-0.3.0-app.jar"));
        assertEquals("SCRIBE_JAR=''\n", SetupBundle.strEnvLine("SCRIBE_JAR", null));
        assertThrows(IllegalArgumentException.class,
                () -> SetupBundle.strEnvLine("SETUP", "a'; rm -rf x; '"));
        assertThrows(IllegalArgumentException.class,
                () -> SetupBundle.strEnvLine("SETUP", "../up"));
    }


    @Test
    void theScriptsAreOnTheClasspathAndReadWhatTheBundleWrites() throws IOException {
        for (String strScript : SetupBundle.LST_SCRIPT) {
            try (InputStream in = SetupBundle.class.getResourceAsStream("bundle/" + strScript)) {
                assertNotNull(in, strScript);
                String strText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(strText.startsWith("#!/usr/bin/env bash\n"), strScript);
                assertTrue(strText.contains("bin/" + SetupBundle.STR_FILE_ENV), strScript);
                assertTrue(strText.contains("$SETUP"), strScript);
            }
        }
    }


    @Test
    void aDirectoryOfClassesBecomesAJar() throws IOException {
        Files.createDirectories(dirTmp.resolve("com/x"));
        Files.writeString(dirTmp.resolve("com/x/A.class"), "a");
        Files.writeString(dirTmp.resolve("top.txt"), "t");

        List<String> lstName = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(SetupBundle.arrJarOf(dirTmp)))) {
            ZipEntry entry = zip.getNextEntry();
            while (entry != null) {
                lstName.add(entry.getName());
                entry = zip.getNextEntry();
            }
        }

        assertEquals(List.of("com/x/A.class", "top.txt"), lstName);
    }


    @Test
    void theSecretsToSetAreNamedAndNoValueIsWritten() {
        List<String[]> lstRef = new ArrayList<>();
        lstRef.add(new String[] { "intermediary/pontes-key", "intermediary-app",
                "pontes.api.key" });

        String strText = SetupBundle.strSecretsText("pontes", lstRef);

        assertTrue(strText.contains("home/labnet/secrets/pontes.properties"), strText);
        assertTrue(strText.contains(
                "intermediary/pontes-key    for intermediary-app, pontes.api.key"), strText);
        assertTrue(SetupBundle.strSecretsText("pontes", List.of())
                .contains("asks for no secret"));
    }


    @Test
    void aDpmCachedScribeKeepsItsPlaceBelowTheDpmRootAndAnyOtherHasNone() {
        assertEquals("cache/components/scribe/3.8.0/pqs.jar", SetupBundle.strPathInDpm(
                Path.of("/home/x/.dpm/cache/components/scribe/3.8.0/pqs.jar")));
        assertEquals("cache/components/scribe/daml3.4/3.4.1/scribe.jar",
                SetupBundle.strPathInDpm(Path.of(
                        "/home/x/.dpm/cache/components/scribe/daml3.4/3.4.1/scribe.jar")));
        assertEquals(null, SetupBundle.strPathInDpm(Path.of("/home/x/.pqs/3.8.0/scribe.jar")));
        assertEquals(null, SetupBundle.strPathInDpm(Path.of("/opt/scribe.jar")));
    }


    @Test
    void aPathWithoutANameIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> SetupBundle.strFileName(Path.of("/")));
        assertEquals("a.jar", SetupBundle.strFileName(Path.of("/x/a.jar")));
    }
}
