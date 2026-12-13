#!/usr/bin/env bash
# Copyright (c) 2026 bentzn
# SPDX-License-Identifier: Apache-2.0
# Author Claude/bentzn
# Generated 2026-12-13T17:30:20Z
#
# The one-command check: the jar, its sources and javadoc jars, SpotBugs and
# the tests. It is the release gate of .github/workflows/deploy.yml.
#
# A GREEN MAVEN RUN DOES NOT PROVE THE TESTS RAN, so the surefire reports are
# counted, and a run that EXECUTED none fails. Skipped tests are counted
# apart.
#
# The reports are deleted first: surefire never removes the report of a
# renamed test class.
set -eu
cd "$(dirname "$0")"

rm -rf target/surefire-reports

mvn -B verify

dir=target/surefire-reports
if [ ! -d "$dir" ]; then
    echo "test: FAILED - no surefire reports, the tests did not run"
    exit 1
fi
cnt_total=$(grep -ho 'tests="[0-9]*"' "$dir"/TEST-*.xml | sed 's/[^0-9]//g' | awk '{s+=$1} END {print s+0}')
cnt_skip=$(grep -ho 'skipped="[0-9]*"' "$dir"/TEST-*.xml | sed 's/[^0-9]//g' | awk '{s+=$1} END {print s+0}')
cnt_run=$((cnt_total - cnt_skip))
echo "tests: $cnt_run executed, $cnt_skip skipped"
if [ "$cnt_run" -eq 0 ]; then
    echo "test: FAILED - no test executed"
    exit 1
fi
echo "test: OK"
