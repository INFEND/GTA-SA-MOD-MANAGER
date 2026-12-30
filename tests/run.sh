#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# The engine now shares AML routing, archive and routing classes.
gradle --no-daemon :app:testDebugUnitTest --tests com.infend.gtamodmanager.EngineSmokeTest --tests com.infend.gtamodmanager.Aml210Test
