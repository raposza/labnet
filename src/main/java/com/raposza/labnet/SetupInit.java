// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A setup's INIT FILE: the parties, users and first contracts a fresh LabNet
 * is loaded with - plan `pontes-demo.md` 2.1, decision 24 of
 * `labnet-app-platform.md`. His word of 2026-12-17 07:33: it "is not an
 * actual export of thousands of records/contract. It's an 'init' with
 * participants, users, parties and maybe a few initial contracts", plain
 * JSON. Format 1:
 *
 * <pre>
 * {
 *   "format": 1,
 *   "parties": [ { "unit": "intermediary", "hint": "registry" } ],
 *   "users": [ { "unit": "seller", "id": "alice", "party": "alice",
 *                "actAs": ["alice"], "readAs": [] } ],
 *   "steps": [
 *     { "unit": "intermediary", "user": "registrar",
 *       "create": "#raposza-token-registry:Registry:Registry",
 *       "args": { "admin": "@registry" }, "label": "registry" },
 *     { "unit": "intermediary", "user": "registrar", "exercise": "registry",
 *       "choice": "Mint", "args": { "owner": "@seller/operator" },
 *       "created": { "holding1": "Holding:Holding" } }
 *   ]
 * }
 * </pre>
 *
 * A PARTY IS NAMED, NEVER WRITTEN AS AN ID: a fresh network gives it a new
 * id, and the loader puts that id in its place. `hint` is a party the file
 * allocates on its unit; `unit/user` is the primary party of a user the
 * description file makes there. Inside `args` a string `@<name>` is that
 * party's id and `#<label>` the id of a contract an earlier step made; a
 * string that is meant to begin with `@` or `#` doubles it.
 *
 * A STEP IS SUBMITTED BY ONE USER, through its unit's participant, acting as
 * its primary party unless `actAs` names others of the same unit. A contract
 * whose signatories are on several units is made the way its DARs make it,
 * by propose and accept: one step per party.
 *
 * EVERYTHING IS CHECKED BEFORE ANYTHING IS SENT: every name resolves, every
 * label is made before it is used, every party a user acts or reads as is on
 * the user's unit.
 *
 * Author Claude/bentzn
 * Generated 2026-12-17T07:43:39Z
 *
 * @param lstParty the parties, in file order
 * @param lstUser the users, in file order
 * @param lstStep the steps, in file order
 */
public record SetupInit(List<Party> lstParty, List<User> lstUser, List<Step> lstStep) {

    /** The one format this class reads. */
    public static final int N_FORMAT = 1;

    /** What an init file's name ends in. */
    public static final String STR_SUFFIX = ".init.json";

    /**
     * WRITTEN INTO THE CLUSTER'S OWN DIRECTORY when a load begins, so it goes
     * with the cluster: a reset to fresh deletes it, a snapshot carries it
     * and a reset to a snapshot brings back the one that was there.
     */
    public static final String STR_FILE_LOADED = "labnet-init-loaded.properties";

    /** The most an init file may hold. */
    public static final int N_BYTES_MAX = 1 << 20;

    /** In front of a party's name inside `args`. */
    public static final char CH_PARTY = '@';

    /** In front of a contract's label inside `args`. */
    public static final char CH_CONTRACT = '#';

    /** Between a unit and a user in a reference to a description user's party. */
    public static final char CH_UNIT = '/';

    /** A hint, a user, a label: what a party hint and a user id both take. */
    private static final Pattern PAT_NAME = Pattern.compile("[a-zA-Z0-9_-]+");

    /** `#<package name>:<module>:<entity>`, or a package id in place of the first. */
    private static final Pattern PAT_TEMPLATE = Pattern.compile("#?[^:#\\s]+:[^:\\s]+:[^:\\s]+");

    private static final Set<String> SET_KEY_ROOT = Set.of("format", "parties", "users", "steps");

    private static final Set<String> SET_KEY_PARTY = Set.of("unit", "hint");

    private static final Set<String> SET_KEY_USER =
            Set.of("unit", "id", "party", "actAs", "readAs");

    private static final Set<String> SET_KEY_STEP = Set.of("unit", "user", "actAs", "create",
            "exercise", "template", "choice", "args", "label", "created");

