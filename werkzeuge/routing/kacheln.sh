#!/usr/bin/env bash
# Routing-Kacheln für LiMap (f7bec9d9): Valhalla (MIT) über pyvalhalla, aus dem SH-Extrakt → daten/routing/sh-valhalla.tar
# (≈ 170 MB, 76 s auf dem MacBook Air). Aufs Gerät: adb push daten/routing/sh-valhalla.tar
#   /sdcard/Android/data/io.github.veritasx1.limap/files/karten/
set -euo pipefail
cd "$(dirname "$0")/../.."
[ -x werkzeuge/routing/.venv/bin/valhalla_build_tiles ] || { python3 -m venv werkzeuge/routing/.venv && werkzeuge/routing/.venv/bin/pip install -q pyvalhalla; }
export PATH=$PWD/werkzeuge/routing/.venv/bin:$PATH
mkdir -p daten/routing
c=daten/routing/valhalla.json; pbf=daten/schleswig-holstein-latest.osm.pbf
valhalla_build_config --mjolnir-tile-dir daten/routing/kacheln --mjolnir-tile-extract daten/routing/sh-valhalla.tar \
  --mjolnir-timezone daten/routing/zeitzonen.sqlite --mjolnir-admin daten/routing/verwaltung.sqlite --mjolnir-concurrency 2 > $c
valhalla_build_admins -c $c $pbf
valhalla_build_tiles -c $c $pbf
valhalla_build_extract -c $c -v
sha256sum daten/routing/sh-valhalla.tar
