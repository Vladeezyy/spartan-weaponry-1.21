#!/bin/sh
# Overgeared compatibility check (port/OvergearedScene, max 10 min) on LOADER=neoforge|fabric: with -Pwith_overgeared
# the weapons must be forged on its anvil, without it everything is crafted as before. Screenshots in
# <loader>/run/screenshots/og_*.png. Extra gradle arguments are passed on (-Pwith_overgeared, -Pscene_lang=ru_ru).
. "$(dirname "$0")/common.sh"
LOG=build-og-$LOADER.log
rm -rf "$RUN/saves/sw_overgeared"* "$RUN"/screenshots/og_*.png "$LOG"
run_watched "$LOG" 600 ":$LOADER:runOvergeared" "$@"
grep -E '\[og\] (CHECK|DONE)' "$LOG" | sed -E 's/^.*\[og\] //'
ls "$RUN/screenshots/" 2>/dev/null | grep og_
echo "--- errors"
errors "$LOG"