    private static final ObjectMapper MAPPER = new ObjectMapper();


    /**
     * @param strUnit the unit whose participant hosts it
     * @param strHint its hint, unique in the file
     */
    public record Party(String strUnit, String strHint) {
    }


    /**
     * @param strUnit the unit whose participant it is a user of
     * @param strId its id
     * @param strParty its primary party: a hint, or `unit/user`
     * @param lstActAs the parties it may act as
     * @param lstReadAs the parties it may read as
     */
    public record User(String strUnit, String strId, String strParty, List<String> lstActAs,
            List<String> lstReadAs) {

        public User {
            lstActAs = List.copyOf(lstActAs);
            lstReadAs = List.copyOf(lstReadAs);
        }
    }


    /**
     * @param nIndex its place in `steps`, from 0
     * @param strUnit the unit it is submitted through
     * @param strUser the user that submits it
     * @param lstActAs the parties it acts as; empty for the user's primary
     *        party
     * @param strCreate the template to create, or null for an exercise
     * @param strExercise the label of the contract to exercise on, or null
     *        for a create
     * @param strTemplate the template or interface of the choice, or null
     *        for the template the labelled contract was created as
     * @param strChoice the choice, or null for a create
     * @param nodeArgs the create's or the choice's arguments, as written
     * @param strLabel what the created contract is called, or null
     * @param mapCreated an exercise's labels to `Module:Entity` of what it
     *        creates
     */
    public record Step(int nIndex, String strUnit, String strUser, List<String> lstActAs,
            String strCreate, String strExercise, String strTemplate, String strChoice,
            JsonNode nodeArgs, String strLabel, Map<String, String> mapCreated) {

        public Step {
            lstActAs = List.copyOf(lstActAs);
            mapCreated = Collections.unmodifiableMap(new LinkedHashMap<>(mapCreated));
        }


        /** @return whether it creates rather than exercises */
        public boolean isCreate() {
            return strCreate != null;
        }
    }


    public SetupInit {
        lstParty = List.copyOf(lstParty);
        lstUser = List.copyOf(lstUser);
        lstStep = List.copyOf(lstStep);
    }


    /**
     * @param strJson an init file's text
     * @param setup the setup it is loaded into
     * @return what it states
     * @throws IllegalArgumentException when it is not format 1 or names
     *         what the setup or the file does not have; the message names the
     *         place
     */
    public static SetupInit parse(String strJson, SetupDescription setup) {
        JsonNode nodeRoot;
        try {
            nodeRoot = MAPPER.readTree(strJson == null ? "" : strJson);
        }
        catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("not JSON: " + ex.getOriginalMessage());
        }
        if (nodeRoot == null || !nodeRoot.isObject())
            throw new IllegalArgumentException("an init file is one JSON object");
        requireKeys(nodeRoot, SET_KEY_ROOT, "the file");
        if (nodeRoot.path("format").asInt(-1) != N_FORMAT || !nodeRoot.path("format").isInt())
            throw new IllegalArgumentException("format: " + N_FORMAT + " is the one read");

        Map<String, SetupDescription.Unit> mapUnit = new LinkedHashMap<>();
        for (SetupDescription.Unit unit : setup.lstUnit()) {
            mapUnit.put(unit.strName(), unit);
        }

        List<Party> lstParty = new ArrayList<>();
        Map<String, String> mapPartyUnit = new LinkedHashMap<>();
        int idxParty = 0;
        for (JsonNode nodeParty : array(nodeRoot, "parties", "the file")) {
            String strWhere = "parties[" + idxParty++ + "]";
            requireKeys(nodeParty, SET_KEY_PARTY, strWhere);
            SetupDescription.Unit unit = unit(mapUnit, nodeParty, strWhere);
            String strHint = name(nodeParty, "hint", strWhere);
            if (mapPartyUnit.containsKey(strHint))
                throw new IllegalArgumentException(strWhere + ": the hint " + strHint
                        + " is in the file twice");
            if (unit.lstUser().contains(strHint))
                throw new IllegalArgumentException(strWhere + ": " + strHint + " is the party"
                        + " of the description's user " + strHint + " on " + unit.strName()
                        + "; name it " + unit.strName() + CH_UNIT + strHint);
            mapPartyUnit.put(strHint, unit.strName());
            lstParty.add(new Party(unit.strName(), strHint));
        }

