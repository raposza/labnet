// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.runtime.settings.RaposzaHome;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A setup's DARs and jars that the description file names by a Maven
 * coordinate - format 2, section 7, his "ok" of 2026-12-16 07:44.
 *
 * A COORDINATE IS `<group>:<artifact>:<version>`: exactly two colons and no
 * slash. Its file is `<group with / for .>/<artifact>/<version>/<artifact>-<version>.<ext>`
 * below the repository, `dar` in `dars` and `jar` for a jar.
 *
 * EVERY COORDINATE IS FETCHED BEFORE ANYTHING IS STARTED, and a setup with
 * one that cannot be fetched is refused.
 *
 * WHERE IT IS KEPT: the same layout under `labnet/repository` of the Raposza
 * home. {@link SetupDescription} resolves a coordinate to that path, so the
 * rest of LabNet sees a file as it sees any other; a file under that
 * directory is a coordinate's, and its place there says where it comes from.
 * A RELEASE IS NEVER OVERWRITTEN, so a file that is there is not fetched
 * again.
 *
 * A `web.root` BY COORDINATE names `<artifact>-<version>-web.zip` - his "Ok"
 * of 2026-12-16 09:09. It is fetched as a DAR is and unpacked into the
 * directory beside it, the zip's name without `.zip`, which is what the
 * entry point serves. It is unpacked beside its place and then moved, an
 * entry that would leave that directory refuses the setup, and a directory
 * that is there is not unpacked again.
 *
 * THE REPOSITORY'S ADDRESS AND ITS LOGIN are this machine's, in
 * `labnet/maven.properties` of the Raposza home: `url`, `user`, `password`.
 * Neither is in a description file, and the login is in no motherspace. The
 * login is sent as HTTP Basic to that address only: no redirect is followed.
 *
 * A LOGIN IS ONLY SENT OVER HTTPS, OR TO THIS MACHINE ITSELF - ticket
 * labnet-6. HTTP Basic over http is readable by anyone on the path, so a
 * `user` with a `url` that is neither https nor http on loopback refuses the
 * setup before any request is sent, {@link #isLoginSendable}. A repository
 * without a `user` is fetched over http as it is.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T07:50:16Z, web.root by coordinate 2026-12-16T12:40:29Z,
 * a login only over https 2026-12-17T06:21:08Z
 */
public final class SetupArtifacts {

    /** Under the Raposza home: what was fetched, in the repository's layout. */
    public static final String STR_DIR = "labnet/repository";

    /** Under the Raposza home: the repository's address and login. */
    public static final String STR_FILE_SETTINGS = "labnet/maven.properties";

    public static final String STR_KEY_URL = "url";

    public static final String STR_KEY_USER = "user";

    public static final String STR_KEY_PASSWORD = "password";

    public static final String STR_EXT_DAR = "dar";

    public static final String STR_EXT_JAR = "jar";

    public static final String STR_EXT_ZIP = "zip";

    /** What the file of a coordinate's static files carries after its version. */
    public static final String STR_SUFFIX_WEB = "-web";

    /** The file a web root has at its top. */
    public static final String STR_FILE_INDEX = "index.html";

    /** One part of a coordinate: what a group, an artifact or a version is written with. */
    private static final Pattern PAT_PART = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    private static final Duration TIMEOUT_CONNECT = Duration.ofSeconds(10);

    private static final Duration TIMEOUT_FETCH = Duration.ofMinutes(5);

    /** An IPv4 address of this machine's loopback, 127.0.0.0/8. */
    private static final Pattern PAT_LOOPBACK_V4 =
            Pattern.compile("127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}");

    private SetupArtifacts() {
    }


    /**
     * @param strValue an entry of `dars`, or a `jar`
     * @return whether it is a coordinate and not a path: exactly two colons
     *         and no slash
     */
    public static boolean isCoordinate(String strValue) {
        if (strValue == null || strValue.indexOf('/') >= 0 || strValue.indexOf('\\') >= 0)
            return false;
        return strValue.split(":", -1).length == 3;
    }


    /**
     * @param strCoordinate `<group>:<artifact>:<version>`
     * @param strExt dar or jar
     * @return the file's path below a repository, with `/`
     * @throws IllegalArgumentException for a part that is not a group's, an
     *         artifact's or a version's
     */
    public static String strPathIn(String strCoordinate, String strExt) {
        String[] arrPart = strCoordinate.split(":", -1);
        if (arrPart.length != 3)
            throw new IllegalArgumentException("<group>:<artifact>:<version> is required: "
                    + strCoordinate);
        for (String strPart : arrPart) {
            if (!PAT_PART.matcher(strPart).matches() || strPart.contains(".."))
                throw new IllegalArgumentException("letters, digits, . _ and - only in each"
                        + " part of a coordinate: " + strCoordinate);
        }
        return arrPart[0].replace('.', '/') + "/" + arrPart[1] + "/" + arrPart[2] + "/"
                + arrPart[1] + "-" + arrPart[2] + "." + strExt;
    }


    /**
     * @param strCoordinate `<group>:<artifact>:<version>`
     * @return the path of its `-web.zip` below a repository, with `/`
     * @throws IllegalArgumentException for a part that is not a group's, an
     *         artifact's or a version's
     */
    public static String strPathInWeb(String strCoordinate) {
        String strPath = strPathIn(strCoordinate, STR_EXT_ZIP);
        return strPath.substring(0, strPath.length() - STR_EXT_ZIP.length() - 1)
                + STR_SUFFIX_WEB + "." + STR_EXT_ZIP;
    }


    /**
     * @param strCoordinate `<group>:<artifact>:<version>` of a web root
     * @return the directory its `-web.zip` is unpacked in, whether or not
     *         it has been
     */
    public static Path dirWebKept(String strCoordinate) {
        String strPath = strPathInWeb(strCoordinate);
        return dirRepository().resolve(strPath.substring(0,
                strPath.length() - STR_EXT_ZIP.length() - 1)).normalize();
    }


    /**
     * @param dirWeb a directory {@link #dirWebKept} gave
     * @return the zip it is unpacked from, beside it
     */
    static Path fileZipOf(Path dirWeb) {
        return dirWeb.resolveSibling(dirWeb.getFileName() + "." + STR_EXT_ZIP);
    }


    /**
     * @param setup a setup
     * @return every web root of it that a coordinate names, each once, in
     *         file order
     */
    public static List<Path> lstDirWebKept(SetupDescription setup) {
        Path dirRepo = dirRepository();
        Set<Path> setOut = new LinkedHashSet<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            SetupDescription.Front front = unit.front();
            if (front != null && front.dirRoot() != null && front.dirRoot().startsWith(dirRepo))
                setOut.add(front.dirRoot());
        }
        return new ArrayList<>(setOut);
    }


    /**
     * @return where fetched files are kept on this machine
     */
    public static Path dirRepository() {
        return RaposzaHome.dirHome().resolve(STR_DIR).toAbsolutePath().normalize();
    }


    /**
     * @return this machine's file with the repository's address and login
     */
    public static Path fileSettings() {
        return RaposzaHome.dirHome().resolve(STR_FILE_SETTINGS);
    }


    /**
     * @param strCoordinate `<group>:<artifact>:<version>`
     * @param strExt dar or jar
     * @return where its file is kept, whether or not it has been fetched
     */
    public static Path fileKept(String strCoordinate, String strExt) {
        return dirRepository().resolve(strPathIn(strCoordinate, strExt)).normalize();
    }


    /**
     * @param setup a setup
     * @return every DAR, jar and web zip of it that a coordinate names, each
     *         once, in file order
     */
    public static List<Path> lstFileKept(SetupDescription setup) {
        Path dirRepo = dirRepository();
        Set<Path> setOut = new LinkedHashSet<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            for (Path fileDar : unit.lstDar()) {
                if (fileDar.startsWith(dirRepo))
                    setOut.add(fileDar);
            }
            for (SetupDescription.App app : unit.lstApp()) {
                if (app.fileJar().startsWith(dirRepo))
                    setOut.add(app.fileJar());
            }
            SetupDescription.Front front = unit.front();
            if (front != null && front.dirRoot() != null && front.dirRoot().startsWith(dirRepo))
                setOut.add(fileZipOf(front.dirRoot()));
        }
        for (SetupDescription.Standalone standalone : setup.lstStandalone()) {
            if (standalone.app().fileJar().startsWith(dirRepo))
                setOut.add(standalone.app().fileJar());
        }
        return new ArrayList<>(setOut);
    }


    /**
     * Fetches every coordinate of a setup that is not kept yet.
     *
     * @param setup a setup
     * @return one line per coordinate's file: kept already, or fetched, with
     *         its sha256; then one per web root: kept, or unpacked
     * @throws IllegalArgumentException when one cannot be fetched or
     *         unpacked; the message names the file, the address and what
     *         answered, never the login
     */
    public static List<String> lstFetch(SetupDescription setup) {
        List<String> lstOut = new ArrayList<>(
                lstFetch(lstFileKept(setup), dirRepository(), fileSettings()));
        lstOut.addAll(lstUnpack(lstDirWebKept(setup), dirRepository()));
        return lstOut;
    }


    /**
     * @param lstDirWeb the web roots to have, each below `dirRepo` with its
     *        zip beside it
     * @param dirRepo where fetched files are kept
     * @return one line per web root
     * @throws IllegalArgumentException when a zip cannot be unpacked, has
     *         an entry that would leave its directory, or has no
     *         `index.html` at the top
     */
    static List<String> lstUnpack(List<Path> lstDirWeb, Path dirRepo) {
        List<String> lstOut = new ArrayList<>();
        for (Path dirWeb : lstDirWeb) {
            String strPath = dirRepo.relativize(dirWeb).toString().replace('\\', '/');
            if (Files.isDirectory(dirWeb)) {
                lstOut.add("  kept     " + strPath + "/");
                continue;
            }
            int cntFile = cntUnpack(fileZipOf(dirWeb), dirWeb);
            lstOut.add("  unpacked " + strPath + "/  " + cntFile + " files");
        }
        return lstOut;
    }


    /**
     * UNPACKED BESIDE ITS PLACE, THEN MOVED, as a fetch is: an unpacking
     * that is cut off leaves no directory the next start would serve.
     *
     * @param fileZip the zip
     * @param dirWeb where its files are to be
     * @return how many files it held
     */
    private static int cntUnpack(Path fileZip, Path dirWeb) {
        Path dirPart = dirWeb.resolveSibling(dirWeb.getFileName() + ".part");
        try {
            deleteTree(dirPart);
            Files.createDirectories(dirPart);
            int cntFile = 0;
            try (ZipInputStream in = new ZipInputStream(Files.newInputStream(fileZip))) {
                ZipEntry entry = in.getNextEntry();
                while (entry != null) {
                    Path pathOut = dirPart.resolve(entry.getName()).normalize();
                    if (!pathOut.startsWith(dirPart))
                        throw new IllegalArgumentException(fileZip + ": the entry "
                                + entry.getName() + " would leave the directory it is"
                                + " unpacked in");
                    if (entry.isDirectory()) {
                        Files.createDirectories(pathOut);
                    }
                    else {
                        Path dirParent = pathOut.getParent();
                        if (dirParent != null)
                            Files.createDirectories(dirParent);
                        Files.copy(in, pathOut, StandardCopyOption.REPLACE_EXISTING);
                        cntFile++;
                    }
                    entry = in.getNextEntry();
                }
            }
            if (!Files.isRegularFile(dirPart.resolve(STR_FILE_INDEX)))
                throw new IllegalArgumentException(fileZip + ": no " + STR_FILE_INDEX
                        + " at the top");
            Files.move(dirPart, dirWeb, StandardCopyOption.ATOMIC_MOVE);
            return cntFile;
        }
        catch (IOException ex) {
            throw new IllegalArgumentException("could not unpack " + fileZip + ": "
                    + ex.getMessage(), ex);
        }
    }


    private static void deleteTree(Path dirGone) throws IOException {
        if (!Files.exists(dirGone))
            return;
        try (Stream<Path> strm = Files.walk(dirGone)) {
            for (Path pathGone : strm.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(pathGone);
            }
        }
    }


    /**
     * @param lstFile the files to have, each below `dirRepo`
     * @param dirRepo where fetched files are kept
     * @param fileSettings the file with `url`, `user` and `password`; read
     *        only when something has to be fetched
     * @return one line per file
     * @throws IllegalArgumentException when one cannot be fetched
     */
    static List<String> lstFetch(List<Path> lstFile, Path dirRepo, Path fileSettings) {
        List<String> lstOut = new ArrayList<>();
        Properties props = null;
        HttpClient client = null;
        for (Path file : lstFile) {
            String strPath = dirRepo.relativize(file).toString().replace('\\', '/');
            if (Files.isRegularFile(file)) {
                lstOut.add("  kept     " + strPath + "  sha256 " + strSha256(file));
                continue;
            }
            if (props == null) {
                if (!Files.isRegularFile(fileSettings))
                    throw new IllegalArgumentException(strPath + " has to be fetched and there"
                            + " is no " + fileSettings + " with " + STR_KEY_URL + ", "
                            + STR_KEY_USER + " and " + STR_KEY_PASSWORD);
                props = RaposzaHome.properties(fileSettings);
                client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                        .connectTimeout(TIMEOUT_CONNECT)
                        .followRedirects(HttpClient.Redirect.NEVER).build();
            }
            fetch(client, props, fileSettings, strPath, file);
            lstOut.add("  fetched  " + strPath + "  sha256 " + strSha256(file));
        }
        return lstOut;
    }


    /**
     * WRITTEN BESIDE ITS PLACE, THEN MOVED: a fetch that is cut off leaves no
     * file that the next start would take for a release.
     */
    private static void fetch(HttpClient client, Properties props, Path fileSettings,
            String strPath, Path file) {
        String strUrl = props.getProperty(STR_KEY_URL, "").trim();
        if (strUrl.isEmpty())
            throw new IllegalArgumentException(strPath + " has to be fetched and "
                    + fileSettings + " has no " + STR_KEY_URL);
        String strAddress = (strUrl.endsWith("/") ? strUrl : strUrl + "/") + strPath;
        String strUser = props.getProperty(STR_KEY_USER, "").trim();
        // BEFORE ANY REQUEST, and without the address: it may carry a login too.
        if (!strUser.isEmpty() && !isLoginSendable(strUrl))
            throw new IllegalArgumentException(strPath + " has to be fetched and "
                    + fileSettings + " names a " + STR_KEY_USER + " with a " + STR_KEY_URL
                    + " that is not https: a login is only sent over https, or over http to"
                    + " this machine itself");
        Path filePart = file.resolveSibling(file.getFileName() + ".part");
        try {
            HttpRequest.Builder bld = HttpRequest.newBuilder(URI.create(strAddress))
                    .timeout(TIMEOUT_FETCH).GET();
            if (!strUser.isEmpty()) {
                String strPair = strUser + ":" + props.getProperty(STR_KEY_PASSWORD, "");
                bld.header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString(strPair.getBytes(StandardCharsets.UTF_8)));
            }
            Path dirParent = file.getParent();
            if (dirParent != null)
                Files.createDirectories(dirParent);
            HttpResponse<Path> response = client.send(bld.build(),
                    HttpResponse.BodyHandlers.ofFile(filePart));
            if (response.statusCode() != 200) {
                Files.deleteIfExists(filePart);
                throw new IllegalArgumentException("GET " + strAddress + " answered "
                        + response.statusCode() + "; the address and the login are in "
                        + fileSettings);
            }
            Files.move(filePart, file, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (IOException ex) {
            throw new IllegalArgumentException("GET " + strAddress + " failed: "
                    + ex.getMessage(), ex);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("interrupted while fetching " + strAddress, ex);
        }
    }


    /**
     * @param strUrl a repository's address
     * @return whether a login may be sent to it: https, or http to this
     *         machine's loopback - `localhost`, 127.0.0.0/8 or `[::1]`
     */
    static boolean isLoginSendable(String strUrl) {
        URI uri;
        try {
            uri = URI.create(strUrl.trim());
        }
        catch (IllegalArgumentException ex) {
            return false;
        }
        String strScheme = uri.getScheme();
        String strHost = uri.getHost();
        if (strScheme == null || strHost == null)
            return false;
        if ("https".equalsIgnoreCase(strScheme))
            return true;
        if (!"http".equalsIgnoreCase(strScheme))
            return false;
        return "localhost".equalsIgnoreCase(strHost) || "[::1]".equals(strHost)
                || PAT_LOOPBACK_V4.matcher(strHost).matches();
    }


    /**
     * @param file a file
     * @return its sha256, hex, or `unreadable`
     */
    static String strSha256(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] arrBuffer = new byte[65536];
            int cntRead = in.read(arrBuffer);
            while (cntRead >= 0) {
                digest.update(arrBuffer, 0, cntRead);
                cntRead = in.read(arrBuffer);
            }
            return HexFormat.of().formatHex(digest.digest());
        }
        catch (IOException | NoSuchAlgorithmException ex) {
            return "unreadable";
        }
    }
}
