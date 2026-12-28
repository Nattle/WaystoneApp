#!/bin/sh
set -eu

case "$#:${1-}" in
    0:) selector='*LocalPacksCorpusTest' ;;
    1:--packs) selector='*LocalPacksCorpusTest.pack*' ;;
    1:--worlds) selector='*LocalPacksCorpusTest.world*' ;;
    *) echo "Usage: $0 [--packs|--worlds]" >&2; exit 2 ;;
esac

cd "$(dirname "$0")"
exec ./gradlew :shared:jvmTest --tests "$selector" --rerun --no-configuration-cache -PshowPackCorpusProgress=true
