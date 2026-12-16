// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raposza.runtime.process.AppSpec;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A setup's identity provider: Raposza OIDC as one more supervised jar, and
 * what a setup registers at it.
 *
 * THE JAR IS `com.raposza.oidc:raposza-oidc-server`, classifier `app`. The
 * description file names no jar for it, so it is looked for as Raposza
 * Tech's Sandbox looks for it (`JwtMintProcess.fileJarFound`): the one the
 * command line names, else the newest `raposza-oidc-server-*-app.jar` in
 * the local Maven repository.
 *
 * ONE PROVIDER PER SETUP, with its keys, users and clients under the
 * setup's run directory. It is not the Sandbox's provider and shares
 * nothing with it.
 *
 * IT BINDS LOOPBACK and its issuer is the loopback address, as the apps'
 * ports are. A provider reached from other machines, behind the entry
 * point, belongs to the server install.
 *
 * USERS AND CLIENTS GO THROUGH `/api/ui/users` AND `/api/ui/clients`, with
 * the admin credential as HTTP Basic (`UiController` and `AdminGuard` of
 * oidc-server 0.5.1). The seed settings are read only while the provider's
 * files do not exist, so a request is the route that works at every start.
 *
 * ONE AUDIENCE PER SETUP, {@link #strAudience}: every app server asks for
 * it and every participant's second verifier demands it. Canton takes one
 * audience per verifier and refuses two verifiers with the same one, so it
 * is never the bundle's.
 *
 * EVERY PASSWORD IS {@link #STR_PASSWORD}, the users' and the admin's,
 * shown plainly: his decision of 2026-09-23 for the Sandbox, taken over
 * here. A client's secret is made for each start and is never printed.
 *
 * Author Claude/bentzn
 * Generated 2026-12-16T06:22:34Z, the setup's audience 2026-12-16T12:40:29Z
 */
public final class SetupIdentity {

    /** `identity.provider` of the description file. */
    public static final String STR_PROVIDER = "raposza-oidc";

    /** The provider's name among the setup's processes; no unit may hold it. */
    public static final String STR_NAME = "raposza-oidc";

    public static final String STR_ADMIN_USER = "admin";

    public static final String STR_PASSWORD = "123456";

    public static final String STR_PATH_JWKS = "/oauth2/jwks";

    /** What a setup's audience starts with; the setup's name follows. */
    public static final String STR_PREFIX_AUDIENCE = "labnet-";

    /**
     * The longest a token of the provider may live for a participant to
     * take it, written as `max-token-life`. An app server asks for no
     * lifetime of its own; what the provider then issues at is NOT READ
     * here, and a token that lives longer than this is refused. Raposza
     * OIDC's tokens were taken under it on Canton 3.8.1, his run of
     * 2026-12-16 12:56.
     */
    public static final Duration TTL_TOKEN_MAX = Duration.ofHours(24);

    public static final String STR_PATH_USERS = "/api/ui/users";

    public static final String STR_PATH_CLIENTS = "/api/ui/clients";

    /** The environment variable an app's client secret arrives in. */
    public static final String STR_ENV_CLIENT_SECRET = "RAPOSZA_UNIT_OIDC_CLIENT_SECRET";

    /**
     * The provider refuses a client without a redirect URI; a unit without
     * a web front is sent back nowhere, and nothing listens here.
     */
    public static final String STR_REDIRECT_NONE = "http://127.0.0.1/no-redirect";

    /** Under the run directory: the provider's keys, users and clients. */
    public static final String STR_DIR_KEYS = "oidc";

    private static final String STR_GLOB_JAR = "raposza-oidc-server-*-app.jar";

    private static final String STR_PATH_ARTIFACT = "com/raposza/oidc/raposza-oidc-server";

    private static final int N_BYTES_SECRET = 24;

    private static final Duration TIMEOUT_CALL = Duration.ofSeconds(10);

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT_CALL).build();

    private final String strIssuer;


    /**
     * @param strIssuer the provider's base url, no trailing slash
     */
    public SetupIdentity(String strIssuer) {
        this.strIssuer = strIssuer;
    }


    /**
     * @param nPort the provider's port
     * @return its issuer, which is the address it is reached on
     */
    public static String strIssuer(int nPort) {
        return "http://" + LocalNetRunner.STR_HOST + ":" + nPort;
    }


    /**
     * @param strSetup the setup's name
     * @return the one audience of that setup's tokens
     */
    public static String strAudience(String strSetup) {
        return STR_PREFIX_AUDIENCE + strSetup;
    }


    /**
     * @param fileJarPinned the jar the command line names, or null
     * @return that jar, or the newest in the local Maven repository; null
     *         when there is none
     */
    public static Path fileJarFound(Path fileJarPinned) {
        if (fileJarPinned != null)
            return Files.isRegularFile(fileJarPinned) ? fileJarPinned : null;
        String strRepo = System.getProperty("maven.repo.local");
        Path dirRepo = strRepo != null && !strRepo.isBlank() ? Path.of(strRepo.trim())
                : Path.of(System.getProperty("user.home", ".")).resolve(".m2")
                        .resolve("repository");
        return fileNewestBelow(dirRepo.resolve(STR_PATH_ARTIFACT));
    }


    /**
     * @param dirArtifact the artefact's directory, one directory per version
     * @return the newest app jar in any of them, or null
     */
    static Path fileNewestBelow(Path dirArtifact) {
        Path fileBest = null;
        long nMsBest = Long.MIN_VALUE;
        if (!Files.isDirectory(dirArtifact))
            return null;
        try (DirectoryStream<Path> streamVersion = Files.newDirectoryStream(dirArtifact)) {
            for (Path dirVersion : streamVersion) {
                if (!Files.isDirectory(dirVersion))
                    continue;
                try (DirectoryStream<Path> streamJar =
                        Files.newDirectoryStream(dirVersion, STR_GLOB_JAR)) {
                    for (Path fileJar : streamJar) {
                        long nMs = Files.getLastModifiedTime(fileJar).toMillis();
                        if (fileBest == null || nMs > nMsBest) {
                            fileBest = fileJar;
                            nMsBest = nMs;
                        }
                    }
                }
            }
        }
        catch (IOException ex) {
            // An unreadable repository is an empty one here.
            return null;
        }
        return fileBest;
    }


    /**
     * @param fileJar the provider's runnable jar
     * @param dirRun the setup's run directory
     * @param nPort the provider's port
     * @return the provider as an app: loopback, its issuer pinned, its
     *         files under the run directory, the admin password in the
     *         environment, ready when it serves its public keys
     */
    public static AppSpec spec(Path fileJar, Path dirRun, int nPort) {
        Map<String, String> mapProperty = new LinkedHashMap<>();
        mapProperty.put("server.port", String.valueOf(nPort));
        mapProperty.put("server.address", LocalNetRunner.STR_HOST);
        mapProperty.put("raposza.oidc.issuer", strIssuer(nPort));
        mapProperty.put("raposza.oidc.dir-keys",
                dirRun.resolve(STR_DIR_KEYS).toAbsolutePath().toString());
        return new AppSpec(STR_NAME, fileJar,
                dirRun.resolve(SetupRunner.STR_DIR_APPS).resolve(STR_NAME), 0, mapProperty,
                Map.of("RAPOSZA_OIDC_ADMIN_PASSWORD", STR_PASSWORD),
                URI.create(strIssuer(nPort) + STR_PATH_JWKS), List.of());
    }


    /**
     * @return a client secret for one start, URL-safe
     */
    public static String strSecretNew() {
        byte[] arrBytes = new byte[N_BYTES_SECRET];
        RANDOM.nextBytes(arrBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(arrBytes);
    }


    /**
     * Adds a user, or brings an existing one's password into line.
     *
     * @param strName the user, which is the `sub` of its tokens
     * @throws IOException when the provider refuses or cannot be reached
     * @throws InterruptedException when interrupted
     */
    public void putUser(String strName) throws IOException, InterruptedException {
        post(STR_PATH_USERS, strBodyUser(strName));
    }


    /**
     * Registers a confidential client, or replaces it.
     *
     * @param idClient the client id
     * @param strSecret its secret
     * @param lstRedirect where a sign-in may return to; empty for nowhere
     * @throws IOException when the provider refuses or cannot be reached
     * @throws InterruptedException when interrupted
     */
    public void putClient(String idClient, String strSecret, List<String> lstRedirect)
            throws IOException, InterruptedException {
        post(STR_PATH_CLIENTS, strBodyClient(idClient, strSecret, lstRedirect));
    }


    static String strBodyUser(String strName) {
        ObjectNode nodeRoot = MAPPER.createObjectNode();
        nodeRoot.put("name", strName);
        nodeRoot.put("password", STR_PASSWORD);
        return nodeRoot.toString();
    }


    static String strBodyClient(String idClient, String strSecret, List<String> lstRedirect) {
        ObjectNode nodeRoot = MAPPER.createObjectNode();
        nodeRoot.put("client_id", idClient);
        nodeRoot.put("secret", strSecret);
        nodeRoot.put("redirect_uris", lstRedirect.isEmpty() ? STR_REDIRECT_NONE
                : String.join(" ", lstRedirect));
        return nodeRoot.toString();
    }


    private void post(String strPath, String strBody) throws IOException, InterruptedException {
        String strPair = STR_ADMIN_USER + ":" + STR_PASSWORD;
        HttpRequest request = HttpRequest.newBuilder(URI.create(strIssuer + strPath))
                .timeout(TIMEOUT_CALL)
                .header("Content-Type", "application/json")
                .header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString(strPair.getBytes(StandardCharsets.UTF_8)))
                .POST(HttpRequest.BodyPublishers.ofString(strBody, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = client.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 != 2)
            throw new IOException("POST " + strIssuer + strPath + " answered "
                    + response.statusCode() + ": " + response.body());
    }
}
