#!/usr/bin/env bash
# Build the release APK using a signing key stored in KeePassXC.
#
# KeePassXC entry layout:
#   Username:                        key alias (e.g. "selfie")
#   Password:                        keystore password
#   Custom attribute "keyPassword":  key password, only if different from Password
#   Attachment "release.jks":        the .jks/.keystore file itself
#
# Usage:
#   KEEPASS_DB=~/secrets/selfie.kdbx KEEPASS_ENTRY="Study/selfie-release" \
#       scripts/build-release.sh [gradle tasks...]     # default: assembleRelease
#
# Entry paths are relative to the database root group: the GUI shows
# "Root/Study/selfie-release", but keepassxc-cli expects "Study/selfie-release".
#
# If all RELEASE_* variables are already exported, KeePassXC is skipped.
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

gradle_args=("$@")
[[ ${#gradle_args[@]} -gt 0 ]] || gradle_args=(assembleRelease)

has_env_signing() {
    [[ -n "${RELEASE_STORE_FILE:-}" && -n "${RELEASE_STORE_PASSWORD:-}" &&
       -n "${RELEASE_KEY_ALIAS:-}" && -n "${RELEASE_KEY_PASSWORD:-}" ]]
}

if ! has_env_signing; then
    : "${KEEPASS_DB:?Set KEEPASS_DB to the path of your KeePassXC database}"
    KEEPASS_ENTRY="${KEEPASS_ENTRY:-Study/selfie-release}"
    KEEPASS_ATTACHMENT="${KEEPASS_ATTACHMENT:-selfie-release.jks}"

    if ! command -v keepassxc-cli >/dev/null 2>&1; then
        echo "keepassxc-cli not found; install KeePassXC or export RELEASE_* variables" >&2
        exit 1
    fi

    # Optional extras for databases that use a key file and/or a YubiKey.
    kp_opts=()
    [[ -n "${KEEPASS_KEY_FILE:-}" ]] && kp_opts+=(-k "$KEEPASS_KEY_FILE")
    [[ -n "${KEEPASS_YUBIKEY:-}" ]] && kp_opts+=(-y "$KEEPASS_YUBIKEY")
    kp() { printf '%s\n' "$kp_pass" | keepassxc-cli "$1" "${kp_opts[@]}" "${@:2}"; }

    # keepassxc-cli exits silently on bad credentials, so unlock the database
    # explicitly before trusting any "entry not found" result. This is the
    # database master password, not the password stored inside the entry.
    attempts=0
    while :; do
        # IFS= keeps leading/trailing whitespace if the password has any.
        IFS= read -rsp "KeePassXC database master password for ${KEEPASS_DB}: " kp_pass ||
            { echo; echo "Cancelled." >&2; exit 1; }
        echo
        # Some terminals/paste buffers append CR; it is almost never part of
        # a password and makes the unlock fail silently.
        kp_pass="${kp_pass%$'\r'}"

        if kp ls -q "$KEEPASS_DB" >/dev/null 2>&1; then
            break
        fi

        attempts=$((attempts + 1))
        if (( attempts >= 3 )); then
            echo "Could not unlock ${KEEPASS_DB} after ${attempts} attempts." >&2
            echo "Use the database master password (the one KeePassXC asks for when" >&2
            echo "opening the database), not the entry's Password field. If the database" >&2
            echo "also uses a key file or YubiKey, set KEEPASS_KEY_FILE or KEEPASS_YUBIKEY." >&2
            echo "Keepassxc-cli prints nothing for bad credentials, so typos look like" >&2
            echo "a lock failure." >&2
            exit 1
        fi
        echo "That did not unlock the database (attempt ${attempts}/3). Enter the" >&2
        echo "database master password, not the entry's password." >&2
    done

    if ! kp show -q "$KEEPASS_DB" "$KEEPASS_ENTRY" >/dev/null 2>&1; then
        echo "Database unlocked, but no entry at '${KEEPASS_ENTRY}'." >&2
        echo "Hint: keepassxc-cli paths are relative to the database root group. If the" >&2
        echo "GUI shows 'Root/Study/selfie-release', use 'Study/selfie-release'." >&2

        entry_title="${KEEPASS_ENTRY##*/}"
        entry_matches="$(kp search -q "$KEEPASS_DB" "$entry_title" 2>/dev/null | grep '^/' || true)"
        if [[ -n "$entry_matches" ]]; then
            echo "Entries in this database matching '${entry_title}':" >&2
            printf '%s\n' "$entry_matches" | sed 's/^/  /' >&2
            echo "Set KEEPASS_ENTRY to one of those paths (the leading '/' is optional)." >&2
        else
            echo "No entry title matched '${entry_title}'. If you just created or renamed" >&2
            echo "it in the KeePassXC GUI, save the database first (Ctrl+S), then retry." >&2
            echo "Stored groups/entries, escaped so invisible characters show up" >&2
            echo "(\\ooo = non-ASCII byte, trailing '\$' = end of line):" >&2
            kp ls -R -q "$KEEPASS_DB" 2>/dev/null | sed -n l | sed 's/^/  /' >&2
        fi
        exit 1
    fi

    RELEASE_STORE_PASSWORD="$(kp show -q -s -a Password "$KEEPASS_DB" "$KEEPASS_ENTRY")"
    RELEASE_KEY_ALIAS="$(kp show -q -s -a UserName "$KEEPASS_DB" "$KEEPASS_ENTRY")"
    RELEASE_KEY_PASSWORD="$(kp show -q -s -a keyPassword "$KEEPASS_DB" "$KEEPASS_ENTRY" 2>/dev/null || true)"
    RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-$RELEASE_STORE_PASSWORD}"

    if [[ -z "$RELEASE_STORE_PASSWORD" || -z "$RELEASE_KEY_ALIAS" ]]; then
        echo "Entry '${KEEPASS_ENTRY}' needs a Password and a Username (key alias)" >&2
        exit 1
    fi

    # Gradle needs a real file on disk; export it to a private temp dir and
    # remove it when the script exits (success or failure).
    tmp_dir="$(mktemp -d)"
    trap 'rm -rf -- "$tmp_dir"' EXIT
    RELEASE_STORE_FILE="$tmp_dir/release.jks"

    if ! kp attachment-export -q "$KEEPASS_DB" "$KEEPASS_ENTRY" \
        "$KEEPASS_ATTACHMENT" "$RELEASE_STORE_FILE"; then
        echo "Could not export attachment '${KEEPASS_ATTACHMENT}' from '${KEEPASS_ENTRY}'." >&2
        available="$(kp show -q --show-attachments "$KEEPASS_DB" "$KEEPASS_ENTRY" 2>/dev/null |
            sed -n '/^Attachments:/,$p' | tail -n +2 | sed 's/^ *//; s/ (.*$//' | paste -sd ', ' -)"
        if [[ -n "$available" ]]; then
            echo "Available attachments: $available" >&2
            echo "Set KEEPASS_ATTACHMENT to the right name, or rename the attachment." >&2
        else
            echo "This entry has no attachments. Attach the keystore file in KeePassXC" >&2
            echo "and name the attachment '${KEEPASS_ATTACHMENT}'." >&2
        fi
        exit 1
    fi
    chmod 600 "$RELEASE_STORE_FILE"
    unset kp_pass

    export RELEASE_STORE_FILE RELEASE_STORE_PASSWORD RELEASE_KEY_ALIAS RELEASE_KEY_PASSWORD
fi

if [[ -z "${JAVA_HOME:-}" && -x /opt/android-studio/jbr/bin/java ]]; then
    export JAVA_HOME=/opt/android-studio/jbr
fi

./gradlew "${gradle_args[@]}"
