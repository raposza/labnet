// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * What a setup's snapshot is named by and how a refusal reads: the two
 * pieces of {@link SetupRunner}'s snapshot cycle that need no network.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T13:35:15Z
 */
class SetupRunnerSnapshotTest {

    @Test
    void theCantonVersionIsTheWholeOneOfTheJarsName() {
        assertEquals("3.8.1", SetupRunner.strCantonVersion(
                Path.of("/x/lib/canton-open-source-3.8.1.jar")));
        assertEquals("3.5.0-snapshot.20260101", SetupRunner.strCantonVersion(
                Path.of("canton-open-source-3.5.0-snapshot.20260101.jar")));
        assertNull(SetupRunner.strCantonVersion(Path.of("/x/splice-node.jar")));
        assertNull(SetupRunner.strCantonVersion(null));
    }


    /** ONE DESCRIPTION FILE SERVES SEVERAL INSTALLS: the domain is the start's. */
    @Test
    void theWebDomainOfAStartReplacesTheFilesAndNothingElse() {
        SetupDescription setup = new SetupDescription(Path.of("/x/pontes.labnet.json"),
                "pontes", "0.11.0", "pontes.localhost", "raposza-oidc", List.of(), List.of());

        SetupDescription setupOn = SetupRunner.setupOn(setup, "*.Demo.Corp.Local");

        assertEquals("demo.corp.local", setupOn.strDomainWeb());
        assertEquals("pontes", setupOn.strName());
        assertEquals(setup.file(), setupOn.file());
        assertEquals(setup, SetupRunner.setupOn(setup, null));
        assertEquals(setup, SetupRunner.setupOn(setup, " "));
        assertThrows(IllegalArgumentException.class,
                () -> SetupRunner.setupOn(setup, "not a domain"));
    }


    @Test
    void aRefusalOfSeveralLinesIsReadOnOne() {
        assertEquals("Canton version: 3.8.0 -> 3.8.1; participants: sv,a -> sv,a,b",
                SetupRunner.strOneLine("Canton version: 3.8.0 -> 3.8.1\n"
                        + "participants: sv,a -> sv,a,b\n"));
        assertNull(SetupRunner.strOneLine(null));
    }
}
