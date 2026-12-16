#!/usr/bin/env bash
# Copyright (c) 2026 bentzn
# SPDX-License-Identifier: Apache-2.0
#
# Author Claude/bentzn
# Generated 2026-12-16T14:05:55Z, the install's settings file 2026-12-16T14:23:52Z
#
# Starts the setup of this LabNet server bundle, and stays in the foreground
# until Ctrl-C or SIGTERM. Everything it reads and writes is in the directory
# this script's bin/ is in: nothing is installed, and no root is needed.
#
#   bin/start.sh [--fresh] [--once]
#
# WHAT IS THIS INSTALL'S OWN is in labnet.properties, beside bin/: the web
# domain, the address the pages listen on, and the ports. When it is not
# there it is written with the defaults at the start, and the start says
# where. No bundle carries that file, so the same bundle is unpacked several
# times for different purposes, and a newer bundle unpacked over this
# directory leaves it. Two installs with different ports run on one machine
# at the same time.
#
# The setup's secrets are this install's too: SECRETS.txt says where.
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=/dev/null
. "$DIR/bin/bundle.env"

if [ -x "$DIR/java/bin/java" ]; then
    export JAVA_HOME="$DIR/java"
    export PATH="$DIR/java/bin:$PATH"
fi
if ! command -v java > /dev/null 2>&1; then
    echo "no Java: this bundle carries none and none is on the PATH; Java 21 is required" >&2
    exit 2
fi

# THE RAPOSZA HOME, THE SPLICE BUNDLES AND SCRIBE ARE IN THIS DIRECTORY. The
# file is LabNet's own and is written at every start, so the directory can be
# moved; it is not the install's settings file.
mkdir -p "$DIR/run"
SETTINGS="$DIR/run/raposza-settings.properties"
{
    echo "dir.home=$DIR/home"
    echo "dir.splice=$DIR/splice"
    echo "dir.dpm=$DIR/dpm"
    if [ -n "$SCRIBE_JAR" ]; then
        echo "file.pqs=$DIR/scribe/$SCRIBE_JAR"
    fi
} > "$SETTINGS"
export RAPOSZA_CANTON_IMAGE="$DIR/canton-image"

ARGS=("$DIR/setups/$SETUP.labnet.json" "$DIR/run/setup-$SETUP"
    --install "$DIR/labnet.properties")
if [ -n "$OIDC_JAR" ]; then
    ARGS+=(--oidc-jar "$DIR/oidc/$OIDC_JAR")
fi

cd "$DIR"
exec java "-Draposza.settings=$SETTINGS" -cp "$DIR/lib/*" \
    com.raposza.labnet.SetupRunner "${ARGS[@]}" "$@"
