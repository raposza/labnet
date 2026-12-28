// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.labnet.pqs.PqsInstallations;
import com.raposza.labnet.pqs.PqsResolution;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * ONE FILE THAT HOLDS A WHOLE SETUP, for a server that reaches neither the
 * Internet nor a Maven repository - his words of 2026-12-16 14:04: "build
 * and package a bundle on a laptop inside the gates (with access to at least
 * a limited amount of resources), SCP the install bundle that contains
 * everything to the server and just do it with that."
 *
 * <pre>
 *   on the laptop   java -cp ... com.raposza.labnet.SetupBundle demo.labnet.json
 *                   -> labnet-demo.tar.gz
 *   to the server   scp labnet-demo.tar.gz ...
 *   on the server   tar xzf labnet-demo.tar.gz
 *                   labnet-demo/bin/start.sh
 * </pre>
 *
 * WHAT IT HOLDS, under `labnet-NAME/`:
 *
 * <pre>
 *   bin/start.sh, bin/unit.sh, bin/bundle.env   the two scripts and what they read
 *   bin/classpath.txt                           this bundle's jars in lib/, in their order
 *   setups/NAME.labnet.json                     the description file
 *   setups/files/N/                             every file and web root it names by path
 *   lib/                                        LabNet and its dependencies: this JVM's classpath
 *   java/                                       the Java this JVM runs on (Linux only; --no-java)
 *   splice/VERSION/splice-node/                 the Splice bundle
 *   canton-image/                               the stock Canton jar and the image's conf
 *   oidc/                                       the Raposza OIDC app jar, when the setup runs it
 *   dpm/cache/components/scribe/, or scribe/    scribe, when a unit has PQS and this machine has one:
 *                                               where the DPM cache has it, or by `file.pqs`
 *   home/labnet/repository/                     every file the description names by coordinate
 *   instructions.md                             how to start this setup on the server, step by step
 *   SECRETS.txt                                 the secrets to set on the server: names, no value
 *   MANIFEST.txt                                what was packed, from where, with sha256
 * </pre>
 *
 * THERE IS NO INSTALL STEP AND NO ROOT. The directory is unpacked anywhere
 * and `bin/start.sh` starts the setup: it writes a settings file that puts
 * the Raposza home, the Splice bundles and scribe INSIDE the directory, names
 * the Canton image by `RAPOSZA_CANTON_IMAGE`, and runs in `run/` there. The
 * database, the snapshots and the logs are in the same directory, which is
 * the whole of LabNet on that machine and is moved or deleted as one.
 * `bin/unit.sh` prints a systemd unit for it; installing that is the one
 * thing root does, and only when the setup is to run as a service.
 *
 * A SETUP'S FILES ARE NAMED BY PATH OR BY COORDINATE, also mixed - ticket
 * labnet-27. A file or a web root named by path is packed beside the
 * description, whose paths are rewritten to it: {@link SetupBundleFiles}. A
 * path that is not there refuses the setup. Every coordinate is fetched here,
 * before anything is packed. Its Splice is named by version: a directory is
 * this machine's and is refused.
 *
 * NO MAVEN IS NEEDED for a setup without coordinates when Raposza OIDC's jar
 * is named, and a program packs with
 * {@link #pack(Path, Path, Path, Path, Consumer)}.
 *
 * NO SECRET IS IN THE BUNDLE - his words of 2026-12-16 14:13: "create a
 * bundle on laptop, install the bundle on server, set secrets on server. The
 * bundle may be reused on several servers." A setup's secrets are written
 * on each server into `home/labnet/secrets/NAME.properties` of the unpacked
 * directory, which is where {@link SetupSecrets} reads them there;
 * `SECRETS.txt` names that file and every reference the description file
 * asks for. A start without one of them is refused and names it.
 *
 * THE BUNDLE IS GENERAL - his word of 2026-12-16 14:17: "so that the user
 * can install it several times for different purposes". What differs
 * between installs is not in it: the secrets, above, and the install's
 * settings file, `labnet.properties` of the unpacked directory
 * ({@link SetupInstall}): the web domain, the address the pages listen on
 * and the port blocks. `bin/start.sh` passes it as `--install`; when it is
 * not there the start writes it with the defaults and says where. TWO
 * INSTALLS WITH DIFFERENT PORTS RUN ON ONE MACHINE AT THE SAME TIME.
 *
 * A NEWER BUNDLE IS UNPACKED OVER AN INSTALL - ticket labnet-33. The jars of
 * the one before stay in `lib/`, and `bin/start.sh` loads those that
 * `bin/classpath.txt` names and no other. Its Canton is the one
 * `bin/bundle.env` names - ticket labnet-34.
 *
 * THE JAVA IS THIS MACHINE'S, so it runs on a server of the same operating
 * system and processor. PostgreSQL's binaries come in LabNet's dependencies
 * and are of the same kind. On a machine that is not Linux no Java is
 * packed, and the server's own is used.
 *
 * MEASURED on his workstation, 2026-12-16 14:50 at commit 66c5cd89: the
 * bundle of a three-unit setup is 1604 MiB; unpacked twice, the two installs
 * ran side by side, each started with an empty environment and an empty
 * home, the second on its own domain and ports. On 2026-12-24, with
 * 0.5.2-rc8: a bundle packed on LMDE 6 ran on Rocky 9.8 behind nginx with
 * https, from a shell and under systemd by the unit `bin/unit.sh` prints; a
 * stop left no process, and the ledger was there after the next start. NOT
 * MEASURED: a machine with the network cut off.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:05:55Z, files by path 2026-12-23T14:43:13Z, the
 * instructions 2026-12-23T20:14:28Z, SELinux 2026-12-24T08:33:40Z, the
 * bundle's own jars 2026-12-24T08:45:10Z, its own Canton
 * 2026-12-24T08:59:47Z
 */
public final class SetupBundle {

    /** In front of the setup's name: the directory, and the file. */
    public static final String STR_PREFIX = "labnet-";

    public static final String STR_SUFFIX_FILE = ".tar.gz";

    static final String STR_DIR_BIN = "bin";

    static final String STR_FILE_ENV = "bundle.env";

    static final String STR_FILE_CLASSPATH = "classpath.txt";

    static final String STR_FILE_MANIFEST = "MANIFEST.txt";

    static final String STR_FILE_SECRETS = "SECRETS.txt";

    static final String STR_FILE_INSTRUCTIONS = "instructions.md";

    private static final String STR_URL_README = "https://github.com/raposza/labnet";

    /** The scripts, beside this class among the resources. */
    static final List<String> LST_SCRIPT = List.of("start.sh", "unit.sh");

    private static final String STR_DIR_RESOURCE = "bundle/";

    /** Of a Java home: what running needs none of. */
    private static final Set<String> SET_SKIP_JAVA =
            Set.of("jmods", "src.zip", "demo", "man", "include", "sample");

    /** What a value of `bundle.env` is written with: a name, never a path. */
    private static final Pattern PAT_VALUE = Pattern.compile("[A-Za-z0-9._+-]*");

    private static final int N_BUFFER = 1 << 16;

    private final TarOut tar;
    private final String strTop;
    private final Consumer<String> log;
    private final List<String> lstManifest = new ArrayList<>();


    /**
     * @param tar the archive
     * @param strTop the one directory everything in it is under
     * @param log takes a line for each thing packed
     */
    SetupBundle(TarOut tar, String strTop, Consumer<String> log) {
        this.tar = tar;
        this.strTop = strTop;
        this.log = log;
    }


    public static void main(String[] args) {
        System.exit(nRun(args));
    }


    /**
     * @param args the command line
     * @return 0 written, 1 not written, 2 refused
     */
    static int nRun(String[] args) {
        List<String> lstArg = new ArrayList<>();
        Path fileJarCanton = null;
        Path fileJarOidc = null;
        boolean flagJava = true;
        for (int cntArg = 0; cntArg < args.length; cntArg++) {
            String strArg = args[cntArg];
            if ("--no-java".equals(strArg)) {
                flagJava = false;
            }
            else if ("--canton-jar".equals(strArg) && cntArg + 1 < args.length) {
                fileJarCanton = Path.of(args[++cntArg]);
            }
            else if ("--oidc-jar".equals(strArg) && cntArg + 1 < args.length) {
                fileJarOidc = Path.of(args[++cntArg]);
            }
            else {
                lstArg.add(strArg);
            }
        }
        if (lstArg.isEmpty() || lstArg.get(0).startsWith("--")) {
            System.out.println("usage: SetupBundle <setup>.labnet.json [<out>.tar.gz]"
                    + " [--canton-jar <path>] [--oidc-jar <path>] [--no-java]");
            System.out.println("   packs everything the setup needs into one file, for a server"
                    + " without the Internet or a Maven repository");
            System.out.println("   --no-java  packs no Java: the server's own is used");
            return 2;
        }
        try {
            Path fileOut = pack(Path.of(lstArg.get(0)),
                    lstArg.size() > 1 ? Path.of(lstArg.get(1)) : null, fileJarCanton,
                    fileJarOidc, flagJava, System.out::println);
            String strDir = strFileName(fileOut);
            strDir = strDir.endsWith(STR_SUFFIX_FILE)
                    ? strDir.substring(0, strDir.length() - STR_SUFFIX_FILE.length()) : strDir;
            System.out.println("=== " + fileOut + "  " + Files.size(fileOut) / (1L << 20)
                    + " MiB  sha256 " + SetupArtifacts.strSha256(fileOut));
            System.out.println("    on the server:  tar xzf " + strFileName(fileOut));
            System.out.println("                    " + strDir + "/bin/start.sh");
            return 0;
        }
        catch (IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
            return 2;
        }
        catch (IOException ex) {
            System.out.println("the bundle was not written: " + ex);
            return 1;
        }
    }


    /**
     * PACKS A SETUP FROM A PROGRAM, with the Java the program runs on. It
     * blocks until the bundle is written, a minute or more: a bundle is about
     * 1.6 GB. When it fails nothing is left behind, and a bundle that was
     * there before is as it was.
     *
     * @param fileSetup the description file
     * @param fileOut the file to write, or null for `labnet-NAME.tar.gz` in
     *        the working directory
     * @param fileJarCanton a stock Canton jar, or null for the newest in the
     *        image directory
     * @param fileJarOidc the Raposza OIDC app jar, or null for the newest in
     *        the local Maven repository, else Maven Central's
     * @param log takes the progress, line by line, on the calling thread
     * @return the file written, absolute
     * @throws IOException when something cannot be read or written
     * @throws IllegalArgumentException when the setup cannot go to a server
     *         as it is, or something it needs is not on this machine
     */
    public static Path pack(Path fileSetup, Path fileOut, Path fileJarCanton, Path fileJarOidc,
            Consumer<String> log) throws IOException {
        return pack(fileSetup, fileOut, fileJarCanton, fileJarOidc, true, log);
    }


    /**
     * @param fileSetup the description file
     * @param fileOutWanted the file to write, or null for
     *        `labnet-NAME.tar.gz` in the working directory
     * @param fileJarCantonPinned a stock Canton jar, or null for the newest
     *        in the image directory
     * @param fileJarOidcPinned the Raposza OIDC app jar, or null for the
     *        newest in the local Maven repository, else Maven Central's
     * @param flagJava whether this JVM's Java is packed
     * @param log takes the progress, line by line
     * @return the file written
     * @throws IOException when something cannot be read or written
     * @throws IllegalArgumentException when the setup cannot go to a server
     *         as it is, or something it needs is not on this machine
     */
    static Path pack(Path fileSetup, Path fileOutWanted, Path fileJarCantonPinned,
            Path fileJarOidcPinned, boolean flagJava, Consumer<String> log)
            throws IOException {
        SetupDescription setup = SetupDescription.read(fileSetup);
        String strName = setup.strName();
        String strSplice = setup.strSplice();
        if (Files.isDirectory(Path.of(strSplice)))
            throw new IllegalArgumentException("splice: a version is required in a setup that"
                    + " goes to a server, and this is a directory of this machine: "
                    + strSplice);
        Path dirSplice = SpliceInstallations.dirBundle(strSplice);
        if (!SpliceLaunch.isInstalled(dirSplice))
            throw new IllegalArgumentException("no Splice " + strSplice + " at " + dirSplice);
        SetupRunner.requireFrontsFree(setup);
        SetupBundleFiles files = SetupBundleFiles.of(setup);
        for (String strLine : SetupArtifacts.lstFetch(setup)) {
            log.accept(strLine);
        }

        CantonImage image = CantonImage.fromEnvironment();
        if (fileJarCantonPinned != null)
            image = image.withJar(fileJarCantonPinned);
        Path fileJarCanton = image.fileJar();
        if (fileJarCanton == null)
            throw new IllegalArgumentException(fileJarCantonPinned != null
                    ? "no Canton jar at " + fileJarCantonPinned
                    : "no canton-open-source jar in " + image.dir()
                            + "; name one with --canton-jar");

        Path fileJarOidc = null;
        if (SetupRunner.isIdentityRun(setup))
            fileJarOidc = SetupIdentity.fileJar(fileJarOidcPinned, log);

        boolean flagPqs = false;
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            flagPqs = flagPqs || unit.flagPqs();
        }
        Path fileJarScribe = null;
        String strNoScribe = null;
        if (flagPqs) {
            PqsResolution resolution = PqsInstallations.ofDefaults()
                    .resolve(SetupPqs.strCantonLine(fileJarCanton));
            if (resolution.isFound())
                fileJarScribe = resolution.installation().fileJar();
            else
                strNoScribe = resolution.strWhyNone();
        }

        Path fileOut = (fileOutWanted != null ? fileOutWanted
                : Path.of(STR_PREFIX + strName + STR_SUFFIX_FILE)).toAbsolutePath().normalize();
        // A BUNDLE THAT PACKS ITSELF would never end.
        for (SetupBundleFiles.Entry entry : files.lstEntry()) {
            if (entry.flagDir() && fileOut.startsWith(entry.pathFrom()))
                throw new IllegalArgumentException("the bundle would be written into a web"
                        + " root it packs, " + entry.pathFrom() + ": name another file than "
                        + fileOut);
        }
        Path filePart = fileOut.resolveSibling(strFileName(fileOut) + ".part");
        Path dirParent = fileOut.getParent();
        if (dirParent != null)
            Files.createDirectories(dirParent);
        long nSecNow = Instant.now().getEpochSecond();
        try (TarOut tar = new TarOut(new GZIPOutputStream(new BufferedOutputStream(
                Files.newOutputStream(filePart), N_BUFFER), N_BUFFER))) {
            SetupBundle bundle = new SetupBundle(tar, STR_PREFIX + strName, log);
            bundle.note("LabNet server bundle of the setup " + strName + ", packed "
                    + Instant.now().truncatedTo(ChronoUnit.SECONDS));
            bundle.note("Splice " + strSplice + ", Canton " + strFileName(fileJarCanton));
            for (String strScript : LST_SCRIPT) {
                tar.bytes(bundle.strIn(STR_DIR_BIN + "/" + strScript), arrResource(strScript),
                        true, nSecNow);
            }
            // A DPM-CACHED SCRIBE STAYS IN A DPM CACHE - strPathInDpm.
            String strScribeInDpm = fileJarScribe == null ? null : strPathInDpm(fileJarScribe);
            String strEnv = strEnvLine("SETUP", strName)
                    + strEnvLine("CANTON_JAR", strFileName(fileJarCanton))
                    + strEnvLine("OIDC_JAR", fileJarOidc == null ? "" : strFileName(fileJarOidc))
                    + strEnvLine("SCRIBE_JAR", fileJarScribe == null || strScribeInDpm != null
                            ? "" : strFileName(fileJarScribe));
            tar.bytes(bundle.strIn(STR_DIR_BIN + "/" + STR_FILE_ENV),
                    strEnv.getBytes(StandardCharsets.UTF_8), false, nSecNow);
            bundle.setup(strName, fileSetup, files, nSecNow);
            bundle.classpath(System.getProperty("java.class.path", ""), nSecNow);
            boolean flagLinux = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
                    .contains("linux");
            if (!flagJava)
                bundle.say("java     not packed (--no-java): the server's own is used");
            else if (!flagLinux)
                bundle.say("java     not packed: this machine is not Linux; the server's own"
                        + " is used");
            else
                bundle.tree("java", Path.of(System.getProperty("java.home")), SET_SKIP_JAVA);
            bundle.tree("splice/" + strSplice + "/" + SpliceInstallations.STR_BUNDLE, dirSplice,
                    Set.of());
            bundle.file("canton-image/" + strFileName(fileJarCanton), fileJarCanton);
            for (Path fileConf : image.lstConf()) {
                bundle.file("canton-image/" + strFileName(fileConf), fileConf);
            }
            if (!image.lstMissing().isEmpty())
                bundle.say(strLineConfMissing(image.lstMissing(), image.dir()));
            if (fileJarOidc != null)
                bundle.file("oidc/" + strFileName(fileJarOidc), fileJarOidc);
            if (strScribeInDpm != null)
                bundle.file("dpm/" + strScribeInDpm, fileJarScribe);
            else if (fileJarScribe != null)
                bundle.file("scribe/" + strFileName(fileJarScribe), fileJarScribe);
            else if (flagPqs)
                bundle.say("scribe   NOT PACKED, the server runs the mock: " + strNoScribe);
            Path dirRepo = SetupArtifacts.dirRepository();
            for (Path fileKept : SetupArtifacts.lstFileKept(setup)) {
                bundle.file("home/" + SetupArtifacts.STR_DIR + "/"
                        + dirRepo.relativize(fileKept).toString().replace('\\', '/'), fileKept);
            }
            // NO SECRET IS PACKED: their names only - the class comment.
            List<String[]> lstRef = new ArrayList<>();
            for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
                standalone.app().mapSecret().forEach((strProperty, strRef) -> lstRef.add(
                        new String[] { strRef, standalone.strName(), strProperty }));
            }
            for (SetupDescription.Unit unit : setup.lstUnit()) {
                for (SetupDescription.App app : unit.lstApp()) {
                    app.mapSecret().forEach((strProperty, strRef) -> lstRef.add(
                            new String[] { strRef, app.strName(), strProperty }));
                }
            }
            tar.bytes(bundle.strIn(STR_FILE_SECRETS),
                    strSecretsText(strName, lstRef).getBytes(StandardCharsets.UTF_8), false,
                    nSecNow);
            bundle.say("secrets  NONE PACKED; " + lstRef.size() + " to set on the server, named"
                    + " in " + STR_FILE_SECRETS);
            bundle.instructions(setup, !lstRef.isEmpty(), flagJava && flagLinux, nSecNow);
            tar.bytes(bundle.strIn(STR_FILE_MANIFEST),
                    (String.join("\n", bundle.lstManifest) + "\n")
                            .getBytes(StandardCharsets.UTF_8),
                    false, nSecNow);
        }
        catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(filePart);
            throw ex;
        }
        Files.move(filePart, fileOut, StandardCopyOption.REPLACE_EXISTING);
        return fileOut;
    }


    /**
     * The description file, and beside it what it names by path.
     *
     * @param strName the setup's name
     * @param fileSetup the description file
     * @param files what it names by path
     * @param nSecNow the time a rewritten description carries
     */
    void setup(String strName, Path fileSetup, SetupBundleFiles files, long nSecNow)
            throws IOException {
        String strSetup = "setups/" + strName + ".labnet.json";
        if (files.lstEntry().isEmpty()) {
            file(strSetup, fileSetup);
            return;
        }
        byte[] arrJson = files.strJson().getBytes(StandardCharsets.UTF_8);
        tar.bytes(strIn(strSetup), arrJson, false, nSecNow);
        say("packed   " + strSetup + "  sha256 " + SetupArtifacts.strSha256(arrJson)
                + "  from " + fileSetup + ", its paths rewritten");
        for (SetupBundleFiles.Entry entry : files.lstEntry()) {
            if (entry.flagDir())
                tree("setups/" + entry.strPath(), entry.pathFrom(), Set.of(), true);
            else
                file("setups/" + entry.strPath(), entry.pathFrom());
        }
    }


    /**
     * `instructions.md`, at the top of the bundle - ticket labnet-29.
     *
     * @param setup the setup packed
     * @param flagSecret whether it asks for a secret
     * @param flagJavaPacked whether the bundle carries a Java
     * @param nSecNow the time the file carries
     */
    void instructions(SetupDescription setup, boolean flagSecret, boolean flagJavaPacked,
            long nSecNow) throws IOException {
        tar.bytes(strIn(STR_FILE_INSTRUCTIONS),
                strInstructionsText(setup.strName(), setup.strDomainWeb(), flagSecret,
                        flagJavaPacked).getBytes(StandardCharsets.UTF_8),
                false, nSecNow);
        say("packed   " + STR_FILE_INSTRUCTIONS + "  how to start the setup on the server");
    }


    /**
     * @return the lines of `MANIFEST.txt` so far
     */
    List<String> lstManifest() {
        return List.copyOf(lstManifest);
    }


    /**
     * @param strKey a variable of `bundle.env`
     * @param strValue its value: a name, never a path
     * @return the line, the value in single quotes
     * @throws IllegalArgumentException for a value a shell would not read as
     *         it stands
     */
    static String strEnvLine(String strKey, String strValue) {
        String strHere = strValue == null ? "" : strValue;
        if (!PAT_VALUE.matcher(strHere).matches())
            throw new IllegalArgumentException("letters, digits, . _ + and - only in a name"
                    + " the server's scripts read: " + strHere);
        return strKey + "='" + strHere + "'\n";
    }


    /**
     * WHERE A DPM-CACHED SCRIBE GOES IN THE BUNDLE: the same place below
     * the bundle's own DPM root, `cache/components/scribe/...`. There
     * `PqsInstallations` takes the version from the directory, as it does on
     * the machine that packs; a jar named by `file.pqs` has to state its
     * version itself, and scribe 3.8.0's did not - his run of 2026-12-16
     * 14:31, where the mock ran on the unpacked install.
     *
     * @param fileJar a scribe jar
     * @return its path from `cache` on, with `/`, when it lies in a DPM
     *         cache; else null
     */
    static String strPathInDpm(Path fileJar) {
        Path path = fileJar.toAbsolutePath().normalize();
        for (int idx = 0; idx + 3 < path.getNameCount(); idx++) {
            if ("cache".equals(path.getName(idx).toString())
                    && "components".equals(path.getName(idx + 1).toString())
                    && "scribe".equals(path.getName(idx + 2).toString()))
                return path.subpath(idx, path.getNameCount()).toString().replace('\\', '/');
        }
        return null;
    }


    /**
     * @param strSetup the setup's name
     * @param lstRef what the description file asks for, each a reference,
     *        the app and the property it is for
     * @return the text of `SECRETS.txt`: where the server's secrets file is
     *         and what it must hold; never a value
     */
    static String strSecretsText(String strSetup, List<String[]> lstRef) {
        String strFile = "home/" + SetupSecrets.STR_DIR + "/" + strSetup
                + SetupSecrets.STR_SUFFIX;
        StringBuilder sb = new StringBuilder();
        sb.append("NO SECRET IS IN THIS BUNDLE. Secrets are set on each server.\n\n");
        if (lstRef.isEmpty()) {
            sb.append("The setup ").append(strSetup)
                    .append(" asks for no secret: there is nothing to set.\n");
            return sb.toString();
        }
        sb.append("Before the first start, write this file in the unpacked directory, readable"
                + " by the account that runs LabNet only (chmod 600):\n\n  ").append(strFile)
                .append("\n\nOne line per secret, <reference>=<secret>; a ':' or '=' inside a"
                        + " reference is written \\: or \\=. The setup ")
                .append(strSetup).append(" asks for:\n\n");
        for (String[] arrRef : lstRef) {
            sb.append("  ").append(arrRef[0]).append("    for ").append(arrRef[1]).append(", ")
                    .append(arrRef[2]).append('\n');
        }
        sb.append("\nA start without one of them is refused and names it. Unpacking a newer"
                + " bundle over this directory leaves the file as it is.\n");
        return sb.toString();
    }


    /**
     * HOW TO GET THE SERVER GOING, for this setup and nothing else - his words
     * of 2026-12-23 20:03: "Save instructions.md in the server package. Top
     * dir. Simply: How to get this server going here."
     *
     * @param strSetup the setup's name
     * @param strDomain the domain the description file serves its pages under
     * @param flagSecret whether the setup asks for a secret
     * @param flagJavaPacked whether the bundle carries a Java
     * @return the text of `instructions.md`
     */
    static String strInstructionsText(String strSetup, String strDomain, boolean flagSecret,
            boolean flagJavaPacked) {
        String strSecrets = "home/" + SetupSecrets.STR_DIR + "/" + strSetup
                + SetupSecrets.STR_SUFFIX;
        int nPortEntry = LocalNetPorts.N_PORT_UI_FIRST_DEFAULT + SetupPorts.N_OFFSET_ENTRY;
        int cntStep = 0;
        StringBuilder sb = new StringBuilder();
        sb.append("# Start ").append(strSetup).append(" on this server\n\n")
                .append("Everything is in this directory. Nothing is installed, and no root,"
                        + " Internet or\nMaven is needed. The server has the same operating"
                        + " system and kind of processor\nas the machine that packed this."
                        + " Keep it on a private network, never on the\nInternet.\n\n");
        if (!flagJavaPacked)
            sb.append("This bundle carries no Java: Java 21 must be on the PATH.\n\n");
        sb.append("Run the commands in this directory.\n\n");
        if (flagSecret) {
            sb.append("## ").append(++cntStep).append(". Write the secrets\n\n")
                    .append("`").append(STR_FILE_SECRETS)
                    .append("` names them. Write them into this file, one line each:\n\n")
                    .append("    mkdir -p home/").append(SetupSecrets.STR_DIR).append('\n')
                    .append("    touch ").append(strSecrets).append('\n')
                    .append("    chmod 600 ").append(strSecrets).append("\n\n");
        }
        sb.append("## ").append(++cntStep).append(". Say who may open the pages\n\n")
                .append("Without a settings file the pages are under `").append(strDomain)
                .append("`, for a browser on this\nserver only: go to the next step. For other"
                        + " machines, write `labnet.properties`\nin this directory before the"
                        + " first start. `*.<domain>` must lead to this server in\nDNS.\n\n")
                .append("Behind nginx with https, the way to run it on a server:\n\n")
                .append("    ").append(SetupInstall.STR_KEY_DOMAIN).append("=<domain>\n")
                .append("    ").append(SetupInstall.STR_KEY_BIND).append("=127.0.0.1\n")
                .append("    ").append(SetupInstall.STR_KEY_SCHEME_PUBLIC).append("=https\n")
                .append("    ").append(SetupInstall.STR_KEY_PORT_PUBLIC).append("=443\n\n")
                .append("nginx forwards every name under the domain to `http://127.0.0.1:")
                .append(nPortEntry).append("`. Its server\nblock is in LabNet's README, \"Behind"
                        + " nginx with https\": ").append(STR_URL_README).append("\n\n")
                .append("Where SELinux is enforcing (`getenforce`), root lets nginx connect to"
                        + " that port, once:\n\n")
                .append("    semanage port -a -t http_port_t -p tcp ").append(nPortEntry)
                .append("\n\n")
                .append("Without nginx, over plain http on port ").append(nPortEntry)
                .append(":\n\n")
                .append("    ").append(SetupInstall.STR_KEY_DOMAIN).append("=<domain>\n")
                .append("    ").append(SetupInstall.STR_KEY_BIND).append("=0.0.0.0\n\n");
        sb.append("## ").append(++cntStep).append(". Start\n\n")
                .append("    bin/start.sh\n\n")
                .append("It is ready when it prints `=== ").append(strSetup)
                .append(" is UP`. The lines above that name the\npages, each with its user.\n\n")
                .append("## ").append(++cntStep).append(". Sign in\n\n")
                .append("The password is `").append(WebLogin.STR_KEY_PASSWORD)
                .append("` in `labnet.properties`. The first start makes one\nwhen the file"
                        + " has none.\n\n")
                .append("## Stop, and start again\n\n")
                .append("Ctrl-C stops it and keeps the ledger; `bin/start.sh` starts it again."
                        + "\n`bin/start.sh --fresh` deletes the ledger and begins anew.\n\n")
                .append("## As a service\n\n")
                .append("    bin/unit.sh > labnet-").append(strSetup).append(".service\n\n")
                .append("writes a systemd unit; its first lines are the commands root installs"
                        + " it with.\n\n")
                .append("## If it does not start\n\n")
                .append("The last lines it printed say why. The logs are in `run/")
                .append(SetupRunner.STR_PREFIX_RUN).append(strSetup).append("/`.\n");
        return sb.toString();
    }


    /**
     * NOT AN ERROR: Splice 0.11.0 with Canton 3.8.1 starts without them, his
     * runs of 2026-12-16.
     *
     * @param lstMissing the image-only conf files this machine does not have
     * @param dirImage where they were looked for
     * @return the line that says so
     */
    static String strLineConfMissing(List<String> lstMissing, Path dirImage) {
        return "canton   optional, not in " + dirImage + " and not needed for a start: "
                + String.join(", ", lstMissing);
    }


    /**
     * @param path a path
     * @return its last name
     * @throws IllegalArgumentException when it has none
     */
    static String strFileName(Path path) {
        Path fileName = path.getFileName();
        if (fileName == null)
            throw new IllegalArgumentException("a file's name is required: " + path);
        return fileName.toString();
    }


    private static byte[] arrResource(String strScript) throws IOException {
        try (InputStream in = SetupBundle.class.getResourceAsStream(
                STR_DIR_RESOURCE + strScript)) {
            if (in == null)
                throw new IOException("LabNet's own " + strScript + " is not on the classpath");
            return in.readAllBytes();
        }
    }


    /**
     * @param dirClasses a directory of classes and resources
     * @return the same as a jar
     */
    static byte[] arrJarOf(Path dirClasses) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Stream<Path> strm = Files.walk(dirClasses);
                ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Path path : strm.sorted().toList()) {
                if (!Files.isRegularFile(path))
                    continue;
                zip.putNextEntry(new ZipEntry(dirClasses.relativize(path).toString()
                        .replace('\\', '/')));
                Files.copy(path, zip);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }


    private String strIn(String strPath) {
        return strTop + "/" + strPath;
    }


    private void note(String strLine) {
        lstManifest.add(strLine);
    }


    private void say(String strLine) {
        log.accept("  " + strLine);
        lstManifest.add(strLine);
    }


    /** One file, with its sha256 in the manifest. */
    private void file(String strPath, Path file) throws IOException {
        tar.file(strIn(strPath), file, Files.isExecutable(file) && !strPath.endsWith(".json"));
        say("packed   " + strPath + "  sha256 " + SetupArtifacts.strSha256(file) + "  from "
                + file);
    }


    /**
     * A directory with everything below it, links followed: what a link
     * points at is packed in its place, and one that points at nothing is
     * left out.
     */
    private void tree(String strPath, Path dirFrom, Set<String> setSkipTop) throws IOException {
        tree(strPath, dirFrom, setSkipTop, false);
    }


    /**
     * The same.
     *
     * @param flagEach whether the manifest names each file with its sha256
     */
    private void tree(String strPath, Path dirFrom, Set<String> setSkipTop, boolean flagEach)
            throws IOException {
        int cntFile = 0;
        long nBytes = 0;
        try (Stream<Path> strm = Files.walk(dirFrom, FileVisitOption.FOLLOW_LINKS)) {
            for (Path path : strm.sorted().toList()) {
                if (!Files.isRegularFile(path))
                    continue;
                Path pathIn = dirFrom.relativize(path);
                if (setSkipTop.contains(pathIn.getName(0).toString()))
                    continue;
                String strPathIn = strPath + "/" + pathIn.toString().replace('\\', '/');
                tar.file(strIn(strPathIn), path, Files.isExecutable(path));
                if (flagEach)
                    note("packed   " + strPathIn + "  sha256 " + SetupArtifacts.strSha256(path));
                cntFile++;
                nBytes += Files.size(path);
            }
        }
        say("packed   " + strPath + "/  " + cntFile + " files, " + nBytes / (1L << 20)
                + " MiB  from " + dirFrom);
    }


    /**
     * LABNET AND ITS DEPENDENCIES ARE WHAT THIS JVM RUNS ON: every jar of its
     * classpath as it is, and a directory of classes as a jar. Their names go
     * into `bin/classpath.txt`, one a line, in the order of the classpath.
     *
     * @param strClasspath the classpath
     * @param nSecNow the time a file made here carries
     */
    void classpath(String strClasspath, long nSecNow) throws IOException {
        Set<String> setName = new LinkedHashSet<>();
        int cntDir = 0;
        for (String strEntry : strClasspath.split(Pattern.quote(File.pathSeparator))) {
            if (strEntry.isBlank())
                continue;
            Path path = Path.of(strEntry).toAbsolutePath().normalize();
            if (Files.isDirectory(path)) {
                String strJar = "raposza-labnet-classes-" + (++cntDir) + ".jar";
                setName.add(strJar);
                tar.bytes(strIn("lib/" + strJar), arrJarOf(path), false, nSecNow);
                say("packed   lib/" + strJar + "  from " + path);
            }
            else if (Files.isRegularFile(path)) {
                String strJar = strFileName(path);
                for (int cntSame = 1; !setName.add(strJar); cntSame++) {
                    strJar = cntSame + "-" + strFileName(path);
                }
                tar.file(strIn("lib/" + strJar), path, false);
                say("packed   lib/" + strJar + "  sha256 " + SetupArtifacts.strSha256(path));
            }
        }
        tar.bytes(strIn(STR_DIR_BIN + "/" + STR_FILE_CLASSPATH),
                (String.join("\n", setName) + "\n").getBytes(StandardCharsets.UTF_8), false,
                nSecNow);
    }
}
