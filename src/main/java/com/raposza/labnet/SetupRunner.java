// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.labnet.pqs.PqsSpec;
import com.raposza.labnet.pqs.ScribeProcess;
import com.raposza.runtime.lifecycle.StackService_i;
import com.raposza.runtime.process.AppSpec;
import com.raposza.runtime.process.AppSupervisor;
import com.raposza.runtime.process.JarApp;
import com.raposza.runtime.process.ProcessException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A whole setup from its description file, with one command: the units as the
 * network's participants, the standalone apps and the units' app servers as
 * supervised processes, and every web front behind one entry point.
 *
 * THE ORDER IS THE FORMAT'S: the participants ({@link LocalNetRunner}), the
 * standalone apps in the order their links require, the units' app servers
 * (`AppSupervisor` of raposza-runtime, which settles the order and refuses a
 * cycle), the web fronts ({@link LocalNetWeb} on {@link SetupPorts#nPortEntry}).
 * It stops in the reverse.
 *
 * WHAT AN APP IS WIRED WITH is section 3 of the format, the same names at
 * every stage: `server.port` and `server.address`, `raposza.unit.*` for a
 * unit's app server, one `raposza.link.<name>.url` per link, then the file's
 * own `settings`. Where a setting has the name of a wired property, the wired
 * one wins: where an app listens is the stage's to choose.
 *
 * WHAT THE APPS FIND WHEN THEY START, the provider up before the network:
 * the setup's identity provider ({@link SetupIdentity}, Raposza OIDC as one
 * more supervised jar, when `identity.provider` names it and a unit has
 * users or an app server), then per unit its DARs uploaded in order and its
 * users created on its participant ({@link SetupLedger}) and at the
 * provider, and one confidential client per app server, named as the app.
 * An app server gets `raposza.unit.oidc.issuer`, `.audience` and
 * `.client-id` as properties and its client secret, made for each start, in
 * the environment as `RAPOSZA_UNIT_OIDC_CLIENT_SECRET`. The audience is ONE
 * for the setup, {@link SetupIdentity#strAudience}: what every participant's
 * second verifier demands.
 *
 * AN APP SERVER'S OWN LEDGER USER, format 2, section 8: named as the app and
 * as its client, on the party of `apps[].user`, with the rights to act and
 * read as it. `raposza.unit.ledger.user` carries that name.
 *
 * ONE APP ON ITS OWN, format 2: while the setup is up it reads its standard
 * input, one command a line - `status`, `start <app>`, `stop <app>`,
 * `restart <app>` - and the other apps and the participants keep running.
 * What calls a stopped app sees it gone and back.
 *
 * THE SAME OVER HTTP, {@link SetupControl}: the control interface and its
 * page, on loopback and behind the entry point as `labnet.<web.domain>`.
 *
 * A PERSON SIGNS IN FROM ANY MACHINE - ticket labnet-28, format 2, section 3:
 * the provider's sign-in and sign-out are behind the entry point as
 * `oidc.<web.domain>` ({@link #vhostIdentity}). An app server gets that
 * address as `raposza.unit.oidc.browser-url`, and as
 * `raposza.unit.oidc.redirect-url` where its own sign-in returns, which is
 * registered at the provider. The issuer stays the loopback address. NOT RUN
 * yet with the provider itself behind the entry point.
 *
 * SPLICE'S OWN PAGES STAND BEHIND THE ENTRY POINT TOO - his decision 6 of
 * 2026-12-15, one address for everything web: each participant's wallet
 * and name service, the SV and scan pages and the JSON Ledger API hosts,
 * under the names they have on their own ports, which they keep. A host is
 * served once: a front's name comes first, and of the names several
 * participants share (`canton`, `json-ledger-api`, the upstream `wallet`
 * and `ans`) the first participant's is the one behind the entry point.
 *
 * THE PARTICIPANTS VERIFY THE PROVIDER'S TOKENS BESIDE THE BUNDLE'S HS256
 * ONES ({@link LocalNetAuth#ofJwksParticipants}) when the setup runs its
 * provider: an app server signs in there with its client and calls its
 * participant with that token. The splice apps and the bundle's pages keep
 * the bundle's own tokens. So the provider is started BEFORE the network,
 * between the wipe of a `--fresh` start and PostgreSQL: a participant finds
 * its key set answering. MEASURED on Splice 0.11.0 with Canton 3.8.1, his
 * run of 2026-12-16 12:56 at commit b98524ed: three app servers each read
 * their own user, the ledger end and their party's contracts with the
 * provider's token, and the bundle's own token kept working beside it.
 *
 * A UNIT WITH `pqs` TRUE GETS ITS OWN PQS ({@link SetupPqs}): scribe on the
 * unit's participant, started after its DARs and users and before the apps,
 * as the format orders it, and stopped after them. Its app servers get
 * `raposza.unit.pqs.jdbc-url`, `.user` and `.password`; a unit without PQS
 * gets none of the three.
 *
 * WHERE A SETUP RUNS IS THE INSTALL'S, {@link SetupInstall}: with
 * `--install` and a settings file, the web domain, the address the pages
 * listen on and the three port blocks are read from it, and the file is
 * written with the defaults, and the user told where, when it is not there.
 * Two installs with different blocks run on one machine at the same time.
 *
 * SNAPSHOTS - his decisions 7 and 8 of 2026-12-15: the raw copy of the
 * stopped cluster ({@link Snapshots}), taken and reset to while the setup
 * stays up. The apps, the units' PQS and the network stop; the entry point,
 * the control interface and the identity provider keep running; the cluster
 * is copied; a NEW {@link LocalNetRunner} starts on it, because a stopped
 * one does not start again; the units are prepared as at a start and every
 * app is started, also one that was stopped on its own before. A setup's
 * snapshots are its own, {@link Snapshots#ofSetup}, and one that another
 * Splice, Canton, port block or set of participants wrote is not reset to.
 * One cycle at a time, and no app is started or stopped meanwhile. MEASURED
 * on his workstation, 2026-12-16 13:48 at commit 0d70af12: a snapshot saved,
 * reset to and deleted through the control interface, the three app servers
 * answering after each cycle. NOT MEASURED: a cycle on another port block
 * than the default, and a reset to a snapshot of another start's ledger.
 *
 * RESET TO FRESH AND THE INIT FILE - decision 24 of 2026-12-17: a reset to
 * fresh is a snapshot cycle whose copy is a delete of the cluster, so the
 * start that follows founds a new network on the same units, DARs and
 * users. An init file ({@link SetupInit}) is loaded into a fresh network
 * while it runs, by {@link SetupInitLoader}; the parties and users of a
 * running one are written out as one. One of the three at a time, and
 * never during a snapshot cycle. NOT MEASURED on Canton 3.8.1.
 *
 * A `fallback` other than `index.html` is refused: `LocalNetWeb` serves
 * that one file for an unknown path and no other.
 *
 * EVERYTHING AN APP PRINTS goes to `apps/<name>/app.log` under the run
 * directory, which is also the directory the app runs in.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T18:50:57Z, the identity provider, users and DARs
 * 2026-12-16T06:24:47Z, format 2 and one app on its own 2026-12-16T06:35:41Z,
 * the provider's tokens on the participants and an app's own ledger user
 * 2026-12-16T12:40:29Z, reset to fresh and the init file 2026-12-17T07:43:39Z,
 * a person's sign-in 2026-12-23T20:33:11Z
 */
public final class SetupRunner implements AutoCloseable {

    /** What the apps listen on and are dialled on. */
    public static final String STR_HOST = LocalNetRunner.STR_HOST;

    /** Under the run directory: one directory per app. */
    public static final String STR_DIR_APPS = "apps";

    public static final String STR_FILE_LOG_APP = "app.log";

    public static final String STR_FILE_LOG_ENTRY = "entry.log";

    /**
     * A setup's default run directory is `setup-<name>` beside LabNet's own
     * `native-localnet`: a network founded on a setup's unit names is not the
     * stock topology's and must never share its directory.
     */
    public static final String STR_PREFIX_RUN = "setup-";

    public static final String STR_FALLBACK = "index.html";

    /** What a running setup reads from its standard input. */
    public static final String STR_COMMANDS =
            "commands: status | start <app> | stop <app> | restart <app> | snapshots"
                    + " | snapshot save <name> | snapshot restore <name>"
                    + " | snapshot delete <name> | reset fresh | load <init file>"
                    + " | export <init file>";

    /** How long a stopped network's ports get to come free. */
    private static final Duration TIMEOUT_PORTS = Duration.ofSeconds(60);

    private static final long N_MS_POLL_PORTS = 500L;

    /** A stock Canton jar's name: what the participants run in. */
    private static final Pattern PAT_JAR_CANTON =
            Pattern.compile("canton-open-source-(.+)\\.jar");

    /** A setup's name is a directory's name and a file's. */
    private static final Pattern PAT_NAME_SETUP = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    private static final Duration TIMEOUT_APP = Duration.ofMinutes(3);

    private static final Duration TIMEOUT_STOP = Duration.ofSeconds(30);

    /** How long a unit's participant gets to connect to the synchronizer. */
    private static final Duration TIMEOUT_JOIN = Duration.ofMinutes(3);

    /** What a participant's validator app answers 200 on once it is up. */
    private static final String STR_PATH_READY_VALIDATOR = "/api/validator/readyz";

    private static final int N_MS_READY = 1500;

    /** Not an exit status: the shutdown hook owns the exit. */
    private static final int N_RC_PARKED = -1;

    private final SetupDescription setup;
    private final SetupPorts portsApp;
    /** The network; another one after each snapshot cycle. */
    private volatile LocalNetRunner runner;

    /** Makes the network of a snapshot cycle: this setup's, never fresh. */
    private final Supplier<LocalNetRunner> factoryRunner;

    /** The node block's first port and the web block's: this install's. */
    private final int nPortFirst;
    private final int nPortUiFirst;
    private final AppSupervisor supervisor;
    private final List<LocalNetUi.Site> lstSiteEntry;
    private final Path dirRun;
    private final String strBind;

    /**
     * LabNet's login - ticket labnet-8: the same on the entry point and on
     * the network's own pages, so one sign-in serves both.
     */
    private final WebLogin webLogin;

    /** How a browser reaches the pages, http or https - {@link SetupInstall}. */
    private final String strSchemePublic;

    /** The port a browser reaches them on, or 0 for the entry point's own. */
    private final int nPortPublic;

    /** The identity provider's process, or null when the setup runs none. */
    private final JarApp appIdentity;

    /** An app server's name to its client secret; empty without a provider. */
    private final Map<String, String> mapSecretClient;
    private final Map<String, Writer> mapLog = new LinkedHashMap<>();

    /** Guards {@link #flagClosed} and nothing else: a stop never waits for a start. */
    private final Object lock = new Object();

    /** A unit's name to its PQS; guarded by itself. */
    private final Map<String, ScribeProcess> mapPqs = new LinkedHashMap<>();

    /** Splice's own pages behind the entry point; empty before the start. */
    private volatile List<LocalNetUi.Page> lstPageSplice = List.of();

    /** Whose each page behind the entry point is; empty before the start. */
    private volatile Map<String, String> mapRoleHost = Map.of();

    private volatile LocalNetWeb webEntry;
    private volatile SetupControl control;
    private boolean flagClosed;

    /** What a snapshot cycle is doing, or null; written under {@link #lock}. */
    private volatile String strBusy;

    /** How the last snapshot cycle ended, or null before the first. */
    private volatile String strLastCycle;


    private SetupRunner(SetupDescription setup, SetupPorts portsApp, LocalNetRunner runner,
            AppSupervisor supervisor, List<LocalNetUi.Site> lstSiteEntry, Path dirRun,
            String strBind, JarApp appIdentity, Map<String, String> mapSecretClient,
            Supplier<LocalNetRunner> factoryRunner, int nPortFirst, int nPortUiFirst,
            WebLogin webLogin, String strSchemePublic, int nPortPublic) {
        this.webLogin = webLogin;
        this.strSchemePublic = strSchemePublic;
        this.nPortPublic = nPortPublic;
        this.factoryRunner = factoryRunner;
        this.nPortFirst = nPortFirst;
        this.nPortUiFirst = nPortUiFirst;
        this.appIdentity = appIdentity;
        this.mapSecretClient = Map.copyOf(mapSecretClient);
        this.setup = setup;
        this.portsApp = portsApp;
        this.runner = runner;
        this.supervisor = supervisor;
        this.lstSiteEntry = List.copyOf(lstSiteEntry);
        this.dirRun = dirRun;
        this.strBind = strBind;
    }


    /**
     * DO NOT CALL System.exit AFTER A PARK - {@link LocalNetRunner#main}.
     */
    public static void main(String[] args) throws Exception {
        int nRc = nRun(args);
        if (nRc == N_RC_PARKED)
            return;
        System.exit(nRc);
    }


    /**
     * @param args the command line
     * @return 0 up and stopped again with --once, 1 something did not come
     *         up, 2 nothing was started, N_RC_PARKED the setup is up
     */
    private static int nRun(String[] args) throws IOException, InterruptedException {
        List<String> lstArg = new ArrayList<>();
        boolean flagFresh = false;
        boolean flagOnce = false;
        Path fileJarPinned = null;
        Path fileJarOidc = null;
        String strBindWeb = null;
        String strDomainWeb = null;
        Path fileInstall = null;
        for (int cntArg = 0; cntArg < args.length; cntArg++) {
            String strArg = args[cntArg];
            if ("--fresh".equals(strArg)) {
                flagFresh = true;
            }
            else if ("--once".equals(strArg)) {
                flagOnce = true;
            }
            else if ("--canton-jar".equals(strArg) && cntArg + 1 < args.length) {
                fileJarPinned = Path.of(args[++cntArg]);
            }
            else if ("--oidc-jar".equals(strArg) && cntArg + 1 < args.length) {
                fileJarOidc = Path.of(args[++cntArg]);
            }
            else if ("--web-bind".equals(strArg) && cntArg + 1 < args.length) {
                strBindWeb = args[++cntArg];
            }
            else if ("--web-domain".equals(strArg) && cntArg + 1 < args.length) {
                strDomainWeb = args[++cntArg];
            }
            else if ("--install".equals(strArg) && cntArg + 1 < args.length) {
                fileInstall = Path.of(args[++cntArg]);
            }
            else {
                lstArg.add(strArg);
            }
        }
        if (lstArg.isEmpty() || lstArg.get(0).startsWith("--")) {
            System.out.println("usage: SetupRunner <setup>.labnet.json [rundir] [--fresh]"
                    + " [--once] [--canton-jar <path>] [--oidc-jar <path>]"
                    + " [--web-bind <address>] [--web-domain <domain>] [--install <file>]");
            System.out.println("   the setup STAYS UP until Ctrl-C unless --once is given;"
                    + " meanwhile it reads: " + STR_COMMANDS);
            System.out.println("   --fresh      deletes the run directory, the network included");
            System.out.println("   --once       starts everything, stops it, exits 0 or 1");
            System.out.println("   --canton-jar runs THAT Canton instead of the newest in "
                    + CantonImage.STR_ENV_DIR);
            System.out.println("   --oidc-jar   runs THAT raposza-oidc-server app jar instead of"
                    + " the newest in the local Maven repository, else Maven Central's "
                    + SetupIdentity.STR_VERSION);
            System.out.println("   --web-bind   the address the pages listen on; default "
                    + LocalNetWeb.STR_BIND_DEFAULT);
            System.out.println("   --web-domain the domain every page's host name ends in, in"
                    + " place of the description file's web.domain");
            System.out.println("   --install    this install's settings file: the web domain, the"
                    + " address and the port blocks; written with the defaults when it is"
                    + " not there");
            return 2;
        }

        SetupRunner setupRunner;
        try {
            SetupInstall install = fileInstall == null ? SetupInstall.ofDefaults()
                    : SetupInstall.readOrWrite(fileInstall,
                            SetupDescription.read(Path.of(lstArg.get(0))).strDomainWeb(),
                            System.out::println);
            setupRunner = of(Path.of(lstArg.get(0)),
                    lstArg.size() > 1 ? Path.of(lstArg.get(1)) : null, fileJarPinned, flagFresh,
                    fileJarOidc, install.withWeb(strBindWeb, strDomainWeb));
        }
        catch (IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
            return 2;
        }
        catch (StackService_i.StartException ex) {
            System.out.println(ex.getMessage());
            return ex.nExit();
        }

        // BEFORE THE FIRST PROCESS: a signal during the start stops what it
        // has started - StopHook, ticket labnet-25.
        StopHook hook = StopHook.install("setup-stop", setupRunner::close);
        try {
            setupRunner.start();
        }
        catch (StackService_i.StartException ex) {
            System.out.println(ex.getMessage());
            setupRunner.close();
            hook.remove();
            return ex.nExit();
        }
        catch (ProcessException ex) {
            System.out.println(ex.getMessage());
            setupRunner.close();
            hook.remove();
            return 1;
        }

        for (String strLine : setupRunner.lstLineSummary()) {
            System.out.println(strLine);
        }
        for (String strLine : setupRunner.lstLineEntryCheck()) {
            System.out.println(strLine);
        }
        if (flagOnce) {
            setupRunner.close();
            hook.remove();
            return 0;
        }
        System.out.println("=== " + setupRunner.setup.strName() + " is UP. Ctrl-C to stop. "
                + STR_COMMANDS);
        setupRunner.startConsole();
        hook.await();
        return N_RC_PARKED;
    }


    /**
     * Reads the file and resolves everything a start needs, starting nothing.
     *
     * @param fileSetup the description file
     * @param dirRunWanted where to run, or null for `setup-<name>` under
     *        `~/.splice`
     * @param fileJarPinned a stock Canton jar, or null for the newest banked
     * @param flagFresh delete the run directory, the network included, first
     * @param strBindWeb the address the pages listen on, or null for loopback
     * @return a runner that has NOT been started
     * @throws IOException when the description file cannot be read
     * @throws IllegalArgumentException when the file, a jar or a secret is
     *         not what a start needs
     * @throws StackService_i.StartException when the Splice bundle or Canton
     *         does not resolve
     */
    public static SetupRunner of(Path fileSetup, Path dirRunWanted, Path fileJarPinned,
            boolean flagFresh, String strBindWeb) throws IOException {
        return of(fileSetup, dirRunWanted, fileJarPinned, flagFresh, strBindWeb, null);
    }


    /**
     * The same, with the identity provider's jar named.
     *
     * @param fileSetup the description file
     * @param dirRunWanted where to run, or null for `setup-<name>` under
     *        `~/.splice`
     * @param fileJarPinned a stock Canton jar, or null for the newest banked
     * @param flagFresh delete the run directory, the network included, first
     * @param strBindWeb the address the pages listen on, or null for loopback
     * @param fileJarOidc the raposza-oidc-server app jar, or null for the
     *        newest in the local Maven repository, else Maven Central's
     * @return a runner that has NOT been started
     * @throws IOException when the description file cannot be read
     * @throws IllegalArgumentException when the file, a jar, a DAR or a
     *         secret is not what a start needs
     * @throws StackService_i.StartException when the Splice bundle or Canton
     *         does not resolve
     */
    public static SetupRunner of(Path fileSetup, Path dirRunWanted, Path fileJarPinned,
            boolean flagFresh, String strBindWeb, Path fileJarOidc) throws IOException {
        return of(fileSetup, dirRunWanted, fileJarPinned, flagFresh, strBindWeb, fileJarOidc,
                null);
    }


    /**
     * @param setup a setup as its file states it
     * @param strDomainWeb the domain this start serves its pages under, or
     *        null or blank for the file's own
     * @return the setup with that domain; the same one for null or blank
     * @throws IllegalArgumentException when it is not a domain name
     */
    static SetupDescription setupOn(SetupDescription setup, String strDomainWeb) {
        if (strDomainWeb == null || strDomainWeb.isBlank())
            return setup;
        return new SetupDescription(setup.file(), setup.strName(), setup.strSplice(),
                LocalNetUi.strDomainRequired(strDomainWeb), setup.strIdentityProvider(),
                setup.lstUnit(), setup.lstStandalone());
    }


    /**
     * The same, on a web domain of this start's own. ONE DESCRIPTION FILE, AND
     * ONE SERVER BUNDLE, SERVE SEVERAL INSTALLS - his word of 2026-12-16 14:17:
     * the domain every page's host name ends in is the machine's, so it can
     * be given where the setup is started. The file is not changed.
     *
     * @param fileSetup the description file
     * @param dirRunWanted where to run, or null for the default
     * @param fileJarPinned a stock Canton jar, or null for the newest banked
     * @param flagFresh delete the run directory, the network included, first
     * @param strBindWeb the address the pages listen on, or null for loopback
     * @param fileJarOidc the raposza-oidc-server app jar, or null for the
     *        newest in the local Maven repository, else Maven Central's
     * @param strDomainWeb the domain in place of the file's `web.domain`, or
     *        null for the file's
     * @return a runner that has NOT been started
     * @throws IOException when the description file cannot be read
     * @throws IllegalArgumentException when the file, a jar, a DAR, a secret
     *         or the domain is not what a start needs
     * @throws StackService_i.StartException when the Splice bundle or Canton
     *         does not resolve
     */
    public static SetupRunner of(Path fileSetup, Path dirRunWanted, Path fileJarPinned,
            boolean flagFresh, String strBindWeb, Path fileJarOidc, String strDomainWeb)
            throws IOException {
        return of(fileSetup, dirRunWanted, fileJarPinned, flagFresh, fileJarOidc,
                SetupInstall.ofDefaults().withWeb(strBindWeb, strDomainWeb));
    }


    /**
     * The same, where the install says: its web domain, the address its
     * pages listen on, and its port blocks - {@link SetupInstall}.
     *
     * @param fileSetup the description file
     * @param dirRunWanted where to run, or null for the default
     * @param fileJarPinned a stock Canton jar, or null for the newest banked
     * @param flagFresh delete the run directory, the network included, first
     * @param fileJarOidc the raposza-oidc-server app jar, or null for the
     *        newest in the local Maven repository, else Maven Central's
     * @param install what is this install's own
     * @return a runner that has NOT been started
     * @throws IOException when the description file cannot be read
     * @throws IllegalArgumentException when the file, a jar, a DAR, a secret,
     *         the domain or a port is not what a start needs
     * @throws StackService_i.StartException when the Splice bundle or Canton
     *         does not resolve
     */
    public static SetupRunner of(Path fileSetup, Path dirRunWanted, Path fileJarPinned,
            boolean flagFresh, Path fileJarOidc, SetupInstall install) throws IOException {
        String strBindWeb = install.strBindWeb();
        SetupDescription setup = setupOn(SetupDescription.read(fileSetup),
                install.strDomainWeb());
        if (!PAT_NAME_SETUP.matcher(setup.strName()).matches())
            throw new IllegalArgumentException("name: letters, digits, . _ and - only,"
                    + " it names the run directory: " + setup.strName());
        String strBind = LocalNetWeb.strBindRequired(strBindWeb);
        requirePqsNamesFree(setup);
        requireFrontsFree(setup);
        // LABNET'S LOGIN - ticket labnet-8: the install's settings file, or
        // the Raposza home's without one; a password is made when it has none.
        WebLogin webLogin = WebLogin.ofFile(install.file() != null ? install.file()
                : WebLogin.fileHome(), System.out::println);
        webLogin.useDomain(setup.strDomainWeb());
        if (isIdentityRun(setup))
            webLogin.useHostOfAnyUser(LocalNetUi.strHostIn(SetupIdentity.STR_HOST_LABEL,
                    setup.strDomainWeb()));
        // EVERY COORDINATE BEFORE ANYTHING ELSE - the format's section 7: a
        // setup with one that cannot be fetched is refused here.
        for (String strLine : SetupArtifacts.lstFetch(setup)) {
            System.out.println(strLine);
        }

        LocalNetPorts portsNode = LocalNetPorts.ofRoles(setup.lstRole(), install.nPortFirst(),
                install.nPortUiFirst(), install.nPortPostgres());
        SetupPorts portsApp = SetupPorts.of(setup, install.nPortFirst(),
                install.nPortUiFirst());
        Path dirRun = dirRunWanted != null
                ? dirRunWanted.toAbsolutePath().normalize()
                : SpliceInstallations.dirRootDefault()
                        .resolve(STR_PREFIX_RUN + setup.strName());

        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (Path fileDar : unit.lstDar()) {
                if (!Files.isRegularFile(fileDar))
                    throw new IllegalArgumentException(unit.strName() + ": no DAR at "
                            + fileDar);
            }
        }

        JarApp appIdentity = null;
        String strIssuer = null;
        Map<String, String> mapSecretClient = new LinkedHashMap<>();
        if (isIdentityRun(setup)) {
            Path fileJarIdentity = SetupIdentity.fileJar(fileJarOidc, System.out::println);
            int nPortOidc = SetupPorts.nPortOidc(install.nPortFirst());
            strIssuer = SetupIdentity.strIssuer(nPortOidc);
            for (SetupDescription.Unit unit : setup.lstUnit()) {
                if (SetupIdentity.STR_NAME.equals(unit.strName()))
                    throw new IllegalArgumentException("no unit may be named "
                            + SetupIdentity.STR_NAME + ": the identity provider runs under it");
                for (SetupDescription.App app : unit.lstApp()) {
                    if (SetupIdentity.STR_NAME.equals(app.strName()))
                        throw new IllegalArgumentException("no app may be named "
                                + SetupIdentity.STR_NAME
                                + ": the identity provider runs under it");
                    mapSecretClient.put(app.strName(), SetupIdentity.strSecretNew());
                }
            }
            for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
                if (SetupIdentity.STR_NAME.equals(standalone.strName()))
                    throw new IllegalArgumentException("no standalone app may be named "
                            + SetupIdentity.STR_NAME + ": the identity provider runs under it");
            }
            appIdentity = new JarApp(SetupIdentity.spec(fileJarIdentity, dirRun, nPortOidc,
                    install.memory()));
        }

        List<AppSpec> lstSpec = lstSpec(setup, portsNode, portsApp, dirRun,
                SetupSecrets.file(setup.strName()), strIssuer, mapSecretClient,
                strHost -> LocalNetUi.strOrigin(install.strSchemePublic(), strHost,
                        install.nPortSeen(portsApp.nPortEntry())));
        for (AppSpec spec : lstSpec) {
            if (!Files.isRegularFile(spec.fileJar()))
                throw new IllegalArgumentException(spec.strName() + ": no jar at "
                        + spec.fileJar());
        }
        List<LocalNetUi.Site> lstSite = lstSiteEntry(setup, portsApp, true);
        // AN INSTALL'S OWN FILE names this setup's pages. The Raposza home's
        // serves every setup of the machine, so it may name another's.
        if (install.file() != null)
            requirePagesKnown(webLogin, setup, lstSite);

        // THE PROVIDER'S TOKENS ON THE PARTICIPANTS, the splice apps left
        // alone - the class comment.
        LocalNetAuth auth = appIdentity == null ? LocalNetAuth.ofUnsafe()
                : LocalNetAuth.ofJwksParticipants(strIssuer + SetupIdentity.STR_PATH_JWKS,
                        SetupIdentity.strAudience(setup.strName()),
                        SetupIdentity.TTL_TOKEN_MAX);
        LocalNetRunner runner = LocalNetRunner.of(setup.strSplice(), dirRun, fileJarPinned,
                flagFresh, false, true, portsNode, auth);
        runner.useWebHosting(setup.strDomainWeb(), strBind);
        runner.useWebLogin(webLogin);
        runner.useMemory(install.memory());
        // THE NETWORK OF A SNAPSHOT CYCLE: the same one, never fresh.
        Supplier<LocalNetRunner> factoryRunner = () -> {
            LocalNetRunner runnerNext = LocalNetRunner.of(setup.strSplice(), dirRun,
                    fileJarPinned, false, false, true, portsNode, auth);
            runnerNext.useWebHosting(setup.strDomainWeb(), strBind);
            runnerNext.useWebLogin(webLogin);
            runnerNext.useMemory(install.memory());
            return runnerNext;
        };
        return new SetupRunner(setup, portsApp, runner,
                lstSpec.isEmpty() ? null : new AppSupervisor(lstSpec), lstSite, dirRun,
                strBind, appIdentity, mapSecretClient, factoryRunner, install.nPortFirst(),
                install.nPortUiFirst(), webLogin, install.strSchemePublic(),
                install.nPortPublic());
    }


    /**
     * A FRONT NAMED AS A PARTICIPANT'S WALLET OR NAME SERVICE refuses the
     * start: the front would be served in its place, and that participant's
     * page could not be reached behind the entry point.
     *
     * @param setup the setup, on the domain it is served under
     * @throws IllegalArgumentException when there is one
     */
    static void requireFrontsFree(SetupDescription setup) {
        String strDomain = setup.strDomainWeb();
        Map<String, String> mapPage = new LinkedHashMap<>();
        for (String strRole : setup.lstRole()) {
            if (strRole.isEmpty())
                continue;
            mapPage.put(LocalNetUi.strHostRole(strRole,
                    LocalNetUi.strHostIn(LocalNetUi.STR_LABEL_WALLET, strDomain)),
                    strRole + "'s wallet");
            if (!LocalNetPorts.STR_ROLE_SV.equals(strRole))
                mapPage.put(LocalNetUi.strHostRole(strRole,
                        LocalNetUi.strHostIn(LocalNetUi.STR_LABEL_ANS, strDomain)),
                        strRole + "'s name service");
        }
        if (isIdentityRun(setup))
            mapPage.put(LocalNetUi.strHostIn(SetupIdentity.STR_HOST_LABEL, strDomain),
                    "the identity provider's sign-in page");
        List<SetupDescription.Front> lstFront = new ArrayList<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            lstFront.add(unit.front());
        }
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            lstFront.add(standalone.front());
        }
        for (SetupDescription.Front front : lstFront) {
            if (front == null)
                continue;
            String strPage = mapPage.get(LocalNetUi.strHostIn(front.strHost(), strDomain));
            if (strPage != null)
                throw new IllegalArgumentException("web.host " + front.strHost() + " is "
                        + strPage + ": no front may take it");
        }
    }


    /**
     * A USER STATED FOR A PAGE THE SETUP DOES NOT HAVE refuses the start: the
     * page it was meant for would open to `login.user` instead.
     *
     * @param login the install's login
     * @param setup the setup
     * @param lstSite the entry point's fronts
     * @throws IllegalArgumentException when there is one
     */
    static void requirePagesKnown(WebLogin login, SetupDescription setup,
            List<LocalNetUi.Site> lstSite) {
        Set<String> setKnown = new LinkedHashSet<>();
        for (LocalNetUi.Site site : lstSite) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                setKnown.add(vhost.strHost().substring(0, vhost.strHost().indexOf('.')));
            }
        }
        setKnown.addAll(setup.lstRole());
        setKnown.add(LocalNetUi.STR_LABEL_SV);
        setKnown.add(LocalNetUi.STR_LABEL_SCAN);
        for (String strPage : login.lstPage()) {
            if (!setKnown.contains(strPage))
                throw new IllegalArgumentException(login.fileSource() + ": "
                        + WebLogin.strKeyUser(strPage) + " names no page of the setup; its pages"
                        + " are " + String.join(", ", setKnown));
        }
    }


    /**
     * WHOSE EACH PAGE BEHIND THE ENTRY POINT IS: a unit's front is the
     * unit's, a page of Splice's the participant's whose site it was taken
     * from - {@link #lstVhostSplice}, the first that has the host. A
     * standalone app's page and the control interface's are nobody's.
     *
     * @param setup the setup
     * @param lstVhostFront the fronts, the control interface's included
     * @param lstSiteSplice the bundle's sites
     * @return a page's host to its participant
     */
    static Map<String, String> mapRoleOfHost(SetupDescription setup,
            List<LocalNetUi.Vhost> lstVhostFront, List<LocalNetUi.Site> lstSiteSplice) {
        Map<String, String> mapOut = new LinkedHashMap<>();
        Set<String> setHost = new LinkedHashSet<>();
        for (LocalNetUi.Vhost vhost : lstVhostFront) {
            setHost.add(vhost.strHost());
        }
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            if (unit.front() != null)
                mapOut.put(LocalNetUi.strHostIn(unit.front().strHost(), setup.strDomainWeb()),
                        unit.strName());
        }
        for (LocalNetUi.Site site : lstSiteSplice) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                if (setHost.add(vhost.strHost()))
                    mapOut.put(vhost.strHost(), site.strRole());
            }
        }
        return mapOut;
    }


    /**
     * @param strOrigin where a browser opens the front
     * @param account who opens it
     * @return the front's line of the summary: its user, and the password
     *         when the file stated it
     */
    static String strLineFront(String strOrigin, WebLogin.Account account) {
        String strPassword = account.strPasswordShown();
        return "  front  " + strOrigin + "  user " + account.strUser()
                + (strPassword == null ? "" : "  password " + strPassword);
    }


    /**
     * @param setup the setup
     * @return whether this class runs the setup's identity provider: the
     *         file names Raposza OIDC, and a unit has a user or an app server
     *         to register there
     */
    static boolean isIdentityRun(SetupDescription setup) {
        if (!SetupIdentity.STR_PROVIDER.equals(setup.strIdentityProvider()))
            return false;
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            if (!unit.lstApp().isEmpty() || !unit.lstUser().isEmpty())
                return true;
        }
        return false;
    }


    /**
     * THE WIRING, with nothing started: one spec per standalone app, then one
     * per app server of each unit, each depending on its links.
     *
     * @param setup the setup
     * @param portsNode the numbering its participants bind
     * @param portsApp where its apps listen
     * @param dirRun the run directory
     * @param fileSecrets the setup's secrets file
     * @return the specs, standalone apps first, each group in file order
     * @throws IllegalArgumentException when a secret's reference does not
     *         resolve
     */
    static List<AppSpec> lstSpec(SetupDescription setup, LocalNetPorts portsNode,
            SetupPorts portsApp, Path dirRun, Path fileSecrets) {
        return lstSpec(setup, portsNode, portsApp, dirRun, fileSecrets, null, Map.of());
    }


    /**
     * The same, with the identity provider's part of the wiring.
     *
     * @param setup the setup
     * @param portsNode the numbering its participants bind
     * @param portsApp where its apps listen
     * @param dirRun the run directory
     * @param fileSecrets the setup's secrets file
     * @param strIssuer the identity provider's issuer, or null when the
     *        setup runs none: then nothing of `raposza.unit.oidc.*` is wired
     * @param mapSecretClient an app server's name to the secret of its client
     * @return the specs, standalone apps first, each group in file order
     * @throws IllegalArgumentException when a secret's reference does not
     *         resolve
     */
    static List<AppSpec> lstSpec(SetupDescription setup, LocalNetPorts portsNode,
            SetupPorts portsApp, Path dirRun, Path fileSecrets, String strIssuer,
            Map<String, String> mapSecretClient) {
        return lstSpec(setup, portsNode, portsApp, dirRun, fileSecrets, strIssuer,
                mapSecretClient, null);
    }


    /**
     * The same, with the two addresses for a person's sign-in.
     *
     * @param setup the setup
     * @param portsNode the numbering its participants bind
     * @param portsApp where its apps listen
     * @param dirRun the run directory
     * @param fileSecrets the setup's secrets file
     * @param strIssuer the identity provider's issuer, or null for none
     * @param mapSecretClient an app server's name to the secret of its client
     * @param originPublic a page's host name to its origin as a browser opens
     *        it, or null to wire neither address
     * @return the specs, standalone apps first, each group in file order
     * @throws IllegalArgumentException when a secret's reference does not
     *         resolve
     */
    static List<AppSpec> lstSpec(SetupDescription setup, LocalNetPorts portsNode,
            SetupPorts portsApp, Path dirRun, Path fileSecrets, String strIssuer,
            Map<String, String> mapSecretClient, UnaryOperator<String> originPublic) {
        List<AppSpec> lstOut = new ArrayList<>();
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            lstOut.add(spec(standalone.strName(), standalone.app(), new LinkedHashMap<>(),
                    Map.of(), portsApp, dirRun, fileSecrets));
        }
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            if (unit.lstApp().isEmpty())
                continue;
            String strRole = unit.strName();
            Map<String, String> mapUnit = new LinkedHashMap<>();
            mapUnit.put("raposza.unit.name", strRole);
            mapUnit.put("raposza.unit.ledger.host", STR_HOST);
            mapUnit.put("raposza.unit.ledger.port",
                    String.valueOf(portsNode.nPortLedger(strRole)));
            mapUnit.put("raposza.unit.ledger.json-url", strUrl(portsNode.nPortJson(strRole)));
            mapUnit.put("raposza.unit.validator.url",
                    strUrl(portsNode.nPortValidator(strRole)));
            mapUnit.put("raposza.unit.scan.url", strUrl(portsNode.nPortScan()));
            // ABSENT WITHOUT PQS - format 2, section 3.
            if (unit.flagPqs()) {
                mapUnit.put("raposza.unit.pqs.jdbc-url",
                        SetupPqs.strUrlJdbc(portsNode.nPortPostgres(), strRole));
                mapUnit.put("raposza.unit.pqs.user", LocalNetSpec.STR_DB_USER);
                mapUnit.put("raposza.unit.pqs.password", LocalNetSpec.STR_DB_PASSWORD);
            }
            for (SetupDescription.App app : unit.lstApp()) {
                String strApp = app.strName();
                Map<String, String> mapApp = new LinkedHashMap<>(mapUnit);
                // THE APP'S OWN LEDGER USER, named as the app - section 8.
                if (app.strUser() != null)
                    mapApp.put("raposza.unit.ledger.user", strApp);
                Map<String, String> mapEnv = new LinkedHashMap<>();
                if (strIssuer != null) {
                    // THE CLIENT IS THE APP'S OWN, named as the app; the
                    // audience is the setup's one, which its participant
                    // demands of a token of the provider.
                    mapApp.put("raposza.unit.oidc.issuer", strIssuer);
                    mapApp.put("raposza.unit.oidc.audience",
                            SetupIdentity.strAudience(setup.strName()));
                    mapApp.put("raposza.unit.oidc.client-id", strApp);
                    if (originPublic != null) {
                        mapApp.put("raposza.unit.oidc.browser-url",
                                originPublic.apply(LocalNetUi.strHostIn(
                                        SetupIdentity.STR_HOST_LABEL, setup.strDomainWeb())));
                        String strRedirect = strUrlRedirect(unit, strApp,
                                setup.strDomainWeb(), originPublic);
                        if (strRedirect != null)
                            mapApp.put("raposza.unit.oidc.redirect-url", strRedirect);
                    }
                    String strSecret = mapSecretClient.get(strApp);
                    if (strSecret != null)
                        mapEnv.put(SetupIdentity.STR_ENV_CLIENT_SECRET, strSecret);
                }
                lstOut.add(spec(strApp, app, mapApp, mapEnv, portsApp, dirRun, fileSecrets));
            }
        }
        return lstOut;
    }


    /**
     * @param strName the app's name
     * @param app what the file states of it
     * @param mapUnit the `raposza.unit.*` properties; empty for a standalone
     *        app
     * @param mapEnvWired environment variables the stage itself gives the
     *        app; where the file's secrets name the same variable, the
     *        stage's wins, as a wired property does
     * @return the spec
     */
    private static AppSpec spec(String strName, SetupDescription.App app,
            Map<String, String> mapUnit, Map<String, String> mapEnvWired, SetupPorts portsApp,
            Path dirRun, Path fileSecrets) {
        Map<String, String> mapEnv = new LinkedHashMap<>(
                SetupSecrets.mapEnv(fileSecrets, strName, app.mapSecret()));
        mapEnv.putAll(mapEnvWired);
        int nPort = portsApp.nPortApp(strName);
        // THE FILE'S SETTINGS FIRST, so that a wired property of the same
        // name replaces it - the class comment.
        Map<String, String> mapProperty = new LinkedHashMap<>(app.mapSetting());
        mapProperty.put("server.port", String.valueOf(nPort));
        mapProperty.put("server.address", STR_HOST);
        mapProperty.put("raposza.app.name", strName);
        mapProperty.putAll(mapUnit);
        for (String strLink : app.lstLink()) {
            mapProperty.put("raposza.link." + strLink + ".url",
                    strUrl(portsApp.nPortApp(strLink)));
        }
        return new AppSpec(strName, app.fileJar(),
                dirRun.resolve(STR_DIR_APPS).resolve(strName), 0, mapProperty, mapEnv,
                URI.create(strUrl(nPort) + app.strHealth()), app.lstLink());
    }


    /**
     * THE ONE ENTRY POINT, as the data {@link LocalNetWeb} serves: one port,
     * one vhost per front, `<web.host>.<web.domain>`. A unit's front serves
     * its static root and forwards each prefix to the app server it names; a
     * standalone app's front forwards every path. The units come first, so an
     * unmatched Host reaches the first unit's front.
     *
     * @param setup the setup
     * @param portsApp where its apps listen
     * @return one site on the entry port, or none when the file has no front
     * @throws IllegalArgumentException for a fallback other than
     *         {@link #STR_FALLBACK}
     */
    static List<LocalNetUi.Site> lstSiteEntry(SetupDescription setup, SetupPorts portsApp) {
        return lstSiteEntry(setup, portsApp, false);
    }


    /**
     * The same, with the control interface's own vhost,
     * `labnet.<web.domain>`, last: every path of it is forwarded to
     * {@link SetupControl} on loopback.
     *
     * @param setup the setup
     * @param portsApp where its apps listen
     * @param flagControl whether the control interface is one of the fronts
     * @return one site on the entry port, or none when there is no front
     * @throws IllegalArgumentException for a fallback other than
     *         {@link #STR_FALLBACK}, and for a front that takes the control
     *         interface's host
     */
    static List<LocalNetUi.Site> lstSiteEntry(SetupDescription setup, SetupPorts portsApp,
            boolean flagControl) {
        List<LocalNetUi.Vhost> lstVhost = new ArrayList<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            SetupDescription.Front front = unit.front();
            if (front == null)
                continue;
            if (front.strFallback() != null && !STR_FALLBACK.equals(front.strFallback()))
                throw new IllegalArgumentException(unit.strName() + ": web.fallback is "
                        + STR_FALLBACK + " or left out; another file is not served yet: "
                        + front.strFallback());
            List<LocalNetUi.Route> lstRoute = new ArrayList<>();
            for (Map.Entry<String, String> entry : front.mapForward().entrySet()) {
                lstRoute.add(new LocalNetUi.Route(entry.getKey(),
                        strUrl(portsApp.nPortApp(entry.getValue()))));
            }
            // AN ABSOLUTE ROOT: `LocalNetWeb` resolves a vhost's bundle
            // against its own directory, and an absolute path resolves to
            // itself.
            lstVhost.add(new LocalNetUi.Vhost(
                    LocalNetUi.strHostIn(front.strHost(), setup.strDomainWeb()),
                    front.dirRoot().toString(), null, lstRoute, false));
        }
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            SetupDescription.Front front = standalone.front();
            if (front == null)
                continue;
            lstVhost.add(new LocalNetUi.Vhost(
                    LocalNetUi.strHostIn(front.strHost(), setup.strDomainWeb()), null, null,
                    List.of(new LocalNetUi.Route("/",
                            strUrl(portsApp.nPortApp(standalone.strName())))),
                    false));
        }
        if (flagControl) {
            String strHostControl = LocalNetUi.strHostIn(SetupControl.STR_HOST_LABEL,
                    setup.strDomainWeb());
            for (LocalNetUi.Vhost vhost : lstVhost) {
                if (strHostControl.equals(vhost.strHost()))
                    throw new IllegalArgumentException("web.host "
                            + SetupControl.STR_HOST_LABEL
                            + " is the control interface's: no front may take it");
            }
            lstVhost.add(new LocalNetUi.Vhost(strHostControl, null, null,
                    List.of(new LocalNetUi.Route("/", strUrl(SetupPorts.nPortControl(
                            portsApp.nPortEntry() - SetupPorts.N_OFFSET_ENTRY)))),
                    false));
        }
        if (lstVhost.isEmpty())
            return List.of();
        return List.of(new LocalNetUi.Site("entry", portsApp.nPortEntry(), null, lstVhost));
    }


    /**
     * Brings the network up, then the apps, then the entry point. Blocks.
     *
     * @throws StackService_i.StartException when the network does not come up
     * @throws ProcessException when an app does not; the apps this call
     *         started are stopped again, the network is left standing
     */
    public void start() {
        // THE PROVIDER BEFORE THE NETWORK, and after the wipe of a fresh
        // start: its files are under the run directory.
        if (appIdentity != null)
            runner.useClusterPrepare(dirPgData -> startIdentity());
        runner.start();
        provision();
        requireNotClosed();
        if (supervisor != null) {
            supervisor.addOutputListener(this::log);
            System.out.println("Starting apps: " + String.join(", ", supervisor.lstStartOrder()));
            supervisor.startAll(TIMEOUT_APP);
            System.out.println("Apps ready");
        }
        SetupControl controlNew = new SetupControl(new ControlTarget(), nPortControl());
        try {
            controlNew.start();
        }
        catch (IOException ex) {
            throw new ProcessException("the control interface did not start on port "
                    + nPortControl() + ": " + ex.getMessage(), ex);
        }
        control = controlNew;
        if (!lstSiteEntry.isEmpty()) {
            LocalNetWeb web = new LocalNetWeb(strBind, dirRun, lstSiteServed(),
                    dirRun.resolve(STR_FILE_LOG_ENTRY), webLogin);
            web.useRoleOfHost(mapRoleHost);
            web.start();
            webEntry = web;
            // A STOP THAT LANDED MEANWHILE has passed the entry point
            // already and will not come back for it.
            if (isClosed()) {
                web.stop();
                return;
            }
            System.out.println("Entry point ready");
        }
    }


    /**
     * Starts the setup's identity provider and waits until it serves its
     * public keys.
     *
     * @throws ProcessException when it does not come up
     */
    private void startIdentity() {
        requireNotClosed();
        appIdentity.addOutputListener(strLine -> log(SetupIdentity.STR_NAME, strLine));
        System.out.println("Starting " + SetupIdentity.STR_NAME);
        appIdentity.startAndAwait(TIMEOUT_APP);
        // A STOP THAT LANDED BETWEEN THE CHECK AND THE START has passed the
        // provider already and will not come back for it.
        if (isClosed())
            appIdentity.stop(TIMEOUT_STOP);
        requireNotClosed();
    }


    /**
     * @throws ProcessException when this setup has been stopped: a start in
     *         another thread starts nothing more
     */
    private void requireNotClosed() {
        if (isClosed())
            throw new ProcessException("a stop was asked for meanwhile");
    }


    /**
     * WHAT THE ENTRY POINT SERVES: the fronts and the control interface as
     * {@link #lstSiteEntry} has them, then Splice's own pages - the class
     * comment. Called once the network is up.
     *
     * @return the one site of the entry port
     */
    private List<LocalNetUi.Site> lstSiteServed() {
        LocalNetUi.Site site = lstSiteEntry.get(0);
        // EACH config.js ON THE SCHEME AND PORT A BROWSER SEES: through a
        // reverse proxy with https a page calls https.
        List<LocalNetUi.Site> lstSiteSplice = runner.lstSiteWebOn(site.nPort(),
                strSchemePublic, nPortPublic);
        List<LocalNetUi.Vhost> lstVhost = new ArrayList<>(site.lstVhost());
        if (appIdentity != null)
            lstVhost.add(vhostIdentity(setup.strDomainWeb(), nPortOidc(), nPortControl()));
        List<LocalNetUi.Vhost> lstAdded = lstVhostSplice(lstSiteSplice, runner.dirWebUis(),
                lstVhost);
        mapRoleHost = Map.copyOf(mapRoleOfHost(setup, site.lstVhost(), lstSiteSplice));
        lstVhost.addAll(lstAdded);
        Set<String> setUrl = new LinkedHashSet<>();
        for (LocalNetUi.Vhost vhost : lstAdded) {
            setUrl.add(strOriginPublic(vhost.strHost()));
        }
        List<LocalNetUi.Page> lstPage = new ArrayList<>();
        for (LocalNetUi.Page page : LocalNetUi.lstPage(lstSiteSplice, strSchemePublic,
                nPortPublic)) {
            if (setUrl.contains(page.strUrl()))
                lstPage.add(page);
        }
        lstPageSplice = List.copyOf(lstPage);
        return List.of(new LocalNetUi.Site(site.strRole(), site.nPort(), null, lstVhost));
    }


    /**
     * THE IDENTITY PROVIDER'S PAGE, `oidc.<web.domain>`: its sign-in and its
     * sign-out, each by its exact path, and the design files the sign-in page
     * loads, which are the control interface's. EVERYTHING ELSE IS 404: the
     * provider publishes its private keys, lists its users and mints any token
     * for whoever reaches it.
     *
     * @param strDomain what the pages' names end in
     * @param nPortOidc where the provider listens
     * @param nPortControl where the control interface listens
     * @return the page
     */
    static LocalNetUi.Vhost vhostIdentity(String strDomain, int nPortOidc, int nPortControl) {
        return new LocalNetUi.Vhost(
                LocalNetUi.strHostIn(SetupIdentity.STR_HOST_LABEL, strDomain), null, null,
                List.of(new LocalNetUi.Route(SetupIdentity.STR_PATH_AUTHORIZE,
                        strUrl(nPortOidc), true),
                        new LocalNetUi.Route(SetupIdentity.STR_PATH_LOGOUT,
                                strUrl(nPortOidc), true),
                        new LocalNetUi.Route("/raposza", strUrl(nPortControl))),
                false);
    }


    /**
     * SPLICE'S VHOSTS FOR THE ENTRY POINT: each host once, and never one a
     * front or the control interface holds. A page's bundle is named by its
     * absolute directory, because the entry point's own directory is the
     * run directory and not the bundle's.
     *
     * @param lstSiteSplice the bundle's sites, all built for the entry port
     * @param dirWebUis the bundle's directory of pages
     * @param lstVhostTaken the vhosts the entry point has already
     * @return the vhosts to add, in the sites' order
     */
    static List<LocalNetUi.Vhost> lstVhostSplice(List<LocalNetUi.Site> lstSiteSplice,
            Path dirWebUis, List<LocalNetUi.Vhost> lstVhostTaken) {
        Set<String> setHost = new LinkedHashSet<>();
        for (LocalNetUi.Vhost vhost : lstVhostTaken) {
            setHost.add(vhost.strHost());
        }
        List<LocalNetUi.Vhost> lstOut = new ArrayList<>();
        for (LocalNetUi.Site site : lstSiteSplice) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                if (!setHost.add(vhost.strHost()))
                    continue;
                lstOut.add(new LocalNetUi.Vhost(vhost.strHost(),
                        vhost.strApp() == null ? null
                                : dirWebUis.resolve(vhost.strApp()).toString(),
                        vhost.strConfigJs(), vhost.lstRoute(), vhost.flagCors(),
                        vhost.flagAlias()));
            }
        }
        return lstOut;
    }


    /**
     * @param strUrl an address on loopback
     * @return whether it answered 200 inside {@link #N_MS_READY}
     */
    private static boolean isAnswering(String strUrl) {
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create(strUrl).toURL()
                    .openConnection();
            conn.setConnectTimeout(N_MS_READY);
            conn.setReadTimeout(N_MS_READY);
            try {
                return conn.getResponseCode() == 200;
            }
            finally {
                conn.disconnect();
            }
        }
        catch (IOException ex) {
            return false;
        }
    }


    private boolean isClosed() {
        synchronized (lock) {
            return flagClosed;
        }
    }


    /**
     * Reads commands from the standard input until it ends, on a daemon
     * thread: a setup run as a service has no input and loses nothing.
     */
    private void startConsole() {
        Thread thread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
                String strLine = reader.readLine();
                while (strLine != null && !isClosed()) {
                    String strAnswer = strCommand(strLine);
                    if (!strAnswer.isEmpty())
                        System.out.println(strAnswer);
                    strLine = reader.readLine();
                }
            }
            catch (IOException ex) {
                // No input is no commands.
            }
        }, "setup-console");
        thread.setDaemon(true);
        thread.start();
    }


    /**
     * ONE APP ON ITS OWN - the class comment. Blocks while the app starts
     * or stops.
     *
     * @param strLine one line: `status`, or `start`, `stop` or `restart`
     *        and an app's name
     * @return what happened, one or more lines; empty for an empty line
     */
    String strCommand(String strLine) {
        String[] arrWord = strLine.trim().split("\\s+");
        if (arrWord[0].isEmpty())
            return "";
        if (arrWord.length == 1 && "snapshots".equals(arrWord[0])) {
            List<String> lstOut = new ArrayList<>();
            for (SetupControl.SnapshotState snapshot : lstSnapshotState()) {
                lstOut.add("  snap   " + snapshot.strName() + "  " + snapshot.strCreated()
                        + (snapshot.strWhyNot() == null ? ""
                                : "  DOES NOT FIT: " + snapshot.strWhyNot()));
            }
            return lstOut.isEmpty() ? "no snapshot"
                    : String.join(System.lineSeparator(), lstOut);
        }
        if ("snapshot".equals(arrWord[0])) {
            if (arrWord.length != 3)
                return STR_COMMANDS;
            try {
                return strSnapshot(arrWord[1], arrWord[2]);
            }
            catch (IllegalArgumentException | SetupControl.BusyException ex) {
                return ex.getMessage();
            }
        }
        if (arrWord.length == 2 && "reset".equals(arrWord[0]) && "fresh".equals(arrWord[1])) {
            try {
                return strFresh();
            }
            catch (SetupControl.BusyException ex) {
                return ex.getMessage();
            }
        }
        if (arrWord.length == 2 && "load".equals(arrWord[0])) {
            try {
                Path file = Path.of(arrWord[1]);
                if (Files.size(file) > SetupInit.N_BYTES_MAX)
                    return "an init file is at most " + SetupInit.N_BYTES_MAX + " bytes: " + file;
                Path fileName = file.getFileName();
                return strLoad(Files.readString(file, StandardCharsets.UTF_8),
                        fileName == null ? arrWord[1] : fileName.toString());
            }
            catch (IOException ex) {
                return "cannot read " + arrWord[1] + ": " + ex.getMessage();
            }
            catch (IllegalArgumentException | SetupControl.BusyException ex) {
                return ex.getMessage();
            }
        }
        if (arrWord.length == 2 && "export".equals(arrWord[0])) {
            try {
                Path file = Path.of(arrWord[1]);
                if (Files.exists(file))
                    return file + " is there already; name a file that is not";
                Files.writeString(file, strExport(), StandardCharsets.UTF_8);
                return "exported to " + file.toAbsolutePath();
            }
            catch (IOException ex) {
                return "cannot write " + arrWord[1] + ": " + ex.getMessage();
            }
            catch (IllegalArgumentException | IllegalStateException
                    | SetupControl.BusyException ex) {
                return ex.getMessage();
            }
        }
        if (supervisor == null)
            return "this setup has no app";
        if (arrWord.length == 1 && "status".equals(arrWord[0])) {
            List<String> lstOut = new ArrayList<>();
            for (JarApp app : supervisor.lstApp()) {
                lstOut.add("  app    " + app.name() + "  " + (!app.isRunning() ? "stopped"
                        : app.isHealthy() ? "running, healthy" : "running, NOT healthy"));
            }
            return String.join(System.lineSeparator(), lstOut);
        }
        if (arrWord.length != 2)
            return STR_COMMANDS;
        try {
            return strAct(arrWord[0], arrWord[1]);
        }
        catch (IllegalArgumentException ex) {
            return ex.getMessage() + ": " + String.join(", ", supervisor.lstStartOrder());
        }
        catch (ProcessException ex) {
            return ex.getMessage();
        }
        catch (SetupControl.BusyException ex) {
            return ex.getMessage();
        }
    }


    /**
     * ONE APP ON ITS OWN, for the console and for {@link SetupControl} alike.
     * Blocks until it is done.
     *
     * @param strVerb start, stop or restart
     * @param strApp an app's name
     * @return what happened, one line
     * @throws IllegalArgumentException for an app or a verb there is not
     * @throws ProcessException when the app does not come up
     */
    String strAct(String strVerb, String strApp) {
        if (supervisor == null)
            throw new IllegalArgumentException("this setup has no app");
        JarApp app = supervisor.app(strApp);
        requireIdle();
        if (SetupControl.STR_VERB_STOP.equals(strVerb)) {
            app.stop(TIMEOUT_STOP);
            return app.name() + " stopped";
        }
        if (SetupControl.STR_VERB_START.equals(strVerb)) {
            if (app.isRunning())
                return app.name() + " is running already";
            app.startAndAwait(TIMEOUT_APP);
            return app.name() + " started";
        }
        if (SetupControl.STR_VERB_RESTART.equals(strVerb)) {
            supervisor.restart(app.name(), TIMEOUT_STOP, TIMEOUT_APP);
            return app.name() + " restarted";
        }
        throw new IllegalArgumentException("start, stop or restart, not " + strVerb);
    }


    /**
     * @return every app with its state, in start order; none for a setup
     *         without apps
     */
    List<SetupControl.AppState> lstAppState() {
        List<SetupControl.AppState> lstOut = new ArrayList<>();
        if (supervisor == null)
            return lstOut;
        Map<String, String> mapUnit = new LinkedHashMap<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (SetupDescription.App app : unit.lstApp()) {
                mapUnit.put(app.strName(), unit.strName());
            }
        }
        for (JarApp app : supervisor.lstApp()) {
            boolean flagRunning = app.isRunning();
            lstOut.add(new SetupControl.AppState(app.name(), mapUnit.get(app.name()),
                    portsApp.nPortApp(app.name()), flagRunning, flagRunning && app.isHealthy(),
                    dirRun.resolve(STR_DIR_APPS).resolve(app.name()).resolve(STR_FILE_LOG_APP)));
        }
        return lstOut;
    }


    /** This setup, as {@link SetupControl} sees it. */
    private final class ControlTarget implements SetupControl.Target {

        @Override
        public String strName() {
            return setup.strName();
        }


        @Override
        public String strSplice() {
            return setup.strSplice();
        }


        @Override
        public List<String> lstParticipant() {
            return runner.ports().lstRoleLive();
        }


        @Override
        public String strIssuer() {
            return appIdentity == null ? null : SetupIdentity.strIssuer(nPortOidc());
        }


        @Override
        public List<SetupControl.AppState> lstApp() {
            return lstAppState();
        }


        @Override
        public List<SetupControl.NodeState> lstNode() {
            List<SetupControl.NodeState> lstOut = new ArrayList<>();
            LocalNetPorts portsNode = runner.ports();
            for (String strRole : portsNode.lstRoleLive()) {
                lstOut.add(new SetupControl.NodeState(strRole,
                        SetupControl.STR_KIND_PARTICIPANT, portsNode.nPortJson(strRole),
                        isAnswering(strUrl(portsNode.nPortValidator(strRole))
                                + STR_PATH_READY_VALIDATOR),
                        null, null));
            }
            for (Map.Entry<String, ScribeProcess> entry : mapPqsNow().entrySet()) {
                String strName = SetupPqs.strName(entry.getKey());
                ScribeProcess proc = entry.getValue();
                lstOut.add(new SetupControl.NodeState(strName, SetupControl.STR_KIND_PQS,
                        SetupPqs.nPortHealth(portsNode, entry.getKey()),
                        proc.isRunning() && proc.isReady(), null,
                        dirRun.resolve(STR_DIR_APPS).resolve(strName)
                                .resolve(STR_FILE_LOG_APP)));
            }
            if (appIdentity != null) {
                int nPortOidc = nPortOidc();
                lstOut.add(new SetupControl.NodeState(SetupIdentity.STR_NAME,
                        SetupControl.STR_KIND_IDENTITY, nPortOidc,
                        appIdentity.isRunning() && appIdentity.isHealthy(),
                        SetupIdentity.strIssuer(nPortOidc) + "/ui",
                        dirRun.resolve(STR_DIR_APPS).resolve(SetupIdentity.STR_NAME)
                                .resolve(STR_FILE_LOG_APP)));
            }
            return lstOut;
        }


        @Override
        public List<SetupControl.PageLink> lstPage() {
            List<SetupControl.PageLink> lstOut = new ArrayList<>();
            for (LocalNetUi.Site site : lstSiteEntry) {
                for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                    lstOut.add(new SetupControl.PageLink(vhost.strHost(),
                            strOriginPublic(vhost.strHost())));
                }
            }
            for (LocalNetUi.Page page : lstPageSplice) {
                lstOut.add(new SetupControl.PageLink(page.strTitle(), page.strUrl()));
            }
            return lstOut;
        }


        @Override
        public String strAct(String strVerb, String strApp) {
            return SetupRunner.this.strAct(strVerb, strApp);
        }


        @Override
        public List<SetupControl.SnapshotState> lstSnapshot() {
            return lstSnapshotState();
        }


        @Override
        public String strBusy() {
            return strBusy;
        }


        @Override
        public String strLastCycle() {
            return strLastCycle;
        }


        @Override
        public String strSnapshot(String strVerb, String strName) {
            return SetupRunner.this.strSnapshot(strVerb, strName);
        }


        @Override
        public String strFresh() {
            return SetupRunner.this.strFresh();
        }


        @Override
        public String strLoad(String strJson, String strSource) {
            return SetupRunner.this.strLoad(strJson, strSource);
        }


        @Override
        public String strExport() {
            return SetupRunner.this.strExport();
        }


        @Override
        public String strInit() {
            return strInitState();
        }
    }


    /**
     * @return where this install's identity provider listens
     */
    private int nPortOidc() {
        return SetupPorts.nPortOidc(nPortFirst);
    }


    /**
     * @return where this install's control interface listens
     */
    private int nPortControl() {
        return SetupPorts.nPortControl(nPortUiFirst);
    }


    /**
     * @throws SetupControl.BusyException while a snapshot cycle runs
     */
    private void requireIdle() {
        String strBusyNow = strBusy;
        if (strBusyNow != null)
            throw new SetupControl.BusyException("busy: " + strBusyNow);
    }


    /**
     * @param fileJarCanton the stock Canton jar the participants run in
     * @return its version as its name gives it, such as "3.8.1", or null
     *         when the name does not say
     */
    static String strCantonVersion(Path fileJarCanton) {
        Path fileName = fileJarCanton == null ? null : fileJarCanton.getFileName();
        if (fileName == null)
            return null;
        Matcher matcher = PAT_JAR_CANTON.matcher(fileName.toString());
        return matcher.matches() ? matcher.group(1) : null;
    }


    /**
     * @param strLines text of one or more lines, or null
     * @return the same on one line, the lines joined with "; "; null for null
     */
    static String strOneLine(String strLines) {
        if (strLines == null)
            return null;
        return String.join("; ", strLines.strip().split("\\R"));
    }


    /**
     * @return this setup's store: its name, Splice, Canton and port block
     */
    private Snapshots snapshots() {
        LocalNetRunner runnerHere = runner;
        return Snapshots.ofSetup(SnapshotRules.strKeyOfSetup(setup.strName(),
                setup.strSplice(), strCantonVersion(runnerHere.fileJarCanton()),
                nPortFirst, runnerHere.ports().nPortPostgres()));
    }


    /**
     * @return what a snapshot taken now records, and what one must agree
     *         with to be reset to
     */
    private Properties propsNow() {
        LocalNetRunner runnerHere = runner;
        List<String> lstUnitPqs = new ArrayList<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            if (unit.flagPqs())
                lstUnitPqs.add(unit.strName());
        }
        return SnapshotRules.propsOfSetup(setup.strName(), setup.strSplice(),
                strCantonVersion(runnerHere.fileJarCanton()), runnerHere.ports().lstRoleLive(),
                lstUnitPqs, nPortFirst,
                runnerHere.ports().nPortPostgres());
    }


    /**
     * @return every snapshot of this setup, by name, each with when it was
     *         taken and why it cannot be reset to, when it cannot
     */
    List<SetupControl.SnapshotState> lstSnapshotState() {
        List<SetupControl.SnapshotState> lstOut = new ArrayList<>();
        Snapshots snapshots = snapshots();
        Properties propsNow = propsNow();
        for (String strName : snapshots.lstNames()) {
            String strCreated = "";
            String strWhyNot;
            try {
                Properties propsWas = snapshots.read(strName);
                strCreated = propsWas.getProperty(Snapshots.STR_KEY_CREATED, "");
                strWhyNot = strOneLine(SnapshotRules.strDisagreement(propsWas, propsNow));
            }
            catch (IllegalStateException ex) {
                strWhyNot = ex.getMessage();
            }
            lstOut.add(new SetupControl.SnapshotState(strName, strCreated, strWhyNot));
        }
        return lstOut;
    }


    /**
     * A SNAPSHOT TAKEN, RESET TO OR DELETED - the class comment. A delete is
     * done when this returns; a save and a restore are STARTED, on a thread
     * of their own, and {@link SetupControl.Target#strBusy} and
     * {@link SetupControl.Target#strLastCycle} say how they go and went.
     *
     * @param strVerb save, restore or delete
     * @param strName the snapshot
     * @return what was done or started, one line
     * @throws IllegalArgumentException for a name that cannot be used, a
     *         snapshot there is not, one that does not fit this setup, or a
     *         verb there is not
     * @throws SetupControl.BusyException while another cycle runs or the
     *         setup stops
     */
    String strSnapshot(String strVerb, String strName) {
        Snapshots snapshots = snapshots();
        boolean flagSave = SetupControl.STR_VERB_SAVE.equals(strVerb);
        boolean flagDelete = SetupControl.STR_VERB_DELETE.equals(strVerb);
        if (!flagSave && !flagDelete && !SetupControl.STR_VERB_RESTORE.equals(strVerb))
            throw new IllegalArgumentException("save, restore or delete, not " + strVerb);
        if (flagSave) {
            String strWhyNot = SnapshotRules.strRefusalOfName(strName, snapshots.lstNames());
            if (strWhyNot != null)
                throw new IllegalArgumentException(strWhyNot);
        }
        else if (!snapshots.lstNames().contains(strName)) {
            throw new IllegalArgumentException("no snapshot is named " + strName);
        }
        if (!flagSave && !flagDelete) {
            String strWhyNot = strOneLine(SnapshotRules.strDisagreement(
                    snapshots.read(strName), propsNow()));
            if (strWhyNot != null)
                throw new IllegalArgumentException("the snapshot " + strName
                        + " does not fit this setup: " + strWhyNot);
        }
        String strWhat = flagDelete ? "deleting the snapshot " + strName
                : flagSave ? "saving the snapshot " + strName
                        : "resetting to the snapshot " + strName;
        synchronized (lock) {
            if (flagClosed)
                throw new SetupControl.BusyException("the setup is stopping");
            if (strBusy != null)
                throw new SetupControl.BusyException("busy: " + strBusy);
            strBusy = strWhat;
        }
        if (flagDelete) {
            try {
                snapshots.delete(strName);
            }
            finally {
                synchronized (lock) {
                    strBusy = null;
                }
            }
            return "snapshot deleted: " + strName;
        }
        Thread thread = new Thread(() -> cycle(flagSave, strName, strWhat), "setup-snapshot");
        thread.setDaemon(true);
        thread.start();
        return strWhat + ": the apps and the network stop and start again";
    }


    /**
     * RESET TO FRESH - the class comment: started on a thread of its own, as
     * a snapshot cycle is, and reported the same way.
     *
     * @return what was started, one line
     * @throws SetupControl.BusyException while a cycle or a load runs, or the
     *         setup stops
     */
    String strFresh() {
        String strWhat = "resetting to fresh";
        claimBusy(strWhat);
        Thread thread = new Thread(() -> cycleFresh(strWhat), "setup-fresh");
        thread.setDaemon(true);
        thread.start();
        return strWhat + ": the apps and the network stop, the ledger is deleted and a new"
                + " network is founded";
    }


    /**
     * @param strWhat what this cycle is, as {@link #strBusy} has it
     */
    private void cycleFresh(String strWhat) {
        String strOutcome;
        try {
            System.out.println("--- " + strWhat + ": stopping the apps and the network");
            LocalNetRunner runnerWas = stopStack();
            String strFailed = null;
            try {
                Snapshots.deleteTree(runnerWas.dirPgData());
            }
            catch (IllegalStateException ex) {
                strFailed = ex.getMessage();
            }
            System.out.println("--- " + strWhat + ": starting the network and the apps");
            startStack();
            strOutcome = strFailed == null ? "reset to fresh: a new network was founded"
                    : strWhat + " FAILED: " + strFailed
                            + "; the network and the apps were started again on what was left";
        }
        catch (RuntimeException ex) {
            strOutcome = strWhat + " FAILED: " + ex.getMessage();
        }
        releaseBusy(strOutcome);
    }


    /**
     * AN INIT FILE INTO A FRESH NETWORK - the class comment. Checked here
     * against the setup, then loaded on a thread of its own.
     *
     * @param strJson the file's text
     * @param strSource what it is called
     * @return what was started, one line
     * @throws IllegalArgumentException when the file does not fit the setup,
     *         or an init file was loaded into this network already
     * @throws SetupControl.BusyException while a cycle or a load runs
     */
    String strLoad(String strJson, String strSource) {
        SetupInit init = SetupInit.parse(strJson, setup);
        Path fileMarker = fileInitMarker();
        String strWas = SetupInitLoader.strMarker(fileMarker);
        if (strWas != null)
            throw new IllegalArgumentException("an init file was loaded into this network"
                    + " already (" + strWas + "); an init file loads into a fresh LabNet only:"
                    + " reset to fresh first");
        String strWhat = "loading the init file " + strSource;
        claimBusy(strWhat);
        Thread thread = new Thread(() -> runLoad(init, fileMarker, strSource, strWhat),
                "setup-load");
        thread.setDaemon(true);
        thread.start();
        return strWhat + ": " + init.lstParty().size() + " parties, " + init.lstUser().size()
                + " users, " + init.lstStep().size() + " steps";
    }


    /**
     * @param init the file, checked
     * @param fileMarker the marker in the cluster's directory
     * @param strSource what the file is called
     * @param strWhat what this load is, as {@link #strBusy} has it
     */
    private void runLoad(SetupInit init, Path fileMarker, String strSource, String strWhat) {
        String strOutcome;
        try {
            System.out.println("--- " + strWhat);
            SetupIdentity identity = appIdentity == null ? null
                    : new SetupIdentity(SetupIdentity.strIssuer(nPortOidc()));
            LocalNetPorts portsNode = runner.ports();
            strOutcome = "init file " + strSource + ": " + new SetupInitLoader(setup,
                    portsNode::nPortJson, System.out::println).load(init, identity, fileMarker,
                            strSource);
        }
        catch (IOException ex) {
            strOutcome = strWhat + " FAILED: " + ex.getMessage()
                    + (Files.exists(fileMarker) ? "; reset to fresh before loading again" : "");
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            strOutcome = strWhat + " FAILED: interrupted";
        }
        catch (RuntimeException ex) {
            strOutcome = strWhat + " FAILED: " + ex.getMessage();
        }
        releaseBusy(strOutcome);
    }


    /**
     * @return the running network's parties and users as an init file
     * @throws IllegalStateException when a participant refuses
     * @throws SetupControl.BusyException while a cycle or a load runs
     */
    String strExport() {
        requireIdle();
        try {
            return new SetupInitLoader(setup, runner.ports()::nPortJson, System.out::println)
                    .strExport();
        }
        catch (IOException ex) {
            throw new IllegalStateException("the export failed: " + ex.getMessage(), ex);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("the export was interrupted", ex);
        }
    }


    /**
     * @return what was loaded into the running network, one line; null for
     *         nothing
     */
    String strInitState() {
        return SetupInitLoader.strMarker(fileInitMarker());
    }


    /**
     * @return where the running cluster records an init file's load
     */
    private Path fileInitMarker() {
        return runner.dirPgData().resolve(SetupInit.STR_FILE_LOADED);
    }


    /**
     * @param strWhat what is about to run
     * @throws SetupControl.BusyException while something else runs, or the
     *         setup stops
     */
    private void claimBusy(String strWhat) {
        synchronized (lock) {
            if (flagClosed)
                throw new SetupControl.BusyException("the setup is stopping");
            if (strBusy != null)
                throw new SetupControl.BusyException("busy: " + strBusy);
            strBusy = strWhat;
        }
    }


    /**
     * @param strOutcome how it ended, one line
     */
    private void releaseBusy(String strOutcome) {
        System.out.println("--- " + strOutcome);
        strLastCycle = Instant.now().truncatedTo(ChronoUnit.SECONDS) + "  " + strOutcome;
        synchronized (lock) {
            strBusy = null;
        }
    }


    /**
     * ONE SNAPSHOT CYCLE, on its own thread: stop, copy, start. The network
     * is started again also when the copy failed.
     *
     * @param flagSave true to take the snapshot, false to reset to it
     * @param strName the snapshot
     * @param strWhat what this cycle is, as {@link #strBusy} has it
     */
    private void cycle(boolean flagSave, String strName, String strWhat) {
        String strOutcome;
        try {
            System.out.println("--- " + strWhat + ": stopping the apps and the network");
            LocalNetRunner runnerWas = stopStack();
            String strFailed = null;
            try {
                if (flagSave)
                    snapshots().save(strName, runnerWas.dirPgData(), propsNow());
                else
                    snapshots().restore(strName, runnerWas.dirPgData());
            }
            catch (IllegalArgumentException | IllegalStateException ex) {
                strFailed = ex.getMessage();
            }
            System.out.println("--- " + strWhat + ": starting the network and the apps");
            startStack();
            if (strFailed != null)
                strOutcome = strWhat + " FAILED: " + strFailed
                        + "; the network and the apps were started again";
            else
                strOutcome = flagSave ? "snapshot saved: " + strName
                        : "reset to the snapshot " + strName;
        }
        catch (RuntimeException ex) {
            strOutcome = strWhat + " FAILED: " + ex.getMessage();
        }
        System.out.println("--- " + strOutcome);
        strLastCycle = Instant.now().truncatedTo(ChronoUnit.SECONDS) + "  " + strOutcome;
        synchronized (lock) {
            strBusy = null;
        }
    }


    /**
     * Stops the apps, the units' PQS and the network, and waits until the
     * network's ports are free. The entry point, the control interface and
     * the identity provider are left running.
     *
     * @return the network that was stopped
     * @throws ProcessException when its ports do not come free
     */
    private LocalNetRunner stopStack() {
        if (supervisor != null)
            supervisor.stopAll(TIMEOUT_STOP);
        Map<String, ScribeProcess> mapWas;
        synchronized (mapPqs) {
            mapWas = new LinkedHashMap<>(mapPqs);
            mapPqs.clear();
        }
        for (ScribeProcess proc : mapWas.values()) {
            proc.stop(TIMEOUT_STOP);
        }
        LocalNetRunner runnerWas = runner;
        runnerWas.close();
        long nDeadline = System.nanoTime() + TIMEOUT_PORTS.toNanos();
        Map<String, Integer> mapOpen = LocalNetStatus.mapOpen(STR_HOST, runnerWas.ports());
        while (!mapOpen.isEmpty()) {
            if (System.nanoTime() - nDeadline >= 0)
                throw new ProcessException(mapOpen.size() + " ports of the stopped network"
                        + " are still held after " + TIMEOUT_PORTS.toSeconds()
                        + " s, among them " + mapOpen.keySet().iterator().next());
            try {
                Thread.sleep(N_MS_POLL_PORTS);
            }
            catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new ProcessException("interrupted waiting for the network's ports", ex);
            }
            mapOpen = LocalNetStatus.mapOpen(STR_HOST, runnerWas.ports());
        }
        return runnerWas;
    }


    /**
     * Starts a new network on the run directory as it is, prepares the units
     * and starts every app. The identity provider runs already.
     *
     * EITHER {@link #close} SEES THE NEW NETWORK OR THIS SEES THE STOP: the
     * network is assigned before the flag is read here, and close() sets the
     * flag before it reads the network.
     *
     * @throws StackService_i.StartException when the network does not come up
     * @throws ProcessException when a unit or an app does not, or a stop
     *         arrived meanwhile
     */
    private void startStack() {
        LocalNetRunner runnerNew = factoryRunner.get();
        runner = runnerNew;
        if (isClosed()) {
            runnerNew.close();
            throw new ProcessException("a stop was asked for meanwhile");
        }
        runnerNew.start();
        provision();
        if (supervisor != null) {
            if (isClosed())
                throw new ProcessException("a stop was asked for meanwhile");
            supervisor.startAll(TIMEOUT_APP);
        }
    }


    /**
     * WHAT THE APPS FIND WHEN THEY START - the class comment: per unit its
     * DARs on its participant, its users on the ledger and at the provider,
     * and per app server a ledger user and a client. The provider is up
     * already ({@link #startIdentity}). One line is printed per DAR, user
     * and client.
     *
     * A SECOND START ON A KEPT NETWORK changes nothing on the ledger: a user
     * that exists is left alone. At the provider a user is put again and a
     * client is replaced, with the secret of this start.
     *
     * @throws ProcessException when the provider does not come up, a
     *         participant does not join or refuses, or a stop arrives
     */
    private void provision() {
        SetupIdentity identity = null;
        if (appIdentity != null) {
            identity = new SetupIdentity(SetupIdentity.strIssuer(nPortOidc()));
        }
        else if (!SetupIdentity.STR_PROVIDER.equals(setup.strIdentityProvider())) {
            System.out.println("identity.provider " + setup.strIdentityProvider()
                    + " is not run by LabNet: no user or client is registered there");
        }
        try {
            for (SetupDescription.Unit unit : setup.lstUnit()) {
                if (isClosed())
                    throw new ProcessException("a stop was asked for while preparing "
                            + unit.strName());
                provision(unit, identity);
            }
        }
        catch (IOException ex) {
            throw new ProcessException(ex.getMessage(), ex);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ProcessException("interrupted while preparing the units", ex);
        }
    }


    /**
     * @param unit one unit
     * @param identity the provider, or null when the setup runs none
     */
    private void provision(SetupDescription.Unit unit, SetupIdentity identity)
            throws IOException, InterruptedException {
        String strUnit = unit.strName();
        if (!unit.lstDar().isEmpty() || !unit.lstUser().isEmpty()) {
            SetupLedger ledger = SetupLedger.ofBundle(runner.ports().nPortJson(strUnit));
            ledger.awaitJoined(TIMEOUT_JOIN);
            for (Path fileDar : unit.lstDar()) {
                ledger.uploadDar(fileDar);
                System.out.println("  dar    " + strUnit + "  " + fileDar.getFileName()
                        + "  uploaded");
            }
            for (String strUser : unit.lstUser()) {
                String strParty = ledger.strCreateUser(strUser);
                System.out.println("  user   " + strUnit + "  " + strUser + "  on the ledger: "
                        + (strParty == null ? "exists" : "created, party " + strParty));
            }
            // AN APP SERVER'S OWN USER, named as the app, on the party of
            // `apps[].user` - format 2, section 8.
            for (SetupDescription.App app : unit.lstApp()) {
                if (app.strUser() == null)
                    continue;
                String strPartyApp = ledger.strPartyOf(app.strUser());
                if (strPartyApp == null)
                    throw new IOException(strUnit + ": the user " + app.strUser()
                            + " has no primary party on the ledger, so " + app.strName()
                            + " cannot act as it");
                boolean flagNew = ledger.createUserOn(app.strName(), strPartyApp);
                System.out.println("  user   " + strUnit + "  " + app.strName()
                        + "  on the ledger: " + (flagNew ? "created" : "exists")
                        + ", acts as " + app.strUser() + ", party " + strPartyApp);
            }
        }
        if (unit.flagPqs())
            startPqs(strUnit);
        if (identity == null)
            return;
        for (String strUser : unit.lstUser()) {
            identity.putUser(strUser);
            System.out.println("  user   " + strUnit + "  " + strUser
                    + "  at Raposza OIDC: registered, password " + SetupIdentity.STR_PASSWORD);
        }
        List<String> lstRedirect = lstRedirect(unit);
        for (SetupDescription.App app : unit.lstApp()) {
            String strSecret = mapSecretClient.get(app.strName());
            if (strSecret == null)
                continue;
            List<String> lstRedirectApp = new ArrayList<>(lstRedirect);
            String strRedirect = strUrlRedirect(unit, app.strName(), setup.strDomainWeb(),
                    this::strOriginPublic);
            if (strRedirect != null)
                lstRedirectApp.add(strRedirect);
            identity.putClient(app.strName(), strSecret, lstRedirectApp);
            System.out.println("  client " + strUnit + "  " + app.strName()
                    + "  at Raposza OIDC: registered, " + (lstRedirectApp.isEmpty()
                            ? "no redirect" : String.join(" ", lstRedirectApp)));
        }
    }


    /**
     * A UNIT'S PQS, started and waited for - the class comment. One line is
     * printed for what runs and one when it is ready.
     *
     * @param strUnit the unit
     * @throws ProcessException when scribe does not start or does not report
     *         ready in the spec's time
     */
    private void startPqs(String strUnit) {
        String strName = SetupPqs.strName(strUnit);
        PqsSpec spec = SetupPqs.spec(SetupPqs.strCantonLine(runner.fileJarCanton()), strUnit)
                .withHeapMb(runner.memory().nHeapPqs());
        runner.ensureDatabase(spec.databaseName());
        ScribeProcess proc = SetupPqs.process(spec, runner.ports(), strUnit,
                dirRun.resolve(STR_DIR_APPS).resolve(strName));
        proc.useProcessors(runner.memory().nProcessor());
        proc.addOutputListener(strLine -> log(strName, strLine));
        System.out.println("  pqs    " + strUnit + "  " + spec.describe());
        if (!spec.isReal() && spec.strWhyMock() != null)
            System.out.println("  pqs    " + strUnit + "  THE MOCK RUNS, not scribe: "
                    + spec.strWhyMock());
        synchronized (mapPqs) {
            mapPqs.put(strUnit, proc);
        }
        requireNotClosed();
        proc.start();
        if (isClosed())
            proc.stop(TIMEOUT_STOP);
        requireNotClosed();
        if (!proc.awaitReady(spec.timeoutReady()))
            throw new ProcessException("the PQS of " + strUnit + " did not report ready in "
                    + spec.timeoutReady().toSeconds() + " s; its log is "
                    + dirRun.resolve(STR_DIR_APPS).resolve(strName).resolve(STR_FILE_LOG_APP));
        System.out.println("  pqs    " + strUnit + "  ready, health port "
                + SetupPqs.nPortHealth(runner.ports(), strUnit));
    }


    /**
     * @return every unit's PQS as it is now, by unit, in start order
     */
    private Map<String, ScribeProcess> mapPqsNow() {
        synchronized (mapPqs) {
            return new LinkedHashMap<>(mapPqs);
        }
    }


    /**
     * A UNIT'S PQS RUNS AND LOGS UNDER `pqs-<unit>`, so no app may hold that
     * name in a setup where that unit has PQS.
     *
     * @param setup the setup
     * @throws IllegalArgumentException when an app does
     */
    static void requirePqsNamesFree(SetupDescription setup) {
        Set<String> setNamePqs = new LinkedHashSet<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            if (unit.flagPqs())
                setNamePqs.add(SetupPqs.strName(unit.strName()));
        }
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (SetupDescription.App app : unit.lstApp()) {
                if (setNamePqs.contains(app.strName()))
                    throw new IllegalArgumentException("no app may be named " + app.strName()
                            + ": that unit's PQS runs under it");
            }
        }
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            if (setNamePqs.contains(standalone.strName()))
                throw new IllegalArgumentException("no standalone app may be named "
                        + standalone.strName() + ": that unit's PQS runs under it");
        }
    }


    /**
     * THE PROVIDER COMPARES A REDIRECT URI AS A WHOLE STRING, so the front's
     * origin is given with and without the trailing slash.
     *
     * @param unit one unit
     * @return where a sign-in of its apps' clients may return to: its front, as a
     *         browser opens it through the entry point; empty without one
     */
    List<String> lstRedirect(SetupDescription.Unit unit) {
        List<String> lstOut = new ArrayList<>();
        if (unit.front() == null)
            return lstOut;
        String strOrigin = strOriginPublic(LocalNetUi.strHostIn(unit.front().strHost(),
                setup.strDomainWeb()));
        lstOut.add(strOrigin);
        lstOut.add(strOrigin + "/");
        return lstOut;
    }


    /**
     * WHERE AN APP SERVER'S OWN SIGN-IN RETURNS - format 2, section 3: its
     * front, then the first prefix that is forwarded to it, then
     * {@link SetupIdentity#STR_PATH_CALLBACK}.
     *
     * @param unit the app's unit
     * @param strApp the app server
     * @param strDomain what the pages' names end in
     * @param originPublic a page's host name to its origin as a browser opens
     *        it
     * @return the address, or null when nothing is forwarded to the app
     */
    static String strUrlRedirect(SetupDescription.Unit unit, String strApp, String strDomain,
            UnaryOperator<String> originPublic) {
        if (unit.front() == null)
            return null;
        for (Map.Entry<String, String> entry : unit.front().mapForward().entrySet()) {
            if (!strApp.equals(entry.getValue()))
                continue;
            String strPrefix = entry.getKey();
            while (strPrefix.endsWith("/")) {
                strPrefix = strPrefix.substring(0, strPrefix.length() - 1);
            }
            return originPublic.apply(LocalNetUi.strHostIn(unit.front().strHost(), strDomain))
                    + strPrefix + SetupIdentity.STR_PATH_CALLBACK;
        }
        return null;
    }


    /**
     * @param strHost a page's host name
     * @return its origin as a browser opens it: the install's
     *         `web.public.scheme` and `web.public.port`, by default http on
     *         the entry point's own port
     */
    String strOriginPublic(String strHost) {
        return LocalNetUi.strOrigin(strSchemePublic, strHost,
                nPortPublic > 0 ? nPortPublic : portsApp.nPortEntry());
    }


    /**
     * @return what is up and where: the fronts as a browser opens them, the
     *         apps with their ports and logs
     */
    public List<String> lstLineSummary() {
        List<String> lstOut = new ArrayList<>();
        lstOut.add("=== setup " + setup.strName() + ", Splice " + setup.strSplice());
        lstOut.add("--- participants: " + String.join(", ", runner.ports().lstRoleLive()));
        lstOut.add("  login  " + webLogin.strSummary());
        if (appIdentity != null) {
            lstOut.add("  oidc   " + SetupIdentity.strIssuer(nPortOidc()) + "/ui  "
                    + SetupIdentity.STR_ADMIN_USER + " / " + SetupIdentity.STR_PASSWORD + "  "
                    + dirRun.resolve(STR_DIR_APPS).resolve(SetupIdentity.STR_NAME)
                            .resolve(STR_FILE_LOG_APP));
            lstOut.add("  oidc   " + strOriginPublic(LocalNetUi.strHostIn(
                    SetupIdentity.STR_HOST_LABEL, setup.strDomainWeb()))
                    + "  a person's sign-in and sign-out only");
        }
        for (LocalNetUi.Site site : lstSiteEntry) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                lstOut.add(strLineFront(strOriginPublic(vhost.strHost()), webLogin
                        .accountOf(vhost.strHost(), mapRoleHost.get(vhost.strHost()))));
            }
        }
        for (LocalNetUi.Page page : lstPageSplice) {
            WebLogin.Account account = webLogin.accountOf(
                    String.valueOf(URI.create(page.strUrl()).getHost()), page.strRole());
            lstOut.add("  page   " + page.strUrl() + "  " + page.strTitle()
                    + (account.flagOwn() ? "  user " + account.strUser() : ""));
        }
        for (String strUnit : mapPqsNow().keySet()) {
            lstOut.add("  pqs    " + strUnit + "  "
                    + SetupPqs.strUrlJdbc(runner.ports().nPortPostgres(), strUnit) + "  "
                    + dirRun.resolve(STR_DIR_APPS).resolve(SetupPqs.strName(strUnit))
                            .resolve(STR_FILE_LOG_APP));
        }
        for (Map.Entry<String, Integer> entry : portsApp.mapPortApp().entrySet()) {
            lstOut.add("  app    " + entry.getKey() + "  " + strUrl(entry.getValue().intValue())
                    + "  " + dirRun.resolve(STR_DIR_APPS).resolve(entry.getKey())
                            .resolve(STR_FILE_LOG_APP));
        }
        return lstOut;
    }


    /**
     * Stops the entry point, the apps and the network, in that order. Safe
     * to call twice, and not held up by a {@link #start} in another thread:
     * the supervisor and the network each end a start that sees a stop.
     */
    @Override
    public void close() {
        synchronized (lock) {
            if (flagClosed)
                return;
            flagClosed = true;
        }
        LocalNetWeb web = webEntry;
        if (web != null)
            web.stop();
        SetupControl controlHere = control;
        if (controlHere != null)
            controlHere.stop();
        if (supervisor != null)
            supervisor.stopAll(TIMEOUT_STOP);
        for (ScribeProcess proc : mapPqsNow().values()) {
            proc.stop(TIMEOUT_STOP);
        }
        if (appIdentity != null)
            appIdentity.stop(TIMEOUT_STOP);
        runner.close();
        synchronized (mapLog) {
            for (Writer writer : mapLog.values()) {
                try {
                    writer.close();
                }
                catch (IOException ex) {
                    // nothing left to do with it
                }
            }
            mapLog.clear();
        }
    }


    /**
     * One line of an app's output, appended to its log and flushed: the
     * process is normally stopped with Ctrl-C, and the last lines are the
     * ones being looked for.
     *
     * @param strName the app
     * @param strLine the line
     */
    private void log(String strName, String strLine) {
        synchronized (mapLog) {
            try {
                Writer writer = mapLog.get(strName);
                if (writer == null) {
                    Path dirApp = dirRun.resolve(STR_DIR_APPS).resolve(strName);
                    Files.createDirectories(dirApp);
                    writer = Files.newBufferedWriter(dirApp.resolve(STR_FILE_LOG_APP),
                            StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                    mapLog.put(strName, writer);
                }
                writer.write(strLine);
                writer.write(System.lineSeparator());
                writer.flush();
            }
            catch (IOException ex) {
                // A log that cannot be written must not take the app with it.
            }
        }
    }


    /**
     * EACH FRONT, ASKED FOR `/` THROUGH THE ENTRY POINT'S OWN SOCKET, the
     * vhost in the Host header, so no name has to resolve - what
     * {@link LocalNetWeb#lstCheck} does for Splice's pages. Any status but
     * 502 means the entry point answered and, for a forwarded path, that the
     * app behind it did; what an app says to `/` is its own business.
     *
     * @return one line per front; empty before the start and without fronts
     */
    public List<String> lstLineEntryCheck() {
        List<String> lstOut = new ArrayList<>();
        LocalNetWeb web = webEntry;
        if (web == null)
            return lstOut;
        for (LocalNetUi.Site site : lstSiteEntry) {
            for (LocalNetUi.Vhost vhost : site.lstVhost()) {
                int nStatus = nStatusVia(LocalNetWeb.strHostDial(strBind), site.nPort(),
                        vhost.strHost(), web.strCookieCheck());
                lstOut.add("  entry  " + vhost.strHost() + "  GET / -> "
                        + (nStatus == 0 ? "NO ANSWER" : String.valueOf(nStatus)));
            }
        }
        return lstOut;
    }


    /**
     * @param strDial the address the entry point is reached on
     * @param nPort the entry port
     * @param strHostVhost the vhost to ask for
     * @param strCookie the header line that signs the check in, or empty
     * @return the HTTP status, or 0 when nothing answered
     */
    private static int nStatusVia(String strDial, int nPort, String strHostVhost,
            String strCookie) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(strDial, nPort), 2000);
            socket.setSoTimeout(10000);
            OutputStream stream = socket.getOutputStream();
            stream.write(("GET / HTTP/1.1\r\nHost: " + strHostVhost + "\r\n" + strCookie
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            stream.flush();
            String[] arrPart = new String(socket.getInputStream().readNBytes(64),
                    StandardCharsets.ISO_8859_1).split(" ");
            return arrPart.length >= 2 ? Integer.parseInt(arrPart[1]) : 0;
        }
        catch (IOException | NumberFormatException ex) {
            return 0;
        }
    }


    private static String strUrl(int nPort) {
        return "http://" + STR_HOST + ":" + nPort;
    }
}
