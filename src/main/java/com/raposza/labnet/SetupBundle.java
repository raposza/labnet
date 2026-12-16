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
 *   on the laptop   java -cp ... com.raposza.labnet.SetupBundle pontes.labnet.json
 *                   -> labnet-pontes.tar.gz
 *   to the server   scp labnet-pontes.tar.gz ...
 *   on the server   tar xzf labnet-pontes.tar.gz
 *                   labnet-pontes/bin/start.sh
 * </pre>
 *
 * WHAT IT HOLDS, under `labnet-NAME/`:
 *
 * <pre>
 *   bin/start.sh, bin/unit.sh, bin/bundle.env   the two scripts and what they read
 *   setups/NAME.labnet.json                     the description file, as it is
 *   lib/                                        LabNet and its dependencies: this JVM's classpath
 *   java/                                       the Java this JVM runs on (Linux only; --no-java)
 *   splice/VERSION/splice-node/                 the Splice bundle
 *   canton-image/                               the stock Canton jar and the image's conf
 *   oidc/                                       the Raposza OIDC app jar, when the setup runs it
 *   dpm/cache/components/scribe/, or scribe/    scribe, when a unit has PQS and this machine has one:
 *                                               where the DPM cache has it, or by `file.pqs`
 *   home/labnet/repository/                     every file the description names by coordinate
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
 * A SETUP THAT GOES TO A SERVER NAMES ITS FILES BY COORDINATE and its Splice
 * by version: a path in the description file is this machine's and is
 * refused here. Every coordinate is fetched here, before anything is packed.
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
 * THE JAVA IS THIS MACHINE'S, so it runs on a server of the same operating
 * system and processor. PostgreSQL's binaries come in LabNet's dependencies
 * and are of the same kind. On a machine that is not Linux no Java is
 * packed, and the server's own is used.
 *
 * MEASURED on his workstation, 2026-12-16 14:50 at commit 66c5cd89: the
 * bundle of a three-unit setup is 1604 MiB; unpacked twice, the two installs
 * ran side by side, each started with an empty environment and an empty
 * home, the second on its own domain and ports. NOT MEASURED: a machine
 * with the network cut off, another machine than the one that packed, and
 * the unit `bin/unit.sh` prints under systemd.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T14:05:55Z
 */
public final class SetupBundle {

    /** In front of the setup's name: the directory, and the file. */
    public static final String STR_PREFIX = "labnet-";

    public static final String STR_SUFFIX_FILE = ".tar.gz";

    static final String STR_DIR_BIN = "bin";

    static final String STR_FILE_ENV = "bundle.env";

    static final String STR_FILE_MANIFEST = "MANIFEST.txt";

    static final String STR_FILE_SECRETS = "SECRETS.txt";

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
    private final List<String> lstManifest = new ArrayList<>();


    private SetupBundle(TarOut tar, String strTop) {
        this.tar = tar;
        this.strTop = strTop;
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
                    fileJarOidc, flagJava);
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
     * @param fileSetup the description file
     * @param fileOutWanted the file to write, or null for
     *        `labnet-NAME.tar.gz` in the working directory
     * @param fileJarCantonPinned a stock Canton jar, or null for the newest
     *        in the image directory
     * @param fileJarOidcPinned the Raposza OIDC app jar, or null for the
     *        newest in the local Maven repository
     * @param flagJava whether this JVM's Java is packed
     * @return the file written
     * @throws IOException when something cannot be read or written
     * @throws IllegalArgumentException when the setup cannot go to a server
     *         as it is, or something it needs is not on this machine
     */
    static Path pack(Path fileSetup, Path fileOutWanted, Path fileJarCantonPinned,
            Path fileJarOidcPinned, boolean flagJava) throws IOException {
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
        requireCoordinates(setup);
        for (String strLine : SetupArtifacts.lstFetch(setup)) {
            System.out.println(strLine);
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
        if (SetupRunner.isIdentityRun(setup)) {
            fileJarOidc = SetupIdentity.fileJarFound(fileJarOidcPinned);
            if (fileJarOidc == null)
                throw new IllegalArgumentException(fileJarOidcPinned != null
                        ? "no Raposza OIDC jar at " + fileJarOidcPinned
                        : "no raposza-oidc-server-*-app.jar in the local Maven repository;"
                                + " name one with --oidc-jar");
        }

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
        Path filePart = fileOut.resolveSibling(strFileName(fileOut) + ".part");
        Path dirParent = fileOut.getParent();
        if (dirParent != null)
            Files.createDirectories(dirParent);
        long nSecNow = Instant.now().getEpochSecond();
        try (TarOut tar = new TarOut(new GZIPOutputStream(new BufferedOutputStream(
                Files.newOutputStream(filePart), N_BUFFER), N_BUFFER))) {
            SetupBundle bundle = new SetupBundle(tar, STR_PREFIX + strName);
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
                    + strEnvLine("OIDC_JAR", fileJarOidc == null ? "" : strFileName(fileJarOidc))
                    + strEnvLine("SCRIBE_JAR", fileJarScribe == null || strScribeInDpm != null
                            ? "" : strFileName(fileJarScribe));
            tar.bytes(bundle.strIn(STR_DIR_BIN + "/" + STR_FILE_ENV),
                    strEnv.getBytes(StandardCharsets.UTF_8), false, nSecNow);
            bundle.file("setups/" + strName + ".labnet.json", fileSetup);
            bundle.classpath(nSecNow);
            if (!flagJava)
                bundle.say("java     not packed (--no-java): the server's own is used");
            else if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
                    .contains("linux"))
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
            for (String strMissing : image.lstMissing()) {
                bundle.say("canton   NOT ON THIS MACHINE, so not packed: " + strMissing + " in "
                        + image.dir());
            }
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
            tar.bytes(bundle.strIn(STR_FILE_MANIFEST),
                    (String.join("\n", bundle.lstManifest) + "\n")
                            .getBytes(StandardCharsets.UTF_8),
                    false, nSecNow);
        }
        Files.move(filePart, fileOut, StandardCopyOption.REPLACE_EXISTING);
        return fileOut;
    }


