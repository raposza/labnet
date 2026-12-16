// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A secret's reference, resolved from the setup's file.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T18:43:17Z
 */
class SetupSecretsTest {

    @TempDir
    Path dirTmp;


    @Test
    void thePropertyNameBecomesTheVariable() {
        assertEquals("RAPOSZA_UNIT_OIDC_CLIENT_SECRET",
                SetupSecrets.strEnvName("raposza.unit.oidc.client-secret"));
    }


    @Test
    void aReferenceIsResolvedFromTheFile() throws IOException {
        Path file = dirTmp.resolve("pontes.properties");
        Files.writeString(file, "intermediary/some-secret=s3cr3t\n");

        Map<String, String> mapEnv = SetupSecrets.mapEnv(file, "intermediary",
                Map.of("some.app.secret", "intermediary/some-secret"));

        assertEquals(Map.of("SOME_APP_SECRET", "s3cr3t"), mapEnv);
    }


    @Test
    void aReferenceTheFileDoesNotHaveIsRefused() throws IOException {
        Path file = dirTmp.resolve("pontes.properties");
        Files.writeString(file, "intermediary/other=s3cr3t\n");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> SetupSecrets.mapEnv(file, "intermediary",
                        Map.of("some.app.secret", "intermediary/some-secret")));

        assertTrue(ex.getMessage().contains("intermediary/some-secret"), ex.getMessage());
        assertFalse(ex.getMessage().contains("s3cr3t"), ex.getMessage());
    }


    @Test
    void noSecretNeedsNoFile() {
        assertTrue(SetupSecrets.mapEnv(dirTmp.resolve("absent.properties"), "pontes-mock",
                Map.of()).isEmpty());
    }
}
