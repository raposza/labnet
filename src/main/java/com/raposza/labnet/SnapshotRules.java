// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.runtime.install.Edition;
import com.raposza.runtime.install.VersionId;

import java.util.List;
import java.util.Properties;

/**
 * What a snapshot may be called, and when one may be started on.
 *
 * These are the two questions the snapshot list exists to answer and they had
 * no answer reachable without a display: the name rule was inside the Save
 * button's handler and the compatibility rule inside a method that read a
 * `JList` selection. Both are decisions about DATA - a string, and two property
 * sets - and neither needs a window to be right or wrong.
 *
 * WHAT STAYED IN THE WINDOW is everything that is not a decision: the list, the
 * popup menu, the stop that a save has to happen after, and the milestones. A
 * pane that owned those as well would have needed the form, the service and
 * `stopThen`, which is the lifecycle cluster and a different piece of work.
 *
 * MOVED HERE FROM RAPOSZA TECH, 2026-12-16 - his decisions 7 and 8 of
 * 2026-12-15. `propsOfForm` and `propsOfRun` take Tech's `CantonInstallation`
 * and stay in Tech; what they write is the same keys with
 * {@link #STR_PREFIX_NONE} as the prefix. {@link #strKeyOfSetup} and
 * {@link #propsOfSetup} are new, for a setup.
 *
 * Author Claude/bentzn
 * Moved 2026-12-16T13:29:17Z
 */
public final class SnapshotRules {

    /**
     * The database prefix every snapshot records: none. Tech's
     * `SandboxStack.STR_DEFAULT_PREFIX`, which is the same empty text.
     */
    public static final String STR_PREFIX_NONE = "";

    private SnapshotRules() {
    }


    /**
     * @param strName the name as the operator typed it, already trimmed
     * @param lstExisting the names already taken
     * @return why it is refused, or null when it is acceptable
     */
    public static String strRefusalOfName(String strName, List<String> lstExisting) {
        try {
            Snapshots.requireName(strName);
        }
        catch (RuntimeException ex) {
            return ex.getMessage();
        }
        if (lstExisting != null && lstExisting.contains(strName))
            return "there is already a snapshot called " + strName;
        return null;
    }


    /**
     * What a snapshot of the LocalNetND topology records.
     *
     * THE FORM HOLDS NO CantonInstallation THERE - the version box lists Splice
     * bundles as Strings, so `selected()` is always null and the Canton the
     * three participants run inside has to be passed in. That is A-35 (b): the
     * founding snapshot recorded an empty Canton version because nobody did.
     *
     * @param strBundle the Splice bundle version; never null
     * @param version the Canton the participants run inside; never null
     * @param edition its edition, or null for unknown
     * @param nPortFirst the lowest port of the block
     * @param nPortPostgres the embedded cluster's port
     * @return the properties
     */
    public static Properties propsOfLocalNetForm(String strBundle, VersionId version,
            Edition edition, int nPortFirst, int nPortPostgres) {
        Properties props = new Properties();
        props.setProperty(Snapshots.STR_KEY_CANTON, String.valueOf(version));
        Edition editionHere = edition == null ? Edition.UNKNOWN : edition;
        props.setProperty(Snapshots.STR_KEY_EDITION, editionHere.name());
        props.setProperty(Snapshots.STR_KEY_PREFIX, STR_PREFIX_NONE);
        props.setProperty(Snapshots.STR_KEY_SPLICE, strBundle == null ? "" : strBundle);
        props.setProperty(Snapshots.STR_KEY_PORTS, nPortFirst + "-" + nPortPostgres);
        return props;
    }


    /**
     * The same, as a RUN records it. PQS is empty on this topology - no scribe
     * runs against a LocalNetND participant - and the row is written anyway so
     * the two topologies' files read alike.
     *
     * @param strBundle the Splice bundle version; never null
     * @param version the Canton the participants run inside; never null
     * @param edition its edition, or null for unknown
     * @param nPortFirst the lowest port of the block
     * @param nPortPostgres the embedded cluster's port
     * @return the properties
     */
    public static Properties propsOfLocalNetRun(String strBundle, VersionId version,
            Edition edition, int nPortFirst, int nPortPostgres) {
        Properties props = propsOfLocalNetForm(strBundle, version, edition, nPortFirst,
                nPortPostgres);
        props.setProperty(Snapshots.STR_KEY_PQS, "");
        return props;
    }


    /**
     * WHAT A SETUP'S STORE IS NAMED BY: the setup, and the three things a
     * LocalNetND cluster belongs to - the Splice bundle, the Canton and the
     * port block. A setup's units are part of its name's meaning: a file
     * that changes its units under the same name founds another network in
     * the same run directory, and {@link #strDisagreement} then refuses the
     * old snapshots by their recorded units.
     *
     * @param strSetup the setup's name; never null or empty
     * @param strBundle the Splice bundle version; never null or empty
     * @param strCanton the Canton the participants run inside, as its jar
     *        names it, or null when it does not say
     * @param nPortFirst the lowest port of the block
     * @param nPortPostgres the embedded cluster's port
     * @return the key
     */
    public static String strKeyOfSetup(String strSetup, String strBundle, String strCanton,
            int nPortFirst, int nPortPostgres) {
        if (strSetup == null || strSetup.isEmpty())
            throw new IllegalArgumentException("a setup's name is required");
        if (strBundle == null || strBundle.isEmpty())
            throw new IllegalArgumentException("a Splice bundle version is required");
        return strSetup + "_splice" + strBundle + "_canton"
                + (strCanton == null || strCanton.isEmpty() ? "unknown" : strCanton)
                + "_p" + nPortFirst + "-" + nPortPostgres;
    }


