#!/usr/bin/env bash
# Pinned Rust toolchain + wasm-pack for the browser workspace.
#
# Nothing here picks a version on its own: the toolchain, the wasm-pack
# release and the tarball checksum are fixed below, so the generated
# elite_memo_web_bg.wasm is the same on a laptop, in CI and on F-Droid.
#
#   scripts/wasm-toolchain.sh              print the wasm-pack path
#   scripts/wasm-toolchain.sh build RUST OUT   build the workspace
set -euo pipefail

RUST_TOOLCHAIN="${RUST_TOOLCHAIN:-1.100.1}"
WASM_PACK_VERSION="${WASM_PACK_VERSION:-0.15.2}"

# The prebuilt wasm-pack is per architecture, so pick the pair that matches this
# machine instead of assuming x86_64. Each checksum is the published tarball's.
if [ -z "${WASM_PACK_TARGET:-}" ]; then
    case "$(uname -m)" in
        x86_64 | amd64)
            WASM_PACK_TARGET="x86_64-unknown-linux-musl"
            WASM_PACK_SHA256="2de6f571dc0dcaa5e141930310b2ac63be16d93712f74897c110399a16203adf"
            ;;
        aarch64 | arm64)
            WASM_PACK_TARGET="aarch64-unknown-linux-musl"
            WASM_PACK_SHA256="67add01f837e0f1596606dd03aa7ff923dbc66abc2504ae2b480c31d6702307a"
            ;;
        *)
            printf 'unsupported architecture: %s (supported: x86_64, aarch64)\n' "$(uname -m)" >&2
            exit 1
            ;;
    esac
fi
WASM_PACK_SHA256="${WASM_PACK_SHA256:?checksum missing for $WASM_PACK_TARGET}"

cache_root="${XDG_CACHE_HOME:-$HOME/.cache}/elitememo"
tool_dir="$cache_root/wasm-pack-$WASM_PACK_VERSION-$WASM_PACK_TARGET"
bin="$tool_dir/wasm-pack"
tarball="wasm-pack-v$WASM_PACK_VERSION-$WASM_PACK_TARGET.tar.gz"

log() { printf '%s\n' "$*" >&2; }

ensure_rustup() {
    if ! command -v rustup >/dev/null 2>&1; then
        log "rustup not found: install Rust from https://rustup.rs first"
        exit 1
    fi
    rustup toolchain install "$RUST_TOOLCHAIN" --profile minimal \
        --target wasm32-unknown-unknown >/dev/null 2>&1 || true
    rustup target add wasm32-unknown-unknown --toolchain "$RUST_TOOLCHAIN" \
        >/dev/null 2>&1 || true
}

ensure_wasm_pack() {
    if [ -x "$bin" ] && "$bin" --version >/dev/null 2>&1; then
        return 0
    fi
    mkdir -p "$tool_dir"
    tmp="$(mktemp -d)"
    trap 'rm -rf "$tmp"' EXIT
    url="https://github.com/rustwasm/wasm-pack/releases/download/v$WASM_PACK_VERSION/$tarball"
    log "wasm-pack $WASM_PACK_VERSION not cached, downloading from $url"
    curl -fsSL -o "$tmp/$tarball" "$url"
    printf '%s  %s\n' "$WASM_PACK_SHA256" "$tmp/$tarball" | sha256sum -c - >/dev/null
    tar -xzf "$tmp/$tarball" -C "$tmp"
    install -m 0755 "$tmp/wasm-pack-v$WASM_PACK_VERSION-$WASM_PACK_TARGET/wasm-pack" "$bin"
    log "verified sha256 and installed $bin"
}

ensure_rustup
ensure_wasm_pack

if [ "${1:-}" = "build" ]; then
    rust_dir="$2"
    out_dir="$3"
    export RUSTUP_TOOLCHAIN="$RUST_TOOLCHAIN"
    cd "$rust_dir"
    exec "$bin" build --release --target web --out-dir "$out_dir"
fi

printf '%s\n' "$bin"