        List<User> lstUser = new ArrayList<>();
        Map<String, Set<String>> mapUserOfUnit = new LinkedHashMap<>();
        int idxUser = 0;
        for (JsonNode nodeUser : array(nodeRoot, "users", "the file")) {
            String strWhere = "users[" + idxUser++ + "]";
            requireKeys(nodeUser, SET_KEY_USER, strWhere);
            SetupDescription.Unit unit = unit(mapUnit, nodeUser, strWhere);
            String strId = name(nodeUser, "id", strWhere);
            Set<String> setTaken = mapUserOfUnit.computeIfAbsent(unit.strName(),
                    strKey -> new LinkedHashSet<>());
            if (!setTaken.add(strId))
                throw new IllegalArgumentException(strWhere + ": the user " + strId
                        + " is in the file twice on " + unit.strName());
            if (setUserMade(unit).contains(strId))
                throw new IllegalArgumentException(strWhere + ": " + strId + " is a user the"
                        + " description file makes on " + unit.strName());
            String strParty = text(nodeUser, "party", strWhere);
            requireOnUnit(strParty, unit.strName(), mapUnit, mapPartyUnit, strWhere + ".party");
            List<String> lstActAs = lstName(nodeUser, "actAs", strWhere);
            if (!nodeUser.has("actAs"))
                lstActAs = List.of(strParty);
            for (String strRef : lstActAs) {
                requireOnUnit(strRef, unit.strName(), mapUnit, mapPartyUnit,
                        strWhere + ".actAs");
            }
            List<String> lstReadAs = lstName(nodeUser, "readAs", strWhere);
            for (String strRef : lstReadAs) {
                requireOnUnit(strRef, unit.strName(), mapUnit, mapPartyUnit,
                        strWhere + ".readAs");
            }
            lstUser.add(new User(unit.strName(), strId, strParty, lstActAs, lstReadAs));
        }