    /**
     * What a setup's snapshot records: the rows a LocalNetND snapshot has,
     * and beside them the setup's name, its participants and which units
     * run PQS - the cluster holds a database per one.
     *
     * @param strSetup the setup's name
     * @param strBundle the Splice bundle version
     * @param strCanton the Canton the participants run inside, or null
     * @param lstRole the participants, `sv` first, blanks as they stand
     * @param lstUnitPqs the units that run PQS
     * @param nPortFirst the lowest port of the block
     * @param nPortPostgres the embedded cluster's port
     * @return the properties
     */
    public static Properties propsOfSetup(String strSetup, String strBundle, String strCanton,
            List<String> lstRole, List<String> lstUnitPqs, int nPortFirst, int nPortPostgres) {
        Properties props = new Properties();
        props.setProperty(Snapshots.STR_KEY_CANTON, strCanton == null ? "" : strCanton);
        props.setProperty(Snapshots.STR_KEY_EDITION, Edition.OPEN_SOURCE.name());
        props.setProperty(Snapshots.STR_KEY_PREFIX, STR_PREFIX_NONE);
        props.setProperty(Snapshots.STR_KEY_SPLICE, strBundle == null ? "" : strBundle);
        props.setProperty(Snapshots.STR_KEY_PORTS, nPortFirst + "-" + nPortPostgres);
        props.setProperty(Snapshots.STR_KEY_PQS, String.join(",", lstUnitPqs));
        props.setProperty(STR_KEY_SETUP, strSetup == null ? "" : strSetup);
        props.setProperty(STR_KEY_PARTICIPANTS, String.join(",", lstRole));
        return props;
    }


    /** A setup's snapshot: the setup's name. */
    public static final String STR_KEY_SETUP = "setup.name";

    /** A setup's snapshot: its participants by position, comma separated. */
    public static final String STR_KEY_PARTICIPANTS = "setup.participants";


    /**
     * Whether a snapshot can be started on as things stand.
     *
     * THE CANTON KEY IS CHECKED THOUGH THE ROOTS ARE PER VERSION. The directory
     * name says which version a snapshot belongs to and this says the same
     * thing from inside the file; they can only disagree when a directory has
     * been moved between roots by hand, which is exactly the migration this
     * application does not do.
     *
     * THE PQS VERSION IS NOT CHECKED. Its database carries one name on every
     * version, so a restored snapshot hands whatever scribe now runs the schema
     * the snapshot's scribe wrote, and scribe migrates it or refuses it. Canton
     * reading a store another version wrote is the case that has to be refused
     * here.
     *
     * @param propsWas what the snapshot recorded
     * @param propsNow what the form asks for
     * @return what disagrees, one per line, or null when nothing does
     */
    public static String strDisagreement(Properties propsWas, Properties propsNow) {
        StringBuilder sb = new StringBuilder();
        differ(sb, propsWas, propsNow, Snapshots.STR_KEY_CANTON, "Canton version");
        differ(sb, propsWas, propsNow, Snapshots.STR_KEY_EDITION, "edition");
        differ(sb, propsWas, propsNow, Snapshots.STR_KEY_PREFIX, "database prefix");
        // LOCALNETND'S OWN. Absent on both sides of a Sandbox pair, where it
        // reads "" and disagrees with nothing.
        differ(sb, propsWas, propsNow, Snapshots.STR_KEY_SPLICE, "Splice bundle");
        // BOTH TOPOLOGIES SINCE D-852. A Sandbox snapshot taken before it
        // carries no block and is REFUSED - operator decision, 2026-09-25 -
        // because nothing on disk says which block wrote it, and the one this
        // was measured on was the pre-D-817 22010.
        differ(sb, propsWas, propsNow, Snapshots.STR_KEY_PORTS, "port block");
        // A SETUP'S OWN. Absent on both sides of every other pair.
        differ(sb, propsWas, propsNow, STR_KEY_SETUP, "setup");
        differ(sb, propsWas, propsNow, STR_KEY_PARTICIPANTS, "participants");
        return sb.length() == 0 ? null : sb.toString();
    }


    private static void differ(StringBuilder sb, Properties propsWas,
            Properties propsNow, String strKey, String strWhat) {
        String strWas = propsWas.getProperty(strKey, "");
        String strNow = propsNow.getProperty(strKey, "");
        if (!strWas.equals(strNow))
            sb.append(strWhat).append(": ").append(strWas).append(" -> ").append(strNow)
                    .append("\n");
    }

}
