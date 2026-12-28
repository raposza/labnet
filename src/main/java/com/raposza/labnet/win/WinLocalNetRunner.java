// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet.win;

import com.raposza.runtime.db.SandboxPostgres;
import com.raposza.labnet.CantonImage;
import com.raposza.labnet.LocalNetMemory;
import com.raposza.labnet.LocalNetProbe;
import com.raposza.labnet.LocalNetSpec;
import com.raposza.labnet.LocalNetStager;
import com.raposza.labnet.LocalNetStatus;
import com.raposza.labnet.LocalNetToken;
import com.raposza.labnet.LocalNetUi;
import com.raposza.labnet.LocalNetWeb;
import com.raposza.labnet.StopHook;
import com.raposza.labnet.WebLogin;

import com.raposza.labnet.win.jdbc.WinPgDataSource;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * LabNet on Windows, with no Docker and no POSIX shell.
 *
 * This is LocalNetRunner's orchestration with two steps replaced, and nothing
 * else. Every other part of the stack is the published one, called through its
 * public API, so a change there reaches this runner without being copied.
 *
 * <h2>What is different, and why</h2>
 *
 * <b>THE SPLICE NAMESPACE IS LAUNCHED AS A JVM, NOT AS bin/splice-node.</b>
 * That file is a {@code #!/bin/sh} script and it is the only thing in the
 * bundle's {@code bin/}. Its own final statement is
 * {@code exec java -XX:+CrashOnOutOfMemoryError -Dprog.home=... -Dprog.version=...
 * -cp $PROG_HOME/lib/splice-node.jar org.lfdecentralizedtrust.splice.SpliceApp "$@"},
 * which is reproduced here. {@code prog.revision} is a per-release git sha the
 * script has baked in and nothing on this side can derive, so it is not set.
 *
 * <b>THE STAGED HOCON IS REWRITTEN TO FORWARD SLASHES.</b> LocalNetStager
 * substitutes the staging root into {@code include file("...")}, and a
 * backslash inside a HOCON quoted string introduces an escape - so a Windows
 * path turns {@code \n} into a newline and hits {@code \U}, which is not an
 * escape at all. Only the injected path is rewritten, matched literally, so
 * nothing else in the bundle's own configuration is touched. Java on Windows
 * opens a forward-slash path perfectly well.
 *
 * <b>THE REFERENCE SEQUENCER DRIVER'S STORAGE IS IN MEMORY by default.</b> The
 * driver carries its own StorageConfig, separate from the node's, and its
 * migration lock sends a client_connection_check_interval of 5s that
 * PostgreSQL for Windows refuses - with no configuration path anywhere on the
 * driver's config class to turn it off. Under type=memory the driver opens no
 * connection at all, so there is nothing to refuse. The cost is that the
 * blocks are not durable across a restart; --driver-store postgres puts the
 * vendor behaviour back. Nothing else in the stack is affected: the sequencer
 * NODES keep their postgres storage, and so does everything else.
 *
 * <b>THE READINESS GATE IS LONGER by default</b> and settable with
 * RAPOSZA_GATE_MINUTES. <b>max_connections</b> is settable with
 * RAPOSZA_PG_MAX_CONNECTIONS, default the same 1000 the published runner asks
 * for.
 *
 * <b>THE HEAPS AND THE POOLS ARE LABNET'S DEFAULTS</b>, {@link LocalNetMemory},
 * for its three participants. A heap limit in JAVA_TOOL_OPTIONS replaces them.
 *
 * <h2>What a stop actually does here</h2>
 *
 * {@code Process.destroy()} on Windows is TerminateProcess: there is no
 * SIGTERM, so Canton and Splice are cut off rather than asked to stop. On a
 * disposable VM with a fresh cluster per run that costs nothing; on a run
 * started with --keep it is the reason the next one may not resume.
 *
 * Author Claude/bentzn
 * Generated 2026-08-27T00:00:00Z
 */
public final class WinLocalNetRunner implements AutoCloseable {

    private static final String STR_HOST = "127.0.0.1";

    private static final String STR_ENV_TOOL_OPTIONS = "JAVA_TOOL_OPTIONS";

    private static final LocalNetMemory MEMORY = LocalNetMemory.ofDefaults();

    private static final String STR_NS_CANTON = "canton";

    private static final String STR_NS_SPLICE = "splice";

    private static final String[] ARR_ROLE = { "sv", "app-provider", "app-user" };

    /**
     * The canton namespace's participant nodes, which are named for the roles
     * but are a different tree: LocalNetSpec.mapDatabases points at the same
     * three under canton.participants.
     */
    private static final String[] ARR_PARTICIPANT = { "sv", "app-provider", "app-user" };

    /**
     * Every canton node, as the tree it sits under and its name. The same seven
     * that LocalNetSpec.mapDatabases points at a database each.
     */
    private static final String[][] ARR_NODE_TREE = {
            { "participants", "sv" },
            { "participants", "app-provider" },
            { "participants", "app-user" },
            { "sequencers", "sequencer" },
            { "sequencers", "app-sequencer" },
            { "mediators", "mediator" },
            { "mediators", "app-mediator" } };

    private static final int N_PORT_PG = LocalNetSpec.N_PORT_PG;

    /** Read off bin/splice-node, not recalled. */
    private static final String STR_MAIN_SPLICE = "org.lfdecentralizedtrust.splice.SpliceApp";

    /** Read off bin/splice-node: PROG_VERSION is the jar name, literally. */
    private static final String STR_PROG_VERSION = "splice-node.jar";

    private static final String STR_JAR_SPLICE = "lib/splice-node.jar";

    /** What Canton is told to ask the postmaster for. See mapNoConnectionCheck. */
    private static final String STR_CCCI_OFF = "0s";

    /** The two sequencer nodes, each carrying its own reference driver. */
    private static final String[] ARR_SEQUENCER = { "sequencer", "app-sequencer" };

    private static final String STR_STORE_MEMORY = "memory";

    private static final String STR_STORE_POSTGRES = "postgres";

    /** Not an exit status. See main. */
    private static final int N_RC_PARKED = -1;

    private final Path dirBundle;
    private final Path dirRun;
    private final CantonImage image;
    private final boolean flagFresh;
    private final boolean flagOnce;
    private final boolean flagUi;
    private final String strDriverStore;
    private final LocalNetStager stager;
    private final List<Process> lstProcess = new ArrayList<>();

    /** Whether the shim is on Canton's classpath. Decided at the top of run(). */
    private volatile boolean flagShim;

    private SandboxPostgres postgres;
    private LocalNetWeb web;
    private List<LocalNetUi.Site> lstSiteWeb = List.of();
    private volatile boolean flagClosed;

    /**
     * @param dirBundle the extracted splice-node bundle
     * @param dirRun where the staged conf, the logs and the cluster live
     * @param image where stock Canton and the image-only conf are banked
     * @param flagFresh delete the run directory, cluster included, first
     * @param flagOnce probe once and stop rather than parking
     * @param flagUi serve the bundle's web UIs
     * @param strDriverStore memory or postgres, for the reference driver only
     */
    public WinLocalNetRunner(Path dirBundle, Path dirRun, CantonImage image, boolean flagFresh,
            boolean flagOnce, boolean flagUi, String strDriverStore) {
        this.dirBundle = dirBundle.toAbsolutePath().normalize();
        this.dirRun = dirRun.toAbsolutePath().normalize();
        this.image = image;
        this.flagFresh = flagFresh;
        this.flagOnce = flagOnce;
        this.flagUi = flagUi;
        this.strDriverStore = strDriverStore;
        this.stager = new LocalNetStager(this.dirBundle, this.dirRun);
    }


    public static void main(String[] args) throws Exception {
        int nRc = nRun(args);
        if (nRc == N_RC_PARKED)
            return;
        System.exit(nRc);
    }


    /**
     * @param args the command line
     * @return 0 up and clean, 1 a gate or the probe failed, 2 nothing was
     *         started, N_RC_PARKED the stack is up and the hook owns the exit
     */
    private static int nRun(String[] args) throws Exception {
        List<String> lstArg = new ArrayList<>();
        boolean flagFresh = false;
        boolean flagOnce = false;
        boolean flagUi = true;
        String strDriverStore = STR_STORE_POSTGRES;
        Path fileJarPinned = null;
        for (int cntArg = 0; cntArg < args.length; cntArg++) {
            String strArg = args[cntArg];
            if ("--fresh".equals(strArg)) {
                flagFresh = true;
            }
            else if ("--once".equals(strArg)) {
                flagOnce = true;
            }
            else if ("--no-ui".equals(strArg)) {
                flagUi = false;
            }
            else if ("--driver-store".equals(strArg)) {
                if (cntArg + 1 >= args.length) {
                    System.out.println("--driver-store needs " + STR_STORE_MEMORY + " or "
                            + STR_STORE_POSTGRES);
                    return 2;
                }
                strDriverStore = args[++cntArg];
            }
            else if (strArg.startsWith("--driver-store=")) {
                strDriverStore = strArg.substring("--driver-store=".length());
            }
            else if ("--canton-jar".equals(strArg)) {
                if (cntArg + 1 >= args.length) {
                    System.out.println("--canton-jar needs a path");
                    return 2;
                }
                fileJarPinned = Path.of(args[++cntArg]);
            }
            else if (strArg.startsWith("--canton-jar=")) {
                fileJarPinned = Path.of(strArg.substring("--canton-jar=".length()));
            }
            else {
                lstArg.add(strArg);
            }
        }
        if (lstArg.isEmpty()) {
            System.out.println("usage: WinLocalNetRunner <splice-version|bundle-path> [rundir]"
                    + " [--fresh] [--once] [--no-ui] [--canton-jar <path>]");
            System.out.println("   eg: WinLocalNetRunner 0.7.4 --fresh");
            System.out.println("   the stack STAYS UP until Ctrl-C unless --once is given");
            System.out.println("   --fresh      deletes the run directory, cluster included");
            System.out.println("   --once       probes once, stops the stack, exits 0 or 1");
            System.out.println("   --no-ui      serves no web pages; the ledger is unaffected");
            System.out.println("   --driver-store  " + STR_STORE_POSTGRES
                    + " (default) or " + STR_STORE_MEMORY + ", the reference driver's store");
            System.out.println("   --canton-jar runs THAT Canton instead of the newest in "
                    + CantonImage.STR_ENV_DIR);
            return 2;
        }

        if (!STR_STORE_MEMORY.equals(strDriverStore)
                && !STR_STORE_POSTGRES.equals(strDriverStore)) {
            System.out.println("--driver-store is " + STR_STORE_MEMORY + " or "
                    + STR_STORE_POSTGRES + ", not: " + strDriverStore);
            return 2;
        }

        if (fileJarPinned != null && !Files.isRegularFile(fileJarPinned)) {
            System.out.println("NOT A FILE: " + fileJarPinned);
            return 2;
        }

        Path dirBundle = Path.of(lstArg.get(0));
        if (!Files.isDirectory(dirBundle)) {
            dirBundle = Path.of(System.getProperty("user.home"), ".splice", lstArg.get(0),
                    "splice-node");
        }

        // GATED ON THE JAR, NOT ON bin/splice-node. The published runner asks
        // whether that shell script is executable, which is the right question
        // where it runs it and the wrong one here: nothing on this path ever
        // executes it, and Files.isExecutable on NTFS answers about an ACL
        // rather than about whether Windows can start the file.
        Path fileJarSplice = dirBundle.resolve(STR_JAR_SPLICE);
        if (!Files.isRegularFile(fileJarSplice)) {
            System.out.println("NOT FOUND: " + fileJarSplice);
            return 2;
        }

        CantonImage image = CantonImage.fromEnvironment();
        if (fileJarPinned != null)
            image = image.withJar(fileJarPinned);
        if (image.fileJar() == null) {
            System.out.println("NO STOCK CANTON JAR in " + image.dir());
            System.out.println("the canton namespace does not run on splice-node.jar;");
            System.out.println("put canton-open-source-<version>.jar there, or set "
                    + CantonImage.STR_ENV_DIR);
            System.out.println("on this VM the dpm cache has one:");
            System.out.println("  %APPDATA%\\dpm\\cache\\components\\canton-open-source\\<v>\\");
            System.out.println("point --canton-jar at it, or copy it into the image directory");
            return 2;
        }

        Path dirRun = lstArg.size() > 1
                ? Path.of(lstArg.get(1))
                : Path.of(System.getProperty("user.home"), ".splice", "native-localnet");

        try (WinLocalNetRunner runner = new WinLocalNetRunner(dirBundle, dirRun, image, flagFresh,
                flagOnce, flagUi, strDriverStore)) {
            return runner.run();
        }
    }


    /**
     * @return 0, 1, 2 or N_RC_PARKED, per nRun
     */
    public int run() throws Exception {
        System.out.println("=== LabNet, Windows ===");
        System.out.println("bundle: " + dirBundle);
        System.out.println("canton: " + image.fileJar());
        System.out.println("rundir: " + dirRun);
        System.out.println("driver: " + strDriverStore + " (reference sequencer driver store)");
        flagShim = strMainCanton(image.fileJar()) != null && fileOwn() != null;
        System.out.println("shim:   " + (flagShim
                ? "on, both namespaces" : "OFF - falling back to -jar"));
        System.out.println("tmpdir: " + System.getProperty("java.io.tmpdir"));
        System.out.println(MEMORY.strSummary(ARR_ROLE.length));

        List<String> lstMissing = image.lstMissing();
        if (!lstMissing.isEmpty()) {
            System.out.println("  MISSING image-only conf, includes may not resolve: "
                    + String.join(", ", lstMissing));
        }

        Map<String, Integer> mapOpen = LocalNetStatus.mapOpen(STR_HOST);
        if (!mapOpen.isEmpty()) {
            System.out.println("=== ANOTHER LOCALNET IS RUNNING - nothing was touched");
            for (Map.Entry<String, Integer> entry : mapOpen.entrySet()) {
                System.out.println("  open  " + entry.getValue() + "  " + entry.getKey());
            }
            return 2;
        }

        if (flagFresh && Files.exists(dirRun)) {
            deleteTree(dirRun);
            System.out.println("--- deleted " + dirRun);
        }
        Files.createDirectories(dirRun);

        // BEFORE THE FIRST PROCESS: Ctrl-C during the start stops what it has
        // started - StopHook, ticket labnet-25. A return below leaves it in
        // place, and it finds nothing left to stop.
        StopHook hook = StopHook.install("winlocalnet-stop", this::close);
        startPostgres();
        Path fileCanton = stageOne(STR_NS_CANTON, image.lstConf());
        Path fileSplice = stageOne(STR_NS_SPLICE, List.of());

        launch(STR_NS_CANTON, fileCanton);
        launch(STR_NS_SPLICE, fileSplice);

        boolean flagUp = awaitGates();
        report(flagUp);
        if (!flagUp)
            return 1;

        startWeb();

        LocalNetProbe probe = new LocalNetProbe(STR_HOST, N_PORT_PG, stager);
        probe.runChecks();
        if (flagOnce) {
            boolean flagProbe = probe.printVerdict();
            close();
            return flagProbe ? 0 : 1;
        }
        park(probe, hook);
        return N_RC_PARKED;
    }


    /**
     * Ctrl-C is the only signal a parked process gets, and the JVM does not
     * wait for the main thread once the hooks have run, so the hook does the
     * stopping.
     *
     * @param probe the probe that has already run its checks
     * @param hook what stops the stack, in place since before the start
     */
    private void park(LocalNetProbe probe, StopHook hook) throws InterruptedException {
        printSummary();
        System.out.println();
        probe.printVerdict();
        System.out.println("=== LabNet is UP. Ctrl-C to stop.");
        hook.await();
    }


    /**
     * Stages the namespace, then makes the result parseable on Windows.
     *
     * @param strNamespace canton or splice
     * @param lstSeed image-only files copied in before the includes are rewritten
     * @return the staged app.conf
     */
    private Path stageOne(String strNamespace, List<Path> lstSeed) throws IOException {
        Path fileConf = stager.stage(strNamespace, lstSeed);
        int cntFix = cntUnbackslash(fileConf);
        System.out.println("--- staged " + strNamespace + ": " + fileConf
                + (cntFix > 0 ? "  (" + cntFix + " paths de-escaped)" : ""));
        List<String> lstLeft = stager.lstAbsoluteLeft(fileConf);
        if (lstLeft.isEmpty())
            return fileConf;
        System.out.println("  ABSOLUTE /app PATHS REMAIN - these will not resolve:");
        for (String strLeft : lstLeft) {
            System.out.println("    " + strLeft);
        }
        return fileConf;
    }


    /**
     * The staging root, and only the staging root, matched literally. A blanket
     * backslash replacement would reach the bundle's own values as well.
     *
     * @param fileConf a staged app.conf
     * @return how many occurrences were rewritten
     */
    private int cntUnbackslash(Path fileConf) throws IOException {
        String strDirWin = String.valueOf(fileConf.getParent());
        if (strDirWin.indexOf('\\') < 0)
            return 0;
        String strConf = Files.readString(fileConf, StandardCharsets.UTF_8);
        int cntHit = 0;
        int nAt = strConf.indexOf(strDirWin);
        while (nAt >= 0) {
            cntHit++;
            nAt = strConf.indexOf(strDirWin, nAt + strDirWin.length());
        }
        if (cntHit == 0)
            return 0;
        Files.writeString(fileConf, strConf.replace(strDirWin, strDirWin.replace('\\', '/')),
                StandardCharsets.UTF_8);
        return cntHit;
    }


    /**
     * Both namespaces are started as a JVM this process names itself. The
     * canton jar carries its own Main-Class; splice-node.jar does not, so its
     * main class and properties come off the bundle's own sh launcher.
     *
     * @param strNamespace canton or splice
     * @param fileConf that namespace's staged app.conf
     */
    private void launch(String strNamespace, Path fileConf) throws IOException {
        boolean flagCanton = STR_NS_CANTON.equals(strNamespace);
        List<String> lstCmd = new ArrayList<>();
        lstCmd.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        if (flagCanton && flagShim) {
            // -jar IGNORES -cp, so the shim cannot reach Canton that way. The
            // main class is read off the jar's own manifest rather than named.
            lstCmd.add("-cp");
            lstCmd.add(fileOwn() + File.pathSeparator + image.fileJar());
            lstCmd.add(strMainCanton(image.fileJar()));
        }
        else if (flagCanton) {
            lstCmd.add("-jar");
            lstCmd.add(image.fileJar().toString());
        }
        else {
            lstCmd.add("-XX:+CrashOnOutOfMemoryError");
            lstCmd.add("-Dprog.home=" + dirBundle);
            lstCmd.add("-Dprog.version=" + STR_PROG_VERSION);
            lstCmd.add("-cp");
            lstCmd.add(flagShim
                    ? fileOwn() + File.pathSeparator + dirBundle.resolve(STR_JAR_SPLICE)
                    : dirBundle.resolve(STR_JAR_SPLICE).toString());
            lstCmd.add(STR_MAIN_SPLICE);
        }
        lstCmd.add("daemon");
        if (flagCanton)
            lstCmd.add("--no-tty");
        lstCmd.add("-c");
        lstCmd.add(fileConf.toString());
        if (flagCanton) {
            // BESIDE app.conf - CantonImage.fileStaged.
            Path fileParam = fileConf.resolveSibling("parameters.conf");
            if (Files.isRegularFile(fileParam)) {
                lstCmd.add("-c");
                lstCmd.add(fileParam.toString());
            }
        }
        for (Map.Entry<String, String> entry : mapOverrides(strNamespace).entrySet()) {
            lstCmd.add("-C");
            lstCmd.add(entry.getKey() + "=" + entry.getValue());
        }
        Path fileLog = dirRun.resolve(strNamespace + ".log");
        lstCmd.add("--log-file-name");
        lstCmd.add(fileLog.toString());

        ProcessBuilder bld = new ProcessBuilder(lstCmd);
        bld.environment().putAll(stager.mapEnv(strNamespace));
        bld.environment().put(STR_ENV_TOOL_OPTIONS, MEMORY.strToolOptions(
                bld.environment().get(STR_ENV_TOOL_OPTIONS), strNamespace, ARR_ROLE.length));
        bld.redirectErrorStream(true);
        bld.redirectOutput(dirRun.resolve(strNamespace + ".out").toFile());
        requireOpen();
        Process process = bld.start();
        lstProcess.add(process);
        if (flagClosed)
            process.destroy();
        Files.writeString(dirRun.resolve(strNamespace + ".cmd"),
                String.join(" ", lstCmd) + System.lineSeparator(), StandardCharsets.UTF_8);
        System.out.println("--- launched " + strNamespace + " (" + fileLog + ")");
    }


    /**
     * @param strNamespace canton or splice
     * @return every -C key/value for that process
     */
    private Map<String, String> mapOverrides(String strNamespace) {
        Map<String, String> mapConf = new LinkedHashMap<>();
        mapConf.put("_storage.config.properties.portNumber", String.valueOf(N_PORT_PG));
        mapConf.putAll(MEMORY.mapOverride());
        mapConf.putAll(LocalNetSpec.mapDatabases(strNamespace));
        mapConf.putAll(mapStorageShim());
        if (STR_NS_CANTON.equals(strNamespace)) {
            mapConf.putAll(mapNoConnectionCheck());
            mapConf.putAll(mapDriverStore());
        }
        if (STR_NS_SPLICE.equals(strNamespace))
            mapConf.putAll(LocalNetSpec.mapHostOverrides(STR_HOST,
                    flagAdminClientConfig()));
        return mapConf;
    }


    /**
     * The bundle in hand decides, not its version number - the same read as
     * LocalNetRunner's. A bundle that cannot be read answers the older shape,
     * which every release before Splice 0.10 carries.
     *
     * @return whether this bundle puts the participant client's admin API
     *         under `client-config`
     */
    private boolean flagAdminClientConfig() {
        Path fileConf = stager.dirLocalnet().resolve("conf")
                .resolve(STR_NS_SPLICE).resolve("app.conf");
        try {
            return LocalNetSpec.flagAdminClientConfig(
                    Files.readString(fileConf, StandardCharsets.UTF_8));
        }
        catch (IOException | RuntimeException ex) {
            return false;
        }
    }


    /**
     * Puts WinPgDataSource in front of every storage in the canton namespace.
     *
     * SCOPED TO THE SEQUENCERS FIRST, AND THAT WAS TOO NARROW. The two of them
     * got through their migration lock, and app-mediator then raised the same
     * refusal - measured 2026-08-27, canton.log 09:18:43. Every canton node
     * opens a connId=db-migration locked connection, and every one of them
     * sends the DbLockedConnectionConfig default of 5s. The earlier reading
     * that the replication.connection-pool override had silenced the mediators
     * was wrong: the sequencers failed first and hid them.
     *
     * ONE KEY. Every node in this namespace writes storage = ${_storage}, and
     * so do both reference driver stores, so overriding the substitution source
     * reaches all of them. That mechanism is already measured here -
     * _storage.config.properties.portNumber is how the whole stack finds the
     * embedded cluster.
     *
     * BOTH namespaces. Scoping this to canton was too narrow for the same
     * reason scoping it to the sequencers was: once the canton side came up
     * clean, splice raised the identical PSQLException out of
     * ScanAppBootstrap.&lt;init&gt; - measured 2026-08-27. The splice namespace
     * carries its own _storage object, so the same key reaches its five apps,
     * and its JVM is given this jar on its classpath in launch().
     *
     * @return the one key, or nothing when the shim is not on the classpath
     */
    private Map<String, String> mapStorageShim() {
        Map<String, String> mapShim = new LinkedHashMap<>();
        if (!flagShim)
            return mapShim;
        mapShim.put("_storage.config.dataSourceClass", WinPgDataSource.class.getName());
        return mapShim;
    }


    /**
     * @param fileJar the stock canton jar
     * @return its declared Main-Class, or null when it declares none
     */
    private static String strMainCanton(Path fileJar) {
        try (JarFile jar = new JarFile(fileJar.toFile())) {
            Manifest manifest = jar.getManifest();
            return manifest == null ? null : manifest.getMainAttributes().getValue("Main-Class");
        }
        catch (IOException ex) {
            return null;
        }
    }


    /**
     * @return this jar, which is what carries the shim, or null when this is
     *         not running from a jar
     */
    private static Path fileOwn() {
        try {
            Path fileJar = Path.of(WinLocalNetRunner.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI());
            return Files.isRegularFile(fileJar) ? fileJar : null;
        }
        catch (URISyntaxException | RuntimeException ex) {
            return null;
        }
    }


    /**
     * Takes the reference sequencer driver off PostgreSQL.
     *
     * ReferenceSequencerDriver$Config.storage is a StorageConfig of its own,
     * reached at canton.sequencers.&lt;n&gt;.sequencer.config.storage, and the
     * shipped conf sets it to ${_storage} with its own currentSchema. The
     * node-level replication override does not reach it and its config class
     * declares no field that would - so its migration lock keeps the 5s
     * client_connection_check_interval that PostgreSQL for Windows refuses,
     * and retries forever rather than failing.
     *
     * type=memory removes the connection instead of the setting.
     * StorageConfig$Memory carries a raw Config and a DbParametersConfig, so
     * the postgres block already there merges underneath it and only the type
     * has to be named.
     *
     * @return one key per sequencer, or nothing under postgres
     */
    private Map<String, String> mapDriverStore() {
        Map<String, String> mapStore = new LinkedHashMap<>();
        if (!STR_STORE_MEMORY.equals(strDriverStore))
            return mapStore;
        for (String strSequencer : ARR_SEQUENCER) {
            mapStore.put("canton.sequencers." + strSequencer + ".sequencer.config.storage.type",
                    STR_STORE_MEMORY);
        }
        return mapStore;
    }


    /**
     * Stops Canton asking the postmaster for a connection check it cannot do.
     *
     * PostgreSQL built for Windows has no POLLRDHUP, so it refuses any nonzero
     * client_connection_check_interval and answers the SET with an ERROR. No
     * configuration file in the bundle or the image mentions the setting, which
     * is why grepping the staged tree for it finds nothing: every 5s here is a
     * constructor default read off the 3.5.12 config map.
     *
     * THREE SENDERS, not one. PostgresDataSourceConfig covers the ledger API
     * datasource and the indexer's, on participants only.
     * DbLockedConnectionConfig covers the locked connection every node kind
     * opens for its migration lock, and it is reached through
     * ReplicationConfig.connectionPool. app-sequencer retried against that one
     * for as long as it was left running, on 2026-08-27.
     *
     * NAMING THE SUB-KEY DOES NOT ENABLE REPLICATION. ReplicationConfig.enabled
     * is an Option defaulting to None and nothing here sets it.
     *
     * 0s rather than null. Canton reads the field through a non-negative finite
     * duration reader that converts an explicit null instead of taking it as
     * absence, and the whole config then fails to parse - measured
     * 2026-08-27, all six paths named back in the failure. 0 is what the
     * postmaster asks for in the same breath as it refuses 5000, so the SET
     * lands rather than being avoided.
     *
     * @return the -C key/value pairs, thirteen of them
     */
    private static Map<String, String> mapNoConnectionCheck() {
        Map<String, String> mapOff = new LinkedHashMap<>();
        for (String strNode : ARR_PARTICIPANT) {
            mapOff.put("canton.participants." + strNode
                    + ".ledger-api.postgres-data-source.client-connection-check-interval",
                    STR_CCCI_OFF);
            mapOff.put("canton.participants." + strNode
                    + ".parameters.ledger-api-server.indexer.postgres-data-source"
                    + ".client-connection-check-interval", STR_CCCI_OFF);
        }
        for (String[] arrNode : ARR_NODE_TREE) {
            mapOff.put("canton." + arrNode[0] + "." + arrNode[1]
                    + ".replication.connection-pool.connection"
                    + ".client-connection-check-interval", STR_CCCI_OFF);
        }
        return mapOff;
    }


    /**
     * @throws IllegalStateException when this runner has been stopped: a
     *         start in another thread starts nothing more
     */
    private void requireOpen() {
        if (flagClosed)
            throw new IllegalStateException("LabNet was stopped while it was starting");
    }


    private void startPostgres() {
        String strMax = strProp("RAPOSZA_PG_MAX_CONNECTIONS", "1000");
        System.out.println("--- PostgreSQL");
        postgres = new SandboxPostgres(N_PORT_PG, Duration.ofMinutes(4),
                dirRun.resolve("pgdata"), Map.of("max_connections", strMax));
        requireOpen();
        postgres.start();
        if (flagClosed)
            postgres.stop();
        requireOpen();
        System.out.println("  listening on " + postgres.host() + ":" + postgres.port());
        for (String strDb : LocalNetSpec.lstAllDatabases()) {
            postgres.ensureDatabase(strDb);
        }
        System.out.println("  databases: " + LocalNetSpec.lstAllDatabases().size()
                + ", max_connections " + strMax);
    }


    /**
     * @return whether every gate answered before the timeout
     */
    private boolean awaitGates() throws InterruptedException {
        Duration timeout = Duration.ofMinutes(nProp("RAPOSZA_GATE_MINUTES", 20));
        Map<String, Boolean> mapGate = new LinkedHashMap<>();
        for (String strGate : lstGates()) {
            mapGate.put(strGate, Boolean.FALSE);
        }
        System.out.println("--- waiting for " + mapGate.size() + " gates, up to "
                + timeout.toMinutes() + " min");

        Instant instEnd = Instant.now().plus(timeout);
        while (Instant.now().isBefore(instEnd)) {
            boolean flagAll = true;
            for (Map.Entry<String, Boolean> entry : mapGate.entrySet()) {
                if (Boolean.TRUE.equals(entry.getValue()))
                    continue;
                if (flagProbe(entry.getKey())) {
                    entry.setValue(Boolean.TRUE);
                    System.out.println("  UP   " + entry.getKey());
                }
                else {
                    flagAll = false;
                }
            }
            if (flagAll)
                return true;
            if (!flagAlive())
                break;
            Thread.sleep(5000L);
        }

        for (Map.Entry<String, Boolean> entry : mapGate.entrySet()) {
            if (!Boolean.TRUE.equals(entry.getValue()))
                System.out.println("  DOWN " + entry.getKey());
        }
        return false;
    }


    /**
     * @return every gate, as tcp:port or a URL
     */
    private List<String> lstGates() {
        List<String> lstGate = new ArrayList<>();
        String[] arrPrefix = { LocalNetSpec.STR_PREFIX_SV,
                LocalNetSpec.STR_PREFIX_APP_PROVIDER, LocalNetSpec.STR_PREFIX_APP_USER };
        for (String strPrefix : arrPrefix) {
            lstGate.add("tcp:" + strPrefix + LocalNetSpec.STR_SUFFIX_LEDGER);
        }
        lstGate.addAll(LocalNetSpec.mapReadyz(STR_HOST).values());
        return lstGate;
    }


    private boolean flagProbe(String strGate) {
        if (strGate.startsWith("tcp:")) {
            int nPort = Integer.parseInt(strGate.substring(4));
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(STR_HOST, nPort), 1000);
                return true;
            }
            catch (IOException ex) {
                return false;
            }
        }
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(strGate))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        }
        catch (IOException | InterruptedException ex) {
            return false;
        }
    }


    private boolean flagAlive() {
        for (Process process : lstProcess) {
            if (!process.isAlive()) {
                System.out.println("  a process exited early");
                return false;
            }
        }
        return true;
    }


    private void report(boolean flagUp) {
        System.out.println("=== " + (flagUp ? "ALL GATES UP" : "NOT UP"));
        if (flagUp)
            return;
        for (String strNamespace : new String[] { STR_NS_CANTON, STR_NS_SPLICE }) {
            for (String strSuffix : new String[] { ".log", ".out" }) {
                Path fileLog = dirRun.resolve(strNamespace + strSuffix);
                System.out.println("--- " + fileLog + " (tail)");
                try {
                    List<String> lstLine = Files.readAllLines(fileLog, StandardCharsets.UTF_8);
                    int nFrom = Math.max(0, lstLine.size() - 25);
                    for (int cntLine = nFrom; cntLine < lstLine.size(); cntLine++) {
                        System.out.println("  " + lstLine.get(cntLine));
                    }
                }
                catch (IOException ex) {
                    System.out.println("  unreadable: " + ex.getMessage());
                }
            }
        }
    }


    /**
     * A UI THAT CANNOT BIND DOES NOT TAKE THE STACK DOWN.
     */
    private void startWeb() {
        if (!flagUi) {
            System.out.println("--- web ui: off (--no-ui)");
            return;
        }
        Path dirWebUis = dirBundle.resolve("web-uis");
        if (!Files.isDirectory(dirWebUis)) {
            System.out.println("--- web ui NOT STARTED, no bundles at " + dirWebUis);
            return;
        }

        // LABNET'S LOGIN IN FRONT OF EVERY PAGE - ticket labnet-8.
        WebLogin login;
        try {
            login = WebLogin.ofHome(System.out::println);
        }
        catch (IOException | RuntimeException ex) {
            System.out.println("--- web ui NOT STARTED, LabNet's login could not be read or"
                    + " written: " + ex.getMessage());
            return;
        }
        System.out.println("--- web ui: " + login.strSummary());
        List<LocalNetUi.Site> lstSite = LocalNetUi.lstSite(STR_HOST, mapPortUi(), mapAudience(),
                mapLogin());
        LocalNetWeb webNew = new LocalNetWeb(STR_HOST, dirWebUis, lstSite,
                dirRun.resolve("web.log"), login);
        List<String> lstMissing = webNew.lstBundleMissing();
        if (!lstMissing.isEmpty())
            System.out.println("--- web ui: MISSING bundles " + String.join(", ", lstMissing));
        try {
            webNew.start();
            web = webNew;
            lstSiteWeb = lstSite;
            System.out.println("--- web ui up (" + webNew.fileLog() + ")");
        }
        catch (RuntimeException ex) {
            System.out.println("--- web ui NOT STARTED: " + ex.getMessage());
        }
    }


    private void printSummary() {
        System.out.println();
        System.out.println("=== HOW TO REACH IT ===");

        System.out.println("--- ports on " + STR_HOST);
        for (Map.Entry<String, Integer> entry : LocalNetSpec.mapPortRequired().entrySet()) {
            System.out.println("  " + entry.getValue() + "  " + entry.getKey());
        }
        for (String strRole : ARR_ROLE) {
            System.out.println("  " + LocalNetSpec.strPrefix(strRole)
                    + LocalNetSpec.STR_SUFFIX_JSON + "  " + strRole + " json ledger-api");
        }

        printWeb();

        System.out.println("--- postgresql");
        System.out.println("  jdbc:postgresql://" + STR_HOST + ":" + N_PORT_PG + "/<database>");
        System.out.println("  user postgres   password postgres   (trust auth)");
        System.out.println("  databases  " + String.join(", ", LocalNetSpec.lstAllDatabases()));

        Map<String, String> mapToken = new LinkedHashMap<>();
        for (String strRole : ARR_ROLE) {
            String strEnvRole = strRole.toUpperCase(Locale.ROOT).replace('-', '_');
            String strSubject = strEnv("AUTH_" + strEnvRole + "_VALIDATOR_USER_NAME",
                    LocalNetToken.STR_SUBJECT_LEDGER);
            String strAudience = strEnv("AUTH_" + strEnvRole + "_AUDIENCE",
                    LocalNetToken.STR_AUDIENCE);
            mapToken.putIfAbsent(strSubject + " " + strAudience,
                    LocalNetToken.mint(strSubject, strAudience));
        }

        System.out.println("--- jwt");
        System.out.println("  HS256, secret '" + LocalNetToken.STR_SECRET
                + "', claims sub and aud only, no expiry");
        for (Map.Entry<String, String> entry : mapToken.entrySet()) {
            String[] arrClaim = entry.getKey().split(" ", 2);
            System.out.println("  sub: " + arrClaim[0]);
            System.out.println("  aud: " + arrClaim[1]);
        }

        System.out.println("--- one call that works");
        System.out.println("  curl.exe -H \"Authorization: Bearer "
                + mapToken.values().iterator().next() + "\" http://" + STR_HOST + ":"
                + LocalNetSpec.strPrefix(ARR_ROLE[0]) + LocalNetSpec.STR_SUFFIX_JSON
                + "/v2/authenticated-user");
    }


    /**
     * The hosts file is the Windows one, which is the whole reason this is not
     * simply reused from the published runner's printer. On this platform the
     * OS resolver refuses every .localhost name on every run, and the browser
     * opens the page regardless - so the measurement is what matters here and
     * the advice is deliberately last.
     */
    private void printWeb() {
        if (web == null)
            return;
        System.out.println("--- web ui, open in a browser");
        System.out.println("  every page mints its own token in the browser: type the name");
        System.out.println("  below at the login box, no password - see the jwt section");
        List<LocalNetWeb.Check> lstCheck = web.lstCheck();
        int cntPage = 0;
        for (LocalNetUi.Page page : LocalNetUi.lstPage(lstSiteWeb)) {
            System.out.println("  " + strPad(page.strUrl(), 32) + strPad(page.strTitle(), 36)
                    + (page.strLogin() == null ? "no login" : "log in as  " + page.strLogin()));
            if (cntPage < lstCheck.size()) {
                LocalNetWeb.Check check = lstCheck.get(cntPage);
                System.out.println("      " + (check.flagOk() ? "OK     " : "FAULT  ")
                        + check.strNote());
            }
            cntPage++;
        }
        for (String strLine : LocalNetWeb
                .lstHostAdvice("C:\\Windows\\System32\\drivers\\etc\\hosts")) {
            System.out.println(strLine);
        }
    }


    private Map<String, Integer> mapPortUi() {
        Map<String, Integer> mapPort = new LinkedHashMap<>();
        mapPort.put("sv", nEnv("SV_UI_PORT", LocalNetUi.N_PORT_UI_SV));
        mapPort.put("app-provider",
                nEnv("APP_PROVIDER_UI_PORT", LocalNetUi.N_PORT_UI_APP_PROVIDER));
        mapPort.put("app-user", nEnv("APP_USER_UI_PORT", LocalNetUi.N_PORT_UI_APP_USER));
        return mapPort;
    }


    private Map<String, String> mapLogin() {
        Map<String, String> mapLogin = new LinkedHashMap<>();
        for (String strRole : ARR_ROLE) {
            String strEnvRole = strRole.toUpperCase(Locale.ROOT).replace('-', '_');
            mapLogin.put(strRole,
                    strEnv("AUTH_" + strEnvRole + "_WALLET_ADMIN_USER_NAME", strRole));
        }
        return mapLogin;
    }


    private Map<String, String> mapAudience() {
        Map<String, String> mapAudience = new LinkedHashMap<>();
        for (String strRole : ARR_ROLE) {
            String strEnvRole = strRole.toUpperCase(Locale.ROOT).replace('-', '_');
            mapAudience.put(strRole,
                    strEnv("AUTH_" + strEnvRole + "_AUDIENCE", LocalNetToken.STR_AUDIENCE));
        }
        return mapAudience;
    }


    /**
     * @param strKey an environment name the bundle's env files may carry
     * @param strFallback what was measured out of the 0.7.4 bundle
     * @return what the stager resolved, or the fallback
     */
    private String strEnv(String strKey, String strFallback) {
        try {
            String strValue = stager.mapEnv(STR_NS_SPLICE).get(strKey);
            return strValue == null || strValue.isBlank() ? strFallback : strValue;
        }
        catch (RuntimeException ex) {
            return strFallback;
        }
    }


    private int nEnv(String strKey, int nFallback) {
        try {
            return Integer.parseInt(strEnv(strKey, String.valueOf(nFallback)).trim());
        }
        catch (NumberFormatException ex) {
            return nFallback;
        }
    }


    /**
     * @param strKey a process environment name, not one of the bundle's
     * @param strFallback what to use when it is unset
     * @return the value
     */
    private static String strProp(String strKey, String strFallback) {
        String strValue = System.getenv(strKey);
        return strValue == null || strValue.isBlank() ? strFallback : strValue.trim();
    }


    private static int nProp(String strKey, int nFallback) {
        try {
            return Integer.parseInt(strProp(strKey, String.valueOf(nFallback)));
        }
        catch (NumberFormatException ex) {
            return nFallback;
        }
    }


    private String strPad(String strValue, int nWidth) {
        StringBuilder bld = new StringBuilder(strValue);
        while (bld.length() < nWidth) {
            bld.append(' ');
        }
        return bld.toString();
    }


    /**
     * RETRIED, because Windows refuses a delete while any handle is still open
     * and a postmaster that has just been terminated closes its files a moment
     * later than the process exits.
     *
     * @param dirGone the tree to remove
     */
    private static void deleteTree(Path dirGone) throws IOException, InterruptedException {
        IOException exLast = null;
        for (int cntTry = 0; cntTry < 5; cntTry++) {
            try {
                try (Stream<Path> strm = Files.walk(dirGone)) {
                    for (Path pathGone : strm.sorted((a, b) -> b.getNameCount() - a.getNameCount())
                            .toList()) {
                        Files.deleteIfExists(pathGone);
                    }
                }
                if (!Files.exists(dirGone))
                    return;
            }
            catch (IOException ex) {
                exLast = ex;
            }
            catch (UncheckedIOException ex) {
                exLast = ex.getCause();
            }
            Thread.sleep(1000L);
        }
        if (exLast != null)
            throw exLast;
        throw new IOException("could not delete " + dirGone);
    }


    @Override
    public synchronized void close() {
        if (flagClosed)
            return;
        flagClosed = true;
        if (web != null)
            web.stop();
        for (Process process : lstProcess) {
            process.destroy();
        }
        for (Process process : lstProcess) {
            try {
                process.waitFor(20, TimeUnit.SECONDS);
            }
            catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            if (process.isAlive())
                process.destroyForcibly();
        }
        if (postgres != null)
            postgres.stop();
    }
}