        List<Step> lstStep = new ArrayList<>();
        Set<String> setLabel = new LinkedHashSet<>();
        int idxStep = 0;
        for (JsonNode nodeStep : array(nodeRoot, "steps", "the file")) {
            String strWhere = "steps[" + idxStep + "]";
            requireKeys(nodeStep, SET_KEY_STEP, strWhere);
            SetupDescription.Unit unit = unit(mapUnit, nodeStep, strWhere);
            String strUser = name(nodeStep, "user", strWhere);
            if (!mapUserOfUnit.getOrDefault(unit.strName(), Set.of()).contains(strUser)
                    && !setUserMade(unit).contains(strUser))
                throw new IllegalArgumentException(strWhere + ": " + strUser + " is no user"
                        + " of " + unit.strName() + ", neither the file's nor the"
                        + " description's");
            List<String> lstActAs = lstName(nodeStep, "actAs", strWhere);
            for (String strRef : lstActAs) {
                requireOnUnit(strRef, unit.strName(), mapUnit, mapPartyUnit,
                        strWhere + ".actAs");
            }
            boolean flagCreate = nodeStep.has("create");
            if (flagCreate == nodeStep.has("exercise"))
                throw new IllegalArgumentException(strWhere + ": either create or exercise");
            String strCreate = null;
            String strExercise = null;
            String strTemplate = null;
            String strChoice = null;
            String strLabel = null;
            Map<String, String> mapCreated = new LinkedHashMap<>();
            if (flagCreate) {
                strCreate = template(nodeStep, "create", strWhere);
                for (String strKey : List.of("template", "choice", "created")) {
                    if (nodeStep.has(strKey))
                        throw new IllegalArgumentException(strWhere + ": " + strKey
                                + " belongs to an exercise");
                }
                if (!nodeStep.path("args").isObject())
                    throw new IllegalArgumentException(strWhere + ": args, an object, is"
                            + " what a create is made with");
            }
            else {
                strExercise = text(nodeStep, "exercise", strWhere);
                if (!setLabel.contains(strExercise))
                    throw new IllegalArgumentException(strWhere + ": no earlier step makes the"
                            + " contract " + strExercise);
                if (nodeStep.has("template"))
                    strTemplate = template(nodeStep, "template", strWhere);
                strChoice = text(nodeStep, "choice", strWhere);
                if (nodeStep.has("label"))
                    throw new IllegalArgumentException(strWhere + ": an exercise names what"
                            + " it creates under created, not label");
                if (nodeStep.has("args") && !nodeStep.get("args").isObject())
                    throw new IllegalArgumentException(strWhere + ": args is an object");
            }
            JsonNode nodeArgs = nodeStep.has("args") ? nodeStep.get("args")
                    : MAPPER.createObjectNode();
            requireRefs(nodeArgs, mapUnit, mapPartyUnit, setLabel, strWhere + ".args");
            if (flagCreate && nodeStep.has("label")) {
                strLabel = name(nodeStep, "label", strWhere);
                addLabel(setLabel, strLabel, strWhere);
            }
            if (nodeStep.has("created")) {
                JsonNode nodeCreated = nodeStep.get("created");
                if (!nodeCreated.isObject())
                    throw new IllegalArgumentException(strWhere + ": created is an object of"
                            + " labels to Module:Entity");
                Iterator<Map.Entry<String, JsonNode>> iter = nodeCreated.fields();
                while (iter.hasNext()) {
                    Map.Entry<String, JsonNode> entry = iter.next();
                    if (!PAT_NAME.matcher(entry.getKey()).matches())
                        throw new IllegalArgumentException(strWhere + ".created: a label is"
                                + " letters, digits, _ and - only: " + entry.getKey());
                    String strEntity = entry.getValue().asText("");
                    if (!entry.getValue().isTextual() || strEntity.split(":", -1).length != 2
                            || strEntity.startsWith(":") || strEntity.endsWith(":"))
                        throw new IllegalArgumentException(strWhere + ".created."
                                + entry.getKey() + ": Module:Entity, not " + entry.getValue());
                    addLabel(setLabel, entry.getKey(), strWhere);
                    mapCreated.put(entry.getKey(), strEntity);
                }
            }
            lstStep.add(new Step(idxStep, unit.strName(), strUser, lstActAs, strCreate,
                    strExercise, strTemplate, strChoice, nodeArgs, strLabel, mapCreated));
            idxStep++;
        }
        return new SetupInit(lstParty, lstUser, lstStep);
    }


    /**
     * @param unit a unit of the description
     * @return the ledger users the description makes on it: its users and
     *         one per app server, named as the app
     */
    static Set<String> setUserMade(SetupDescription.Unit unit) {
        Set<String> setOut = new LinkedHashSet<>(unit.lstUser());
        for (SetupDescription.App app : unit.lstApp()) {
            if (app.strUser() != null)
                setOut.add(app.strName());
        }
        return setOut;
    }


    /**
     * @param strRef a party's name: a hint, or `unit/user`
     * @return the unit, for `unit/user`; null for a hint
     */
    static String strUnitOfRef(String strRef) {
        int idxSlash = strRef.indexOf(CH_UNIT);
        return idxSlash < 0 ? null : strRef.substring(0, idxSlash);
    }


    /**
     * @param strRef `unit/user`
     * @return the user
     */
    static String strUserOfRef(String strRef) {
        return strRef.substring(strRef.indexOf(CH_UNIT) + 1);
    }


    /**
     * @param strTemplateId a template id, `#name:Module:Entity` or
     *        `packageid:Module:Entity`
     * @return `Module:Entity`
     */
    static String strEntityOf(String strTemplateId) {
        int idxColon = strTemplateId.indexOf(':');
        return idxColon < 0 ? strTemplateId : strTemplateId.substring(idxColon + 1);
    }


    /**
     * THE ARGUMENTS AS SENT: every `@name` the party's id, every `#label` the
     * contract's id, a doubled `@@` or `##` the text with one of them.
     *
     * @param nodeArgs the arguments as written
     * @param mapParty a party's name to its id
     * @param mapContract a label to the contract's id
     * @return a copy with the ids in place
     * @throws IllegalArgumentException when a name or label has no id
     */
    public static JsonNode nodeResolved(JsonNode nodeArgs, Map<String, String> mapParty,
            Map<String, String> mapContract) {
        if (nodeArgs.isTextual())
            return JsonNodeFactory.instance.textNode(strResolved(nodeArgs.asText(), mapParty,
                    mapContract));
        if (nodeArgs.isArray()) {
            ArrayNode nodeOut = JsonNodeFactory.instance.arrayNode();
            for (JsonNode nodeItem : nodeArgs) {
                nodeOut.add(nodeResolved(nodeItem, mapParty, mapContract));
            }
            return nodeOut;
        }
        if (nodeArgs.isObject()) {
            ObjectNode nodeOut = JsonNodeFactory.instance.objectNode();
            Iterator<Map.Entry<String, JsonNode>> iter = nodeArgs.fields();
            while (iter.hasNext()) {
                Map.Entry<String, JsonNode> entry = iter.next();
                nodeOut.set(entry.getKey(), nodeResolved(entry.getValue(), mapParty,
                        mapContract));
            }
            return nodeOut;
        }
        return nodeArgs.deepCopy();
    }


    private static String strResolved(String strText, Map<String, String> mapParty,
            Map<String, String> mapContract) {
        if (strText.isEmpty())
            return strText;
        char chFirst = strText.charAt(0);
        if (chFirst != CH_PARTY && chFirst != CH_CONTRACT)
            return strText;
        if (strText.length() > 1 && strText.charAt(1) == chFirst)
            return strText.substring(1);
        String strName = strText.substring(1);
        String strId = chFirst == CH_PARTY ? mapParty.get(strName) : mapContract.get(strName);
        if (strId == null)
            throw new IllegalArgumentException("no id for " + strText);
        return strId;
    }


    /**
     * @param nodeArgs arguments as written
     * @param strWhere where they are, for a message
     */
    private static void requireRefs(JsonNode nodeArgs, Map<String, SetupDescription.Unit> mapUnit,
            Map<String, String> mapPartyUnit, Set<String> setLabel, String strWhere) {
        if (nodeArgs.isTextual()) {
            String strText = nodeArgs.asText();
            if (strText.isEmpty())
                return;
            char chFirst = strText.charAt(0);
            if (chFirst != CH_PARTY && chFirst != CH_CONTRACT)
                return;
            if (strText.length() > 1 && strText.charAt(1) == chFirst)
                return;
            String strName = strText.substring(1);
            if (chFirst == CH_CONTRACT) {
                if (!setLabel.contains(strName))
                    throw new IllegalArgumentException(strWhere + ": no earlier step makes the"
                            + " contract " + strName);
                return;
            }
            requireParty(strName, mapUnit, mapPartyUnit, strWhere);
            return;
        }
        if (nodeArgs.isArray()) {
            int idxItem = 0;
            for (JsonNode nodeItem : nodeArgs) {
                requireRefs(nodeItem, mapUnit, mapPartyUnit, setLabel,
                        strWhere + "[" + idxItem++ + "]");
            }
            return;
        }
        if (nodeArgs.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> iter = nodeArgs.fields();
            while (iter.hasNext()) {
                Map.Entry<String, JsonNode> entry = iter.next();
                requireRefs(entry.getValue(), mapUnit, mapPartyUnit, setLabel,
                        strWhere + "." + entry.getKey());
            }
        }
    }


    /**
     * @param strRef a party's name
     * @return the unit that hosts it
     */
    private static String requireParty(String strRef, Map<String, SetupDescription.Unit> mapUnit,
            Map<String, String> mapPartyUnit, String strWhere) {
        String strUnit = strUnitOfRef(strRef);
        if (strUnit == null) {
            String strUnitHint = mapPartyUnit.get(strRef);
            if (strUnitHint == null)
                throw new IllegalArgumentException(strWhere + ": no party " + strRef
                        + " in the file's parties");
            return strUnitHint;
        }
        SetupDescription.Unit unit = mapUnit.get(strUnit);
        if (unit == null)
            throw new IllegalArgumentException(strWhere + ": no unit " + strUnit
                    + " in the setup");
        String strUser = strUserOfRef(strRef);
        if (!unit.lstUser().contains(strUser))
            throw new IllegalArgumentException(strWhere + ": " + strUser + " is no user of "
                    + strUnit + " in the description file");
        return strUnit;
    }


    private static void requireOnUnit(String strRef, String strUnit,
            Map<String, SetupDescription.Unit> mapUnit, Map<String, String> mapPartyUnit,
            String strWhere) {
        String strUnitParty = requireParty(strRef, mapUnit, mapPartyUnit, strWhere);
        if (!strUnitParty.equals(strUnit))
            throw new IllegalArgumentException(strWhere + ": " + strRef + " is on "
                    + strUnitParty + ", not on " + strUnit);
    }


    private static void addLabel(Set<String> setLabel, String strLabel, String strWhere) {
        if (!setLabel.add(strLabel))
            throw new IllegalArgumentException(strWhere + ": the label " + strLabel
                    + " is made twice");
    }


    private static void requireKeys(JsonNode node, Set<String> setKey, String strWhere) {
        if (!node.isObject())
            throw new IllegalArgumentException(strWhere + ": an object");
        Iterator<String> iter = node.fieldNames();
        while (iter.hasNext()) {
            String strKey = iter.next();
            if (!setKey.contains(strKey))
                throw new IllegalArgumentException(strWhere + ": " + strKey
                        + " is not a key of format " + N_FORMAT);
        }
    }


    private static Iterable<JsonNode> array(JsonNode node, String strKey, String strWhere) {
        if (!node.has(strKey))
            return List.of();
        JsonNode nodeArray = node.get(strKey);
        if (!nodeArray.isArray())
            throw new IllegalArgumentException(strWhere + ": " + strKey + " is an array");
        return nodeArray;
    }


    private static SetupDescription.Unit unit(Map<String, SetupDescription.Unit> mapUnit,
            JsonNode node, String strWhere) {
        String strUnit = text(node, "unit", strWhere);
        SetupDescription.Unit unit = mapUnit.get(strUnit);
        if (unit == null)
            throw new IllegalArgumentException(strWhere + ": no unit " + strUnit
                    + " in the setup; it has " + String.join(", ", mapUnit.keySet()));
        return unit;
    }


    private static String text(JsonNode node, String strKey, String strWhere) {
        JsonNode nodeValue = node.get(strKey);
        if (nodeValue == null || !nodeValue.isTextual() || nodeValue.asText().isBlank())
            throw new IllegalArgumentException(strWhere + ": " + strKey + " is required, a"
                    + " string");
        return nodeValue.asText();
    }


    private static String name(JsonNode node, String strKey, String strWhere) {
        String strName = text(node, strKey, strWhere);
        if (!PAT_NAME.matcher(strName).matches())
            throw new IllegalArgumentException(strWhere + ": " + strKey + " is letters,"
                    + " digits, _ and - only: " + strName);
        return strName;
    }


    private static String template(JsonNode node, String strKey, String strWhere) {
        String strTemplate = text(node, strKey, strWhere);
        if (!PAT_TEMPLATE.matcher(strTemplate).matches())
            throw new IllegalArgumentException(strWhere + ": " + strKey
                    + " is #<package name>:<Module>:<Entity>, not " + strTemplate);
        return strTemplate;
    }


    private static List<String> lstName(JsonNode node, String strKey, String strWhere) {
        List<String> lstOut = new ArrayList<>();
        if (!node.has(strKey))
            return lstOut;
        JsonNode nodeArray = node.get(strKey);
        if (!nodeArray.isArray())
            throw new IllegalArgumentException(strWhere + ": " + strKey + " is an array of"
                    + " parties' names");
        for (JsonNode nodeItem : nodeArray) {
            if (!nodeItem.isTextual() || nodeItem.asText().isBlank())
                throw new IllegalArgumentException(strWhere + ": " + strKey + " holds"
                        + " parties' names, strings");
            lstOut.add(nodeItem.asText());
        }
        return lstOut;
    }
}
