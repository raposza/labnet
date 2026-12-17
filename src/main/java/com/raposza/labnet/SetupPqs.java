// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.labnet.pqs.PqsInstallations;
import com.raposza.labnet.pqs.PqsSpec;
import com.raposza.labnet.pqs.ScribeProcess;
import com.raposza.runtime.db.PostgresCoordinates;

import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A unit's PQS: what it connects to, where it writes and which binary runs -
 * his decision 1 of 2026-12-15, PQS optional per unit (`units[].pqs`).
 *
 * ONE SCRIBE PER UNIT, on the unit's own participant. Raposza Tech's
 * `LocalNetPqs` ran one for the whole stack, on app-provider; a setup's
 * units replace app-provider and app-user, and each that asks for PQS gets
 * its own.
 *
 * <pre>
 *   database   pqs_&lt;unit&gt;, hyphens as underscores, on the stack's own cluster
 *   schema     pqs, scribe's default here ({@link ScribeProcess#STR_DEFAULT_SCHEMA})
 *   health     slot 6 of the unit's participant block: its ledger port + 6
 *   log        apps/pqs-&lt;unit&gt;/app.log under the run directory
 * </pre>
 *
 * THE BINARY IS RESOLVED FROM THE STOCK CANTON'S LINE, as Tech resolves it:
 * PQS pairs `major.minor` with Canton and nothing else. The line is read off
 * the jar's name, `canton-open-source-&lt;version&gt;.jar`. Where this machine has
 * no scribe for the line, {@link PqsSpec#resolveForLine} gives the mock,
 * which makes the database and a table of its own and streams nothing.
 *
 * THE CREDENTIAL IS THE BUNDLE'S OWN: an HS256 token for
 * {@link #STR_USER_LEDGER}, the user Canton creates on every participant
 * and the one Tech has scribe speak as. It carries no expiry, as every
 * token of {@link LocalNetToken}, so nothing has to renew it.
 *
 * AN APP SERVER READS IT with `raposza.unit.pqs.jdbc-url`, `.user` and
 * `.password` - format 2, section 3. The url names the schema as
 * `currentSchema`, because the format has no property for it.
 *
 * MEASURED on Splice 0.11.0 with Canton 3.8.1, his runs of 2026-12-16
 * 13:47 and 14:50: scribe 3.8.0 starts on a unit's participant as
 * {@link #STR_USER_LEDGER} and reports ready, also after a snapshot was
 * taken and reset to, and on a second port block. NOT MEASURED: an app
 * reading its database, and whether that user reads every party there. No
 * gate starts a stack.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T13:18:42Z, the longest unit name 2026-12-17T06:21:08Z
 */
public final class SetupPqs {

    /** A unit's PQS among the setup's processes: this, then the unit's name. */
    public static final String STR_PREFIX_NAME = "pqs-";

    /** A unit's PQS database: this, then the unit's name with underscores. */
    public static final String STR_PREFIX_DATABASE = "pqs_";

    /**
     * The most characters the name of a unit that runs PQS may have: what
     * {@link PqsSpec#N_PREFIX_MAX} leaves after {@link #STR_PREFIX_DATABASE}.
     * {@link SetupDescription} refuses a longer one where the file is read -
     * ticket labnet-4.
     */
    public static final int N_NAME_UNIT_MAX =
            PqsSpec.N_PREFIX_MAX - STR_PREFIX_DATABASE.length();

    /** Canton's own user, on every participant; what scribe speaks as. */
    public static final String STR_USER_LEDGER = "participant_admin";

    /** Scribe's health server, counted from the unit's ledger port. */
    public static final int N_OFFSET_HEALTH = 6;

    private static final Pattern PAT_JAR_CANTON =
            Pattern.compile("canton-open-source-(\\d+)\\.(\\d+)\\..*\\.jar");

    private SetupPqs() {
    }


    /**
     * @param strUnit a unit's name
     * @return its PQS's name among the setup's processes
     */
    public static String strName(String strUnit) {
        return STR_PREFIX_NAME + strUnit;
    }


    /**
     * @param strUnit a unit's name
     * @return the database its PQS writes into
     */
    public static String strDatabase(String strUnit) {
        return STR_PREFIX_DATABASE + strUnit.replace('-', '_');
    }


    /**
     * @param fileJarCanton the stock Canton jar the participants run in
     * @return its minor line, such as "3.8", or null when the jar's name
     *         does not say
     */
    public static String strCantonLine(Path fileJarCanton) {
        Path fileName = fileJarCanton == null ? null : fileJarCanton.getFileName();
        if (fileName == null)
            return null;
        Matcher matcher = PAT_JAR_CANTON.matcher(fileName.toString());
        return matcher.matches() ? matcher.group(1) + "." + matcher.group(2) : null;
    }


    /**
     * @param ports the stack's port block
     * @param strUnit a unit's name
     * @return where its scribe's health server listens
     */
    public static int nPortHealth(LocalNetPorts ports, String strUnit) {
        return ports.nPortLedger(strUnit) + N_OFFSET_HEALTH;
    }


    /**
     * @param nPortPostgres the stack's PostgreSQL port
     * @param strUnit a unit's name
     * @return what its app servers get as `raposza.unit.pqs.jdbc-url`
     */
    public static String strUrlJdbc(int nPortPostgres, String strUnit) {
        return "jdbc:postgresql://" + LocalNetRunner.STR_HOST + ":" + nPortPostgres + "/"
                + strDatabase(strUnit) + "?currentSchema=" + ScribeProcess.STR_DEFAULT_SCHEMA;
    }


    /**
     * @param strCantonLine the stock Canton's minor line, or null
     * @param strUnit a unit's name
     * @return the spec on this machine's own installations
     */
    public static PqsSpec spec(String strCantonLine, String strUnit) {
        return spec(strCantonLine, strUnit, PqsInstallations.ofDefaults());
    }


    /**
     * @param strCantonLine the stock Canton's minor line, or null
     * @param strUnit a unit's name
     * @param installations where to look for scribe
     * @return the spec: real where a scribe is there for that line and the
     *         mock where none is, writing to the unit's database, with the
     *         bundle's token for {@link #STR_USER_LEDGER}
     */
    public static PqsSpec spec(String strCantonLine, String strUnit,
            PqsInstallations installations) {
        return PqsSpec.resolveForLine(strCantonLine, installations)
                .withPrefix(strDatabase(strUnit))
                .withToken(LocalNetToken.mint(STR_USER_LEDGER, LocalNetToken.STR_AUDIENCE));
    }


    /**
     * @param spec what to run
     * @param ports the stack's port block
     * @param strUnit the unit whose participant scribe reads
     * @param dirWork where scribe runs
     * @return the process, NOT started; its database has to be there
     */
    public static ScribeProcess process(PqsSpec spec, LocalNetPorts ports, String strUnit,
            Path dirWork) {
        PostgresCoordinates pgTarget = new PostgresCoordinates(LocalNetRunner.STR_HOST,
                ports.nPortPostgres(), spec.databaseName(), LocalNetSpec.STR_DB_USER,
                LocalNetSpec.STR_DB_PASSWORD);
        return ScribeProcess.of(spec, pgTarget, LocalNetRunner.STR_HOST,
                ports.nPortLedger(strUnit), dirWork, nPortHealth(ports, strUnit));
    }
}