    /**
     * @param setup a setup
     * @throws IllegalArgumentException when a DAR, a jar or a web root of it
     *         is named by a path: that path is this machine's
     */
    static void requireCoordinates(SetupDescription setup) {
        Path dirRepo = SetupArtifacts.dirRepository();
        List<String> lstPath = new ArrayList<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (Path fileDar : unit.lstDar()) {
                if (!fileDar.startsWith(dirRepo))
                    lstPath.add(unit.strName() + ": the DAR " + fileDar);
            }
            for (SetupDescription.App app : unit.lstApp()) {
                if (!app.fileJar().startsWith(dirRepo))
                    lstPath.add(app.strName() + ": the jar " + app.fileJar());
            }
            SetupDescription.Front front = unit.front();
            if (front != null && front.dirRoot() != null && !front.dirRoot().startsWith(dirRepo))
                lstPath.add(unit.strName() + ": the web root " + front.dirRoot());
        }
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            if (!standalone.app().fileJar().startsWith(dirRepo))
                lstPath.add(standalone.strName() + ": the jar " + standalone.app().fileJar());
        }
        if (!lstPath.isEmpty())
            throw new IllegalArgumentException("a setup that goes to a server names its files"
                    + " by coordinate, <group>:<artifact>:<version>; these are paths of this"
                    + " machine:" + System.lineSeparator() + "  "
                    + String.join(System.lineSeparator() + "  ", lstPath));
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
        System.out.println("  " + strLine);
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
        int cntFile = 0;
        long nBytes = 0;
        try (Stream<Path> strm = Files.walk(dirFrom, FileVisitOption.FOLLOW_LINKS)) {
            for (Path path : strm.sorted().toList()) {
                if (!Files.isRegularFile(path))
                    continue;
                Path pathIn = dirFrom.relativize(path);
                if (setSkipTop.contains(pathIn.getName(0).toString()))
                    continue;
                tar.file(strIn(strPath + "/" + pathIn.toString().replace('\\', '/')), path,
                        Files.isExecutable(path));
                cntFile++;
                nBytes += Files.size(path);
            }
        }
        say("packed   " + strPath + "/  " + cntFile + " files, " + nBytes / (1L << 20)
                + " MiB  from " + dirFrom);
    }


    /**
     * LABNET AND ITS DEPENDENCIES ARE WHAT THIS JVM RUNS ON: every jar of its
     * classpath as it is, and a directory of classes as a jar.
     */
    private void classpath(long nSecNow) throws IOException {
        Set<String> setName = new LinkedHashSet<>();
        int cntDir = 0;
        for (String strEntry : System.getProperty("java.class.path", "")
                .split(Pattern.quote(File.pathSeparator))) {
            if (strEntry.isBlank())
                continue;
            Path path = Path.of(strEntry).toAbsolutePath().normalize();
            if (Files.isDirectory(path)) {
                String strJar = "raposza-labnet-classes-" + (++cntDir) + ".jar";
                tar.bytes(strIn("lib/" + strJar), arrJarOf(path), false, nSecNow);
                say("packed   lib/" + strJar + "  from " + path);
            }
            else if (Files.isRegularFile(path)) {
                String strJar = strFileName(path);
                if (!setName.add(strJar))
                    strJar = setName.size() + "-" + strJar;
                tar.file(strIn("lib/" + strJar), path, false);
                say("packed   lib/" + strJar + "  sha256 " + SetupArtifacts.strSha256(path));
            }
        }
    }
}
