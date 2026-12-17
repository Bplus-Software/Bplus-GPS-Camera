#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p .test-deps
base=https://dl.google.com/dl/android/maven2/androidx/test
fetch_aar(){
 local short=$1 remote=$2 expected=$3 file=".test-deps/$1.aar"
 if [[ ! -s "$file" ]]; then
  curl -fsSL --retry 2 "$base/$remote" -o "$file.part"
  printf '%s  %s\n' "$expected" "$file.part" | sha256sum -c -
  mv "$file.part" "$file"
 fi
 printf '%s  %s\n' "$expected" "$file" | sha256sum -c -
 unzip -p "$file" classes.jar > ".test-deps/$short.jar"
}
fetch_aar monitor monitor/1.7.2/monitor-1.7.2.aar 868cc120d10d024b886fa157e1e1eaee0e6a8e5d55e7f765ef41d8fc0fea775b
fetch_aar espresso espresso/espresso-idling-resource/3.6.1/espresso-idling-resource-3.6.1.aar bc63a8780f1c707724e389f530cb2e1a6847da97f6a8114604c002aba2fd86ca
exec mvn "${@}" test
