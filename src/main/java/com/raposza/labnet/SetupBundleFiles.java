// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a server bundle packs of a setup whose description file names a DAR,
 * a jar or a web root by a path - ticket labnet-27, for a user who has no
 * Maven repository.
 *
 * EACH FILE GETS A DIRECTORY OF ITS OWN, `files/N/NAME` beside the packed
 * description, N counted in file order: two files of one name are both
 * there, and a path that leaves the description's directory needs no place
 * outside the bundle. A file named twice is packed once.
 *
 * THE FORMAT DOES NOT CHANGE: the packed description is the same file with
 * those paths in place of this machine's, each still relative to it. A
 * coordinate stays a coordinate. A description without a path is packed as
 * it is, byte for byte - {@link #lstEntry} is empty then.
 *
 * Author Claude/bentzn
 * Generated 2026-12-23T14:43:13Z
 */
final class SetupBundleFiles {

    /** Beside the packed description. */
    static final String STR_DIR = "files";

    /**
     * @param strPath its path from the packed description, with `/`
     * @param pathFrom the file or the directory on this machine
     * @param flagDir whether it is a web root, a directory
     */
    record Entry(String strPath, Path pathFrom, boolean flagDir) {
    }


    private final Path fileSetup;
    private final Map<Path, Entry> mapEntry = new LinkedHashMap<>();
    private final List<String> lstMissing = new ArrayList<>();
    private String strJson = "";


    private SetupBundleFiles(Path fileSetup) {
        this.fileSetup = fileSetup;
    }


    /**
     * @param setup a setup, as its file states it
     * @return what to pack of it
     * @throws IOException when the description file cannot be read
     * @throws IllegalArgumentException when a path names no file, or a web
     *         root no directory; the message names each
     */
    static SetupBundleFiles of(SetupDescription setup) throws IOException {
        SetupBundleFiles files = new SetupBundleFiles(setup.file());
        ObjectMapper mapper = new ObjectMapper();
        JsonNode nodeRoot;
        try (InputStream in = Files.newInputStream(setup.file())) {
            nodeRoot = mapper.readTree(in);
        }
        // WHAT IS THERE HAS BEEN CHECKED by `SetupDescription`.
        for (JsonNode nodeUnit : nodeRoot.path("units")) {
            String strUnit = nodeUnit.path("name").asText();
            if (nodeUnit.path("dars") instanceof ArrayNode nodeDars) {
                for (int idxDar = 0; idxDar < nodeDars.size(); idxDar++) {
                    nodeDars.set(idxDar, TextNode.valueOf(files.strPacked(
                            nodeDars.get(idxDar).asText(), strUnit + ": the DAR", false)));
                }
            }
            for (JsonNode nodeApp : nodeUnit.path("apps")) {
                files.rewrite(nodeApp, "jar", nodeApp.path("name").asText() + ": the jar",
                        false);
            }
            files.rewrite(nodeUnit.path("web"), "root", strUnit + ": the web root", true);
        }
        for (JsonNode nodeApp : nodeRoot.path("standalone")) {
            files.rewrite(nodeApp, "jar", nodeApp.path("name").asText() + ": the jar", false);
        }
        if (!files.lstMissing.isEmpty())
            throw new IllegalArgumentException("not on this machine, so the setup is not"
                    + " packed:" + System.lineSeparator() + "  "
                    + String.join(System.lineSeparator() + "  ", files.lstMissing));
        files.strJson = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(nodeRoot)
                + "\n";
        return files;
    }


    /**
     * @return what to pack beside the description, in file order; empty when
     *         it names no path
     */
    List<Entry> lstEntry() {
        return List.copyOf(mapEntry.values());
    }


    /**
     * @return the description file with the packed paths
     */
    String strJson() {
        return strJson;
    }


    private void rewrite(JsonNode node, String strKey, String strWhat, boolean flagDir) {
        if (node instanceof ObjectNode nodeObject && node.path(strKey).isTextual())
            nodeObject.put(strKey, strPacked(node.path(strKey).asText(), strWhat, flagDir));
    }


    /**
     * @param strValue a path or a coordinate, as the file states it
     * @param strWhat what it is and whose, for a refusal
     * @param flagDir whether it is a directory
     * @return what the packed file states in its place
     */
    private String strPacked(String strValue, String strWhat, boolean flagDir) {
        if (SetupArtifacts.isCoordinate(strValue))
            return strValue;
        Path pathFrom = fileSetup.resolveSibling(strValue).normalize();
        if (flagDir ? !Files.isDirectory(pathFrom) : !Files.isRegularFile(pathFrom)) {
            lstMissing.add(strWhat + " " + strValue + ", no " + (flagDir ? "directory" : "file")
                    + " at " + pathFrom);
            return strValue;
        }
        Entry entry = mapEntry.get(pathFrom);
        if (entry == null) {
            entry = new Entry(STR_DIR + "/" + (mapEntry.size() + 1) + "/"
                    + SetupBundle.strFileName(pathFrom), pathFrom, flagDir);
            mapEntry.put(pathFrom, entry);
        }
        return entry.strPath();
    }
}
