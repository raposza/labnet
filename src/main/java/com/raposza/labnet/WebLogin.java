// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.raposza.runtime.settings.RaposzaHome;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LABNET'S LOGIN, IN FRONT OF EVERY PAGE IT SERVES - ticket labnet-8, his
 * decisions of 2026-12-17 06:49: "It's always on. It covers everything."
 * {@link LocalNetWeb} asks it for every request on every port it serves:
 * the entry point with each unit's front, the standalone apps' pages, the
 * control page and Splice's pages, and each participant's own page port.
 *
 * A FORM AND A SESSION COOKIE, NOT HTTP BASIC - his choice of 2026-12-17.
 * The Splice pages and the units' fronts send their own
 * `Authorization: Bearer` tokens through the same server, and HTTP Basic
 * would take that header. The form is {@link #STR_PATH_LOGIN} on every host;
 * it sets {@link #STR_COOKIE}, HttpOnly and SameSite=Strict, `Secure` when
 * the request came over https as a reverse proxy states it
 * ({@link #STR_HEADER_PROTO}), and for the whole domain when the stack has
 * one other than `localhost`, so one sign-in serves every page under it.
 * Under `localhost` the cookie is the host's own: one sign-in per page name.
 * The cookie is never passed on to what a page forwards to.
 *
 * WITHOUT THE COOKIE a page a browser opens is sent to the form and back
 * again after it; anything else is answered 401. A program signs in by
 * POSTing the form, `user` and `password`, and keeps the cookie.
 *
 * THE USER AND THE PASSWORD ARE THIS MACHINE'S, in a properties file:
 * `login.user` and `login.password` of an install's `labnet.properties`, or
 * {@link #STR_FILE_HOME} under the Raposza home. When the file has no
 * password one is made, written there, owner-only where the file system
 * has POSIX permissions, and the start says where. Never in a bundle.
 *
 * A USER PER PAGE - ticket labnet-23, his word of 2026-12-22 19:35: "We
 * need different web users [...] Same password, different usernames." The
 * same file states `login.<host>.user`, and `login.<host>.password` where
 * the password is not `login.password`; `<host>` is the first part of the
 * page's name. {@link #accountOf} says whose a page is, and a session opens
 * its own user's pages only. Such a page's cookie is the host's own, so a
 * sign-in there does not take the place of another page's.
 *
 * ONE PAGE IS EVERY USER'S - ticket labnet-28: the identity provider's
 * sign-in, which the apps of every page send their people to
 * ({@link #useHostOfAnyUser}). A session of any user the file states opens
 * it.
 *
 * THE SESSIONS ARE IN MEMORY: a restart asks for the login again. At
 * {@link #N_SESSION_MAX} sessions every one is dropped.
 *
 * WHAT IS NOT BEHIND IT: what listens on loopback only - the nodes'
 * ports, the control interface's own port and the apps' own ports - which
 * only a program on this machine reaches.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T06:57:52Z, a user per page 2026-12-22T19:55:25Z, a
 * page of every user 2026-12-23T20:33:11Z
 */
public final class WebLogin {

    /** The cookie that carries a session. */
    public static final String STR_COOKIE = "labnet_session";

    /** The form, on every host LabNet serves. */
    public static final String STR_PATH_LOGIN = "/_labnet/login";

    /** Ends the session. */
    public static final String STR_PATH_LOGOUT = "/_labnet/logout";

    public static final String STR_KEY_USER = "login.user";

    public static final String STR_KEY_PASSWORD = "login.password";

    /** The user written when a file names none. */
    public static final String STR_USER_DEFAULT = "labnet";

    /** Under the Raposza home: the login of a LabNet started without an install. */
    public static final String STR_FILE_HOME = "labnet/login.properties";

    /** What a reverse proxy that terminates TLS states the scheme in. */
    public static final String STR_HEADER_PROTO = "X-Forwarded-Proto";

    /** A page's own user or password: `login.<host>.user`, `login.<host>.password`. */
    private static final Pattern PAT_KEY_PAGE = Pattern.compile(
            "login\\.([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)\\.(user|password)");

    /** What {@link #strSecretNew} makes: {@link #N_BYTES_SECRET} bytes, base64url. */
    private static final Pattern PAT_SECRET_MADE = Pattern.compile("[A-Za-z0-9_-]{32}");

    /**
     * THE NAMES EVERY PARTICIPANT'S PAGES SHARE, `wallet.<domain>` and its
     * kind: whose such a page is, is the participant's to say and not the
     * name's.
     */
    private static final Set<String> SET_LABEL_SHARED = Set.of(LocalNetUi.STR_LABEL_WALLET,
            LocalNetUi.STR_LABEL_ANS, LocalNetUi.STR_LABEL_CANTON, LocalNetUi.STR_LABEL_JSON);

    /** At this many sessions every one is dropped. */
    static final int N_SESSION_MAX = 10000;

    private static final int N_BYTES_SECRET = 24;

    private static final int N_BYTES_FORM_MAX = 8192;

    /** How long a wrong user or password is kept waiting. */
    private static final long N_MS_REFUSED = 1000L;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Stands for every user the file states; nobody signs in as it. */
    private static final Account ACCOUNT_ANY = new Account("any", strSecretNew(), true);

    /** Who opens a page that has no user of its own. */
    private final Account accountMain;

    /** The first part of a page's name to that page's own user. */
    private final Map<String, Account> mapPage;
    private final Path fileSource;

    /** A session to its user. */
    private final Map<String, String> mapSession = new ConcurrentHashMap<>();

    /** The stack's own checks of its pages; never handed out, never dropped. */
    private final String strSessionInternal = strSecretNew();

    /** The domain a cookie is set for, or null for the host's own. */
    private volatile String strDomainCookie;

    /** The page every user opens, or null for none. */
    private volatile String strHostAny;

    /**
     * Who opens a page.
     *
     * @param strUser the user
     * @param strPassword the password
     * @param flagOwn whether it is a page's own, stated for it
     */
    record Account(String strUser, String strPassword, boolean flagOwn) {

        Account {
            if (strUser == null || strUser.isBlank())
                throw new IllegalArgumentException("a login needs a user");
            if (strPassword == null || strPassword.isEmpty())
                throw new IllegalArgumentException("a login needs a password");
        }


        /**
         * A PASSWORD LABNET MADE IS NOT PRINTED. The file does not say who
         * wrote it, so it is told by its shape.
         *
         * @return the password, or null when it is one LabNet made
         */
        String strPasswordShown() {
            return PAT_SECRET_MADE.matcher(strPassword).matches() ? null : strPassword;
        }
    }


    /**
     * @param strUser the user
     * @param strPassword the password
     * @param fileSource where they were read, for what is printed; may be null
     */
    public WebLogin(String strUser, String strPassword, Path fileSource) {
        this(strUser, strPassword, fileSource, Map.of());
    }


    /**
     * @param strUser the user of every page without its own
     * @param strPassword the password
     * @param fileSource where they were read, for what is printed; may be null
     * @param mapPageNew the first part of a page's name to its own user
     * @throws IllegalArgumentException when one user has two passwords: a
     *         session is its user's, so the weaker would open both pages
     */
    WebLogin(String strUser, String strPassword, Path fileSource,
            Map<String, Account> mapPageNew) {
        this.accountMain = new Account(strUser, strPassword, false);
        this.mapPage = Collections.unmodifiableMap(new TreeMap<>(mapPageNew));
        this.fileSource = fileSource;
        Map<String, String> mapPassword = new HashMap<>();
        mapPassword.put(strUser, strPassword);
        for (Account account : mapPage.values()) {
            String strOther = mapPassword.putIfAbsent(account.strUser(), account.strPassword());
            if (strOther != null && !strOther.equals(account.strPassword()))
                throw new IllegalArgumentException(strWhere(fileSource) + "the user "
                        + account.strUser() + " is stated with two passwords");
        }
    }


    private static String strWhere(Path file) {
        return file == null ? "" : file + ": ";
    }


    /**
     * @param strKey a setting's name
     * @return whether it states a page's own user or password
     */
    static boolean isKeyPage(String strKey) {
        return PAT_KEY_PAGE.matcher(strKey).matches();
    }


    /**
     * @param strPage the first part of a page's name
     * @return the setting that states its user
     */
    static String strKeyUser(String strPage) {
        return "login." + strPage + ".user";
    }


    /**
     * @param strPage the first part of a page's name
     * @return the setting that states its user's password
     */
    static String strKeyPassword(String strPage) {
        return "login." + strPage + ".password";
    }


    /**
     * @param props what the file states
     * @param file the file, for what is said
     * @param strPasswordMain the password of a user stated without one
     * @return the first part of a page's name to that page's own user
     * @throws IllegalArgumentException for a password without its user
     */
    private static Map<String, Account> mapPageOf(Properties props, Path file,
            String strPasswordMain) {
        Map<String, Account> mapOut = new TreeMap<>();
        for (String strKey : props.stringPropertyNames()) {
            Matcher matcher = PAT_KEY_PAGE.matcher(strKey);
            if (!matcher.matches())
                continue;
            String strPage = matcher.group(1);
            String strUserPage = strOf(props, strKeyUser(strPage));
            String strPasswordPage = strOf(props, strKeyPassword(strPage));
            if (strUserPage == null && strPasswordPage != null)
                throw new IllegalArgumentException(strWhere(file) + strKeyPassword(strPage)
                        + " needs " + strKeyUser(strPage));
            if (strUserPage != null)
                mapOut.put(strPage, new Account(strUserPage,
                        strPasswordPage == null ? strPasswordMain : strPasswordPage, true));
        }
        return mapOut;
    }


    /**
     * @return where a LabNet started without an install keeps its login
     */
    public static Path fileHome() {
        return RaposzaHome.dirHome().resolve(STR_FILE_HOME);
    }


    /**
     * @param out told where a new password was written
     * @return the login of {@link #fileHome}
     * @throws IOException when the file cannot be read or written
     */
    public static WebLogin ofHome(Consumer<String> out) throws IOException {
        return ofFile(fileHome(), out);
    }


    /**
     * @param file a properties file: an install's `labnet.properties`, or
     *        {@link #fileHome}
     * @param out told, in one line, when a password was written
     * @return the login it states; a password made and written there first
     *         when it states none
     * @throws IOException when the file cannot be read or written
     * @throws IllegalArgumentException when it cannot be read as properties
     */
    public static WebLogin ofFile(Path file, Consumer<String> out) throws IOException {
        Path fileAbs = file.toAbsolutePath().normalize();
        boolean flagThere = Files.isRegularFile(fileAbs);
        Properties props = new Properties();
        if (flagThere) {
            try (Reader reader = Files.newBufferedReader(fileAbs, StandardCharsets.UTF_8)) {
                props.load(reader);
            }
            catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(fileAbs + " cannot be read as settings: "
                        + ex.getMessage(), ex);
            }
        }
        String strUserRead = strOf(props, STR_KEY_USER);
        String strUserNew = strUserRead == null ? STR_USER_DEFAULT : strUserRead;
        String strPasswordRead = strOf(props, STR_KEY_PASSWORD);
        if (strPasswordRead != null)
            return new WebLogin(strUserNew, strPasswordRead, fileAbs,
                    mapPageOf(props, fileAbs, strPasswordRead));

        String strPasswordNew = strSecretNew();
        StringBuilder bld = new StringBuilder();
        if (flagThere)
            bld.append('\n');
        bld.append("# LabNet's login: every page LabNet serves asks for it. Written ")
                .append(Instant.now().truncatedTo(ChronoUnit.SECONDS))
                .append(",\n# because there was none. Change it here and start again.\n");
        if (strUserRead == null)
            bld.append(STR_KEY_USER).append('=').append(strUserNew).append('\n');
        bld.append(STR_KEY_PASSWORD).append('=').append(strPasswordNew).append('\n');
        Path dirParent = fileAbs.getParent();
        if (dirParent != null)
            Files.createDirectories(dirParent);
        boolean flagPosix = FileSystems.getDefault().supportedFileAttributeViews()
                .contains("posix");
        if (!flagThere && flagPosix) {
            Files.createFile(fileAbs, PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString("rw-------")));
        }
        else if (!flagThere) {
            Files.createFile(fileAbs);
        }
        else if (flagPosix) {
            Files.setPosixFilePermissions(fileAbs, PosixFilePermissions.fromString("rw-------"));
        }
        Files.writeString(fileAbs, bld.toString(), StandardCharsets.UTF_8,
                StandardOpenOption.APPEND);
        out.accept("LABNET'S LOGIN WAS NOT SET: user " + strUserNew
                + ", a new password written to " + fileAbs);
        return new WebLogin(strUserNew, strPasswordNew, fileAbs,
                mapPageOf(props, fileAbs, strPasswordNew));
    }


    private static String strOf(Properties props, String strKey) {
        String strValue = props.getProperty(strKey);
        return strValue == null || strValue.isBlank() ? null : strValue.trim();
    }


    /**
     * @return a new random secret, URL-safe
     */
    static String strSecretNew() {
        byte[] arr = new byte[N_BYTES_SECRET];
        RANDOM.nextBytes(arr);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(arr);
    }


    /**
     * @return the user of every page without its own
     */
    public String strUser() {
        return accountMain.strUser();
    }


    /**
     * @return the first parts of the names of the pages with a user of their own
     */
    List<String> lstPage() {
        return List.copyOf(mapPage.keySet());
    }


    /**
     * WHOSE A PAGE IS: the user stated for the first part of its name, else
     * for the participant it belongs to, else `login.user`. A name every
     * participant's pages share goes by the participant first, so that
     * `wallet.<domain>` on a participant's own port is not another way into
     * a wallet that has a user.
     *
     * @param strHost the name of the page THAT IS SERVED, not the one asked
     *        for: a name no page has reaches the first page
     * @param strRole the participant the page belongs to, or null for none
     * @return who opens it
     */
    Account accountOf(String strHost, String strRole) {
        if (strHost.equals(strHostAny))
            return ACCOUNT_ANY;
        int nDot = strHost.indexOf('.');
        String strLabel = nDot < 0 ? strHost : strHost.substring(0, nDot);
        Account accountName = mapPage.get(strLabel);
        Account accountRole = strRole == null ? null : mapPage.get(strRole);
        Account accountFirst = SET_LABEL_SHARED.contains(strLabel) ? accountRole : accountName;
        if (accountFirst != null)
            return accountFirst;
        if (accountName != null)
            return accountName;
        return accountRole != null ? accountRole : accountMain;
    }


    /**
     * @return what a start says of the login, in one line
     */
    public String strSummary() {
        StringBuilder bld = new StringBuilder("every page asks for LabNet's login: user ")
                .append(accountMain.strUser());
        for (Map.Entry<String, Account> entry : mapPage.entrySet()) {
            bld.append(", for ").append(entry.getKey()).append(" user ")
                    .append(entry.getValue().strUser());
        }
        return bld.append(", the password in ").append(fileSource).toString();
    }


    /**
     * @return where the login was read, or null
     */
    public Path fileSource() {
        return fileSource;
    }


    /**
     * @param strDomain what every page name ends in; null, blank or
     *        `localhost` for a cookie of the host's own
     */
    public void useDomain(String strDomain) {
        if (strDomain == null || strDomain.isBlank()
                || LocalNetUi.STR_DOMAIN_DEFAULT.equals(strDomain.trim()))
            strDomainCookie = null;
        else
            strDomainCookie = strDomain.trim().toLowerCase(Locale.ROOT);
    }


    /**
     * @param strHost the name of the page that every user the file states
     *        opens, or null for none
     */
    void useHostOfAnyUser(String strHost) {
        strHostAny = strHost;
    }


    /**
     * @return the session the stack's own checks of its pages send
     */
    String strSessionInternal() {
        return strSessionInternal;
    }


    /**
     * @param strPath a request's path
     * @return whether this class answers it itself
     */
    public boolean isPath(String strPath) {
        return STR_PATH_LOGIN.equals(strPath) || STR_PATH_LOGOUT.equals(strPath);
    }


    /**
     * @param headers a request's headers
     * @param account who opens the page it is for - {@link #accountOf}
     * @return whether it carries a session of that user
     */
    boolean isSignedIn(Headers headers, Account account) {
        for (String strValue : lstSession(headers)) {
            String strUserSession = mapSession.get(strValue);
            if (strUserSession != null && (account == ACCOUNT_ANY
                    || account.strUser().equals(strUserSession)))
                return true;
            if (MessageDigest.isEqual(strValue.getBytes(StandardCharsets.UTF_8),
                    strSessionInternal.getBytes(StandardCharsets.UTF_8)))
                return true;
        }
        return false;
    }


    /**
     * @param headers a request's headers
     * @return the values of every {@link #STR_COOKIE} it carries
     */
    static List<String> lstSession(Headers headers) {
        List<String> lstOut = new ArrayList<>();
        List<String> lstCookie = headers.get("Cookie");
        if (lstCookie == null)
            return lstOut;
        String strName = STR_COOKIE + "=";
        for (String strHeader : lstCookie) {
            for (String strPair : strHeader.split(";")) {
                String strTrimmed = strPair.trim();
                if (strTrimmed.startsWith(strName))
                    lstOut.add(strTrimmed.substring(strName.length()));
            }
        }
        return lstOut;
    }


    /**
     * WHAT A PAGE FORWARDS IS NOT GIVEN THE SESSION.
     *
     * @param strCookie a `Cookie` header's value
     * @return it without {@link #STR_COOKIE}; empty when nothing else is left
     */
    static String strCookieWithout(String strCookie) {
        StringBuilder bld = new StringBuilder();
        String strName = STR_COOKIE + "=";
        for (String strPair : strCookie.split(";")) {
            String strTrimmed = strPair.trim();
            if (strTrimmed.isEmpty() || strTrimmed.startsWith(strName))
                continue;
            if (bld.length() > 0)
                bld.append("; ");
            bld.append(strTrimmed);
        }
        return bld.toString();
    }


    /**
     * @param strUserGiven what was typed as the user
     * @param strPasswordGiven what was typed as the password
     * @return whether both are those of a page without a user of its own
     */
    boolean isCredentials(String strUserGiven, String strPasswordGiven) {
        return isCredentials(accountMain, strUserGiven, strPasswordGiven);
    }


    /**
     * @param account who opens the page
     * @param strUserGiven what was typed as the user
     * @param strPasswordGiven what was typed as the password
     * @return whose user and password they are, or null when they do not
     *         open the page
     */
    private Account accountGiven(Account account, String strUserGiven,
            String strPasswordGiven) {
        if (account != ACCOUNT_ANY)
            return isCredentials(account, strUserGiven, strPasswordGiven) ? account : null;
        Account accountFound = isCredentials(accountMain, strUserGiven, strPasswordGiven)
                ? accountMain : null;
        // EVERY ONE IS COMPARED, found or not.
        for (Account accountPage : mapPage.values()) {
            if (isCredentials(accountPage, strUserGiven, strPasswordGiven)
                    && accountFound == null)
                accountFound = accountPage;
        }
        return accountFound;
    }


    /**
     * @param account who opens the page
     * @param strUserGiven what was typed as the user
     * @param strPasswordGiven what was typed as the password
     * @return whether both are that user's, compared in constant time
     */
    private static boolean isCredentials(Account account, String strUserGiven,
            String strPasswordGiven) {
        if (strUserGiven == null || strPasswordGiven == null)
            return false;
        boolean flagUser = MessageDigest.isEqual(strUserGiven.getBytes(StandardCharsets.UTF_8),
                account.strUser().getBytes(StandardCharsets.UTF_8));
        boolean flagPassword = MessageDigest.isEqual(
                strPasswordGiven.getBytes(StandardCharsets.UTF_8),
                account.strPassword().getBytes(StandardCharsets.UTF_8));
        // BOTH WERE COMPARED before either is looked at.
        if (!flagUser)
            return false;
        return flagPassword;
    }


    /**
     * @param account whose it is
     * @return a new session, kept until a restart or {@link #N_SESSION_MAX}
     */
    private String strSessionNew(Account account) {
        if (mapSession.size() >= N_SESSION_MAX)
            mapSession.clear();
        String strSession = strSecretNew();
        mapSession.put(strSession, account.strUser());
        return strSession;
    }


    /**
     * The form, a sign-in and a sign-out.
     *
     * @param exchange a request for {@link #STR_PATH_LOGIN} or
     *        {@link #STR_PATH_LOGOUT}
     * @param account who opens the page it is for - {@link #accountOf}
     */
    void handle(HttpExchange exchange, Account account) throws IOException {
        String strPath = exchange.getRequestURI().getPath();
        String strMethod = exchange.getRequestMethod();
        if (STR_PATH_LOGOUT.equals(strPath)) {
            for (String strValue : lstSession(exchange.getRequestHeaders())) {
                // THIS PAGE'S USER ONLY: the domain's cookie of another user
                // comes along with the host's own.
                if (account == ACCOUNT_ANY)
                    mapSession.remove(strValue);
                else
                    mapSession.remove(strValue, account.strUser());
            }
            exchange.getResponseHeaders().add("Set-Cookie",
                    strCookie("", exchange, account, true));
            redirect(exchange, STR_PATH_LOGIN);
            return;
        }
        if ("POST".equals(strMethod)) {
            Map<String, String> mapForm = mapForm(readForm(exchange.getRequestBody()));
            String strNext = strNextSafe(mapForm.get("next"));
            Account accountGiven = accountGiven(account, mapForm.get("user"),
                    mapForm.get("password"));
            if (accountGiven != null) {
                exchange.getResponseHeaders().add("Set-Cookie", strCookie(
                        strSessionNew(accountGiven), exchange, accountGiven, false));
                redirect(exchange, strNext);
                return;
            }
            pause();
            send(exchange, 401, "text/html; charset=utf-8",
                    strPage(strNext, "The user or the password is wrong."));
            return;
        }
        if ("GET".equals(strMethod) || "HEAD".equals(strMethod)) {
            send(exchange, 200, "text/html; charset=utf-8", strPage(
                    strNextSafe(mapForm(exchange.getRequestURI().getRawQuery()).get("next")),
                    null));
            return;
        }
        send(exchange, 405, "text/plain; charset=utf-8", strMethod + " is not what "
                + strPath + " takes\n");
    }


    /**
     * WITHOUT A SESSION: a page a browser opens goes to the form and comes
     * back after it; anything else is 401.
     *
     * @param exchange the request
     */
    public void refuse(HttpExchange exchange) throws IOException {
        String strMethod = exchange.getRequestMethod();
        String strAccept = exchange.getRequestHeaders().getFirst("Accept");
        if (("GET".equals(strMethod) || "HEAD".equals(strMethod)) && strAccept != null
                && strAccept.contains("text/html")) {
            URI uri = exchange.getRequestURI();
            String strNext = uri.getRawPath()
                    + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
            redirect(exchange, STR_PATH_LOGIN + "?next="
                    + URLEncoder.encode(strNext, StandardCharsets.UTF_8));
            return;
        }
        send(exchange, 401, "text/plain; charset=utf-8", "sign in to LabNet first: "
                + STR_PATH_LOGIN + "\n");
    }


    /**
     * @param strValue the session, or empty to end it
     * @param exchange the request it answers
     * @param account whose it is: a page's own user has a cookie of the
     *        host's own, whatever the domain
     * @param flagExpire whether the cookie is to be deleted
     * @return the `Set-Cookie` value
     */
    private String strCookie(String strValue, HttpExchange exchange, Account account,
            boolean flagExpire) {
        StringBuilder bld = new StringBuilder(STR_COOKIE).append('=').append(strValue)
                .append("; Path=/; HttpOnly; SameSite=Strict");
        String strDomain = strDomainCookie;
        String strHost = strHostName(exchange.getRequestHeaders().getFirst("Host"));
        // A DOMAIN THE HOST IS NOT UNDER is refused by the browser, which
        // would leave the form answering forever: the host's own then.
        if (!account.flagOwn() && strDomain != null
                && (strHost.equals(strDomain) || strHost.endsWith("." + strDomain)))
            bld.append("; Domain=").append(strDomain);
        if ("https".equalsIgnoreCase(
                String.valueOf(exchange.getRequestHeaders().getFirst(STR_HEADER_PROTO)).trim()))
            bld.append("; Secure");
        if (flagExpire)
            bld.append("; Max-Age=0");
        return bld.toString();
    }


    /**
     * @param strHeader a `Host` header, or null
     * @return its name without the port, lower case; empty for null
     */
    static String strHostName(String strHeader) {
        if (strHeader == null)
            return "";
        String strName = strHeader.trim().toLowerCase(Locale.ROOT);
        if (strName.startsWith("[")) {
            int nEnd = strName.indexOf(']');
            return nEnd < 0 ? strName : strName.substring(0, nEnd + 1);
        }
        int nColon = strName.lastIndexOf(':');
        return nColon > 0 ? strName.substring(0, nColon) : strName;
    }


    /**
     * WHERE A SIGN-IN RETURNS TO: a path of the same host and nothing else.
     *
     * @param strNext what the form or the query carried, or null
     * @return it when it is a path of this host, else `/`
     */
    static String strNextSafe(String strNext) {
        if (strNext == null || !strNext.startsWith("/") || strNext.startsWith("//")
                || strNext.indexOf('\\') >= 0 || strNext.indexOf('\r') >= 0
                || strNext.indexOf('\n') >= 0 || strNext.startsWith(STR_PATH_LOGIN))
            return "/";
        return strNext;
    }


    /**
     * @param in a form's body
     * @return it, or empty when it is longer than any form of this class
     */
    private static String readForm(InputStream in) throws IOException {
        byte[] arr = in.readNBytes(N_BYTES_FORM_MAX + 1);
        return arr.length > N_BYTES_FORM_MAX ? "" : new String(arr, StandardCharsets.UTF_8);
    }


    /**
     * @param strForm `a=b&c=d`, URL-encoded, or null
     * @return name to value; the first of a name twice
     */
    static Map<String, String> mapForm(String strForm) {
        Map<String, String> mapOut = new LinkedHashMap<>();
        if (strForm == null || strForm.isEmpty())
            return mapOut;
        for (String strPair : strForm.split("&")) {
            int nEq = strPair.indexOf('=');
            if (nEq <= 0)
                continue;
            try {
                mapOut.putIfAbsent(URLDecoder.decode(strPair.substring(0, nEq),
                        StandardCharsets.UTF_8), URLDecoder.decode(strPair.substring(nEq + 1),
                                StandardCharsets.UTF_8));
            }
            catch (IllegalArgumentException ex) {
                // a pair that is not URL-encoded is left out
            }
        }
        return mapOut;
    }


    private static void pause() {
        try {
            Thread.sleep(N_MS_REFUSED);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }


    private static void redirect(HttpExchange exchange, String strLocation) throws IOException {
        exchange.getResponseHeaders().set("Location", strLocation);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(303, -1);
    }


    private static void send(HttpExchange exchange, int nStatus, String strType, String strBody)
            throws IOException {
        byte[] arrBody = strBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", strType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if ("HEAD".equals(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(nStatus, -1);
            return;
        }
        exchange.sendResponseHeaders(nStatus, arrBody.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(arrBody);
        }
    }


    /**
     * THE FORM LOADS NOTHING: it is served on every host, where the design
     * package's files are not.
     *
     * @param strNext where a sign-in returns to
     * @param strSaid what went wrong, or null
     * @return the page
     */
    static String strPage(String strNext, String strSaid) {
        return "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                + "<title>LabNet - sign in</title>\n<style>\n"
                + "body { font-family: system-ui, sans-serif; max-width: 22rem;"
                + " margin: 4rem auto; padding: 0 1rem; }\n"
                + "label { display: block; margin-top: 1rem; }\n"
                + "input { width: 100%; padding: 0.4rem; box-sizing: border-box; }\n"
                + "button { margin-top: 1.5rem; padding: 0.4rem 1.2rem; }\n"
                + "</style>\n</head>\n<body>\n<h1>LabNet</h1>\n"
                + (strSaid == null ? "" : "<p><strong>" + strEscape(strSaid) + "</strong></p>\n")
                + "<form method=\"post\" action=\"" + STR_PATH_LOGIN + "\">\n"
                + "<input type=\"hidden\" name=\"next\" value=\"" + strEscape(strNext) + "\">\n"
                + "<label>User<input name=\"user\" autocomplete=\"username\" autofocus></label>\n"
                + "<label>Password<input name=\"password\" type=\"password\""
                + " autocomplete=\"current-password\"></label>\n"
                + "<button type=\"submit\">Sign in</button>\n</form>\n</body>\n</html>\n";
    }


    private static String strEscape(String str) {
        return str.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
