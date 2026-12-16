// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.raposza.runtime.install.Edition;
import com.raposza.runtime.install.VersionId;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;

/**
 * What a LocalNetND snapshot records, and when it may be started on.
 *
 * THE KEY IS THREE THINGS THERE, not one. A Sandbox cluster was written by one
 * Canton; a LocalNetND cluster was written by a Splice BUNDLE and a Canton JAR,
 * and Canton's topology state names the ports it was founded on - `Founding`'s
 * type comment, and `exploration_2026-09-21_post_close.md` C2. A restore that
 * checked only the Canton would hand a participant a store another generation
 * wrote, which it discovers some way into a start as a failure about topology.
 *
 * MOVED HERE FROM RAPOSZA TECH, 2026-12-16. The two cases that need Tech's
 * `propsOfForm` and `VersionKey` stay there; a setup's cases are new.
 *
 * Author Claude/bentzn
 */
class SnapshotRulesLocalNetTest {

    private static final VersionId VERSION = VersionId.parse("3.5.13");

    private static final VersionId VERSION_OTHER = VersionId.parse("3.5.14");


    @Test
    void theSpliceBundleAndThePortsAreRecorded() {
        Properties props = SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION,
                Edition.OPEN_SOURCE, 30010, 32101);

        assertEquals("0.8.1", props.getProperty(Snapshots.STR_KEY_SPLICE));
        assertEquals("30010-32101", props.getProperty(Snapshots.STR_KEY_PORTS));
        assertEquals("3.5.13", props.getProperty(Snapshots.STR_KEY_CANTON));
        assertEquals("OPEN_SOURCE", props.getProperty(Snapshots.STR_KEY_EDITION));
    }


    /**
     * A-35 (b): `propsOfRun` read `form.selected()`, which is ALWAYS null on
     * this topology, so the founding snapshot recorded an empty Canton version.
     * Harmless while the key carried the discriminators; not harmless the
     * moment `strDisagreement` compares them.
     */
    @Test
    void theCantonVersionIsNotEmptyOnThisTopology() {
        Properties props = SnapshotRules.propsOfLocalNetRun("0.8.1", VERSION,
                Edition.OPEN_SOURCE, 30010, 32101);

        assertTrue(!props.getProperty(Snapshots.STR_KEY_CANTON).isEmpty());
    }


    @Test
    void anAgreeingPairIsNotRefused() {
        assertNull(SnapshotRules.strDisagreement(
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION, Edition.OPEN_SOURCE,
                        30010, 32101),
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION, Edition.OPEN_SOURCE,
                        30010, 32101)));
    }


    @Test
    void anotherSpliceBundleIsRefusedAndSaysBoth() {
        String strWhy = SnapshotRules.strDisagreement(
                SnapshotRules.propsOfLocalNetForm("0.7.4", VERSION, Edition.OPEN_SOURCE,
                        30010, 32101),
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION, Edition.OPEN_SOURCE,
                        30010, 32101));

        assertNotNull(strWhy);
        assertTrue(strWhy.contains("0.7.4") && strWhy.contains("0.8.1"), strWhy);
    }


    @Test
    void anotherCantonOrAnotherPortBlockIsRefused() {
        assertNotNull(SnapshotRules.strDisagreement(
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION, Edition.OPEN_SOURCE,
                        30010, 32101),
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION_OTHER, Edition.OPEN_SOURCE,
                        30010, 32101)));
        assertNotNull(SnapshotRules.strDisagreement(
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION, Edition.OPEN_SOURCE,
                        30010, 32101),
                SnapshotRules.propsOfLocalNetForm("0.8.1", VERSION, Edition.OPEN_SOURCE,
                        23010, 32101)));
    }


    /**
     * THE ROOTS ARE SIBLINGS AND CANNOT COLLIDE: `localnet`, `setup` and
     * `founding` are names no version key can take, because a version key
     * always begins with a version.
     */
    @Test
    void theLocalNetAndSetupRootsAreBesideThePerVersionOnes() {
        String strKey = "splice0.8.1_3.5.13-open_source_p22010-32101";

        Snapshots snapLocalNet = Snapshots.ofLocalNet(strKey);
        Snapshots snapSetup = Snapshots.ofSetup("pontes_splice0.11.0_canton3.8.1_p30010-32101");

        assertEquals(Snapshots.dirRootAll().resolve(Snapshots.STR_DIR_LOCALNET)
                .resolve(Snapshots.strEncode(strKey)).toAbsolutePath().normalize(),
                snapLocalNet.dirRoot());
        assertTrue(snapSetup.dirRoot().startsWith(Snapshots.dirRootAll()
                .resolve(Snapshots.STR_DIR_SETUP).toAbsolutePath().normalize()),
                snapSetup.dirRoot().toString());
        assertEquals(Snapshots.dirRootAll().resolve("3.5.13-open_source").toAbsolutePath()
                .normalize(), Snapshots.ofRoot("3.5.13-open_source").dirRoot());
    }


    @Test
    void aSetupsSnapshotRecordsItsNameParticipantsAndPqs() {
        Properties props = SnapshotRules.propsOfSetup("pontes", "0.11.0", "3.8.1",
                List.of("sv", "seller", "buyer", "intermediary"), List.of("intermediary"), 30010,
                32101);

        assertEquals("pontes", props.getProperty(SnapshotRules.STR_KEY_SETUP));
        assertEquals("sv,seller,buyer,intermediary",
                props.getProperty(SnapshotRules.STR_KEY_PARTICIPANTS));
        assertEquals("intermediary", props.getProperty(Snapshots.STR_KEY_PQS));
        assertEquals("0.11.0", props.getProperty(Snapshots.STR_KEY_SPLICE));
        assertEquals("3.8.1", props.getProperty(Snapshots.STR_KEY_CANTON));
        assertEquals("30010-32101", props.getProperty(Snapshots.STR_KEY_PORTS));
        assertEquals("pontes_splice0.11.0_canton3.8.1_p30010-32101",
                SnapshotRules.strKeyOfSetup("pontes", "0.11.0", "3.8.1", 30010, 32101));
    }


    @Test
    void aSetupWithOtherParticipantsIsRefused() {
        String strWhy = SnapshotRules.strDisagreement(
                SnapshotRules.propsOfSetup("pontes", "0.11.0", "3.8.1",
                        List.of("sv", "seller", "buyer"), List.of(), 30010, 32101),
                SnapshotRules.propsOfSetup("pontes", "0.11.0", "3.8.1",
                        List.of("sv", "seller", "buyer", "intermediary"), List.of(), 30010,
                        32101));

        assertNotNull(strWhy);
        assertTrue(strWhy.contains("participants"), strWhy);
        // WHICH UNITS RUN PQS IS RECORDED, NOT COMPARED: a database that is
        // there and not read costs nothing, and one that is missing is made.
        assertNull(SnapshotRules.strDisagreement(
                SnapshotRules.propsOfSetup("pontes", "0.11.0", "3.8.1", List.of("sv", "seller"),
                        List.of(), 30010, 32101),
                SnapshotRules.propsOfSetup("pontes", "0.11.0", "3.8.1", List.of("sv", "seller"),
                        List.of("seller"), 30010, 32101)));
    }

}
