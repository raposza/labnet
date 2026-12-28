// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * `bin/start.sh` of a server bundle, run in an unpacked directory whose Java is
 * a stand-in that prints what it is given.
 *
 * Author Claude/bentzn
 * Generated 2026-12-24T08:32:55Z, the bundle's own jars 2026-12-24T08:45:10Z,
 * its own Canton 2026-12-24T08:59:47Z
 */
class SetupBundleStartTest {

    private static final String STR_JAR_CANTON = "canton-open-source-3.10.0.jar";

    @TempDir
    Path dirTmp;

    private Path dirInstall;


    @BeforeEach
    void install() throws IOException {
        assumeFalse(File.separatorChar == '\\', "a server bundle's scripts are for Linux");
        dirInstall = dirTmp.resolve("labnet-demo");
        write(dirInstall.resolve("bin/start.sh"), strScript());
        write(dirInstall.resolve("bin/bundle.env"), SetupBundle.strEnvLine("SETUP", "demo")
                + SetupBundle.strEnvLine("CANTON_JAR", STR_JAR_CANTON)
                + SetupBundle.strEnvLine("OIDC_JAR", "")
                + SetupBundle.strEnvLine("SCRIBE_JAR", ""));
        Path fileJava = write(dirInstall.resolve("java/bin/java"),
                "#!/usr/bin/env bash\nprintf '%s\\n' \"$@\"\n");
        Files.setPosixFilePermissions(fileJava, PosixFilePermissions.fromString("rwx------"));
        unpackJars("new", "raposza-labnet-2.jar", "other-1.jar");
    }


    @Test
    void theJvmGetsATemporaryDirectoryOfTheInstallsOwn() throws Exception {
        List<String> lstArg = lstStart();

        Path dirTmpJvm = dirInstall.resolve("run/tmp");
        assertTrue(lstArg.contains("-Djava.io.tmpdir=" + dirTmpJvm), lstArg.toString());
        assertTrue(lstArg.contains("com.raposza.labnet.SetupRunner"), lstArg.toString());
        assertEquals("rwx------",
                PosixFilePermissions.toString(Files.getPosixFilePermissions(dirTmpJvm)));
    }


    @Test
    void theJvmLoadsTheJarsOfItsOwnBundleOnly() throws Exception {
        // An older bundle's jar is still there; two jars of one name are both packed.
        write(dirInstall.resolve("lib/raposza-labnet-1.jar"), "old");
        write(dirTmp.resolve("second/other-1.jar"), "second");
        unpack(dirTmp.resolve("new/raposza-labnet-2.jar") + File.pathSeparator
                + dirTmp.resolve("new/other-1.jar") + File.pathSeparator
                + dirTmp.resolve("second/other-1.jar"));

        List<String> lstArg = lstStart();

        Path dirLib = dirInstall.resolve("lib");
        assertEquals(dirLib.resolve("raposza-labnet-2.jar") + ":" + dirLib.resolve("other-1.jar")
                + ":" + dirLib.resolve("1-other-1.jar"), lstArg.get(lstArg.indexOf("-cp") + 1));
        assertEquals("second", Files.readString(dirLib.resolve("1-other-1.jar")));
        assertTrue(Files.exists(dirLib.resolve("raposza-labnet-1.jar")));
    }


    @Test
    void theSetupRunsOnTheCantonOfItsOwnBundle() throws Exception {
        Path dirImage = dirInstall.resolve("canton-image");
        Path fileJar = write(dirImage.resolve(STR_JAR_CANTON), "new");
        // By its name the older one is the higher.
        Path fileJarOld = write(dirImage.resolve("canton-open-source-3.9.0.jar"), "old");
        assertEquals(fileJarOld.toAbsolutePath().normalize(),
                new CantonImage(dirImage, null).fileJar());

        List<String> lstArg = lstStart();

        assertEquals(fileJar.toString(), lstArg.get(lstArg.indexOf("--canton-jar") + 1));
    }


    /** Runs the script and returns what it gave Java, one argument an entry. */
    private List<String> lstStart() throws Exception {
        Process process = new ProcessBuilder("bash",
                dirInstall.resolve("bin/start.sh").toString()).redirectErrorStream(true).start();
        String strOut = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        assertEquals(0, process.waitFor(), strOut);
        return strOut.lines().toList();
    }


    private void unpackJars(String strDir, String... arrJar) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String strJar : arrJar) {
            sb.append(sb.isEmpty() ? "" : File.pathSeparator)
                    .append(write(dirTmp.resolve(strDir).resolve(strJar), strJar));
        }
        unpack(sb.toString());
    }


    /** Packs a classpath as a bundle does and unpacks it over the install. */
    private void unpack(String strClasspath) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (TarOut tar = new TarOut(bytes)) {
            new SetupBundle(tar, "labnet-demo", strLine -> {
            }).classpath(strClasspath, 1000L);
        }
        SetupBundlePathsTest.cntUnpack(bytes.toByteArray(), dirTmp);
    }


    private static String strScript() throws IOException {
        try (InputStream in = SetupBundle.class.getResourceAsStream("bundle/start.sh")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }


    private static Path write(Path file, String strText) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, strText);
    }
}
