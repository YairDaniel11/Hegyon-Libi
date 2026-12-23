#!/usr/bin/env bash
# For GitHub Actions: writes the app's signing key from the secrets to a file outside the repository, and checks it.
# Gives the step output "file", empty when there is no key. Prints the certificate's fingerprint, never the key.
set -u
if [ -z "${SIGNING_KEYSTORE:-}" ] && [ -z "${SIGNING_PASSWORD:-}" ]; then
  echo "::warning title=אין מפתח חתימה::ה-APK הזה נחתם במפתח ניסיון. הוא לבדיקה בלבד ולא מותקן מעל האפליקציה. להוספת המפתח: הסודות SIGNING_KEYSTORE ו-SIGNING_PASSWORD בהגדרות המאגר."
  echo "file=" >> "$GITHUB_OUTPUT"; exit 0
fi
bad() { echo "::error title=מפתח החתימה לא תקין::$1"; rm -f "$FILE"; exit 1; }
FILE="$RUNNER_TEMP/app.keystore"; umask 077
[ -n "${SIGNING_KEYSTORE:-}" ] || bad "הסוד SIGNING_KEYSTORE חסר. יש רק סיסמה."
[ -n "${SIGNING_PASSWORD:-}" ] || bad "הסוד SIGNING_PASSWORD חסר. יש רק קובץ מפתח."
printf %s "$SIGNING_KEYSTORE" | tr -d ' \r\n\t' | base64 -d > "$FILE" 2>/dev/null && [ -s "$FILE" ] || bad "הסוד SIGNING_KEYSTORE לא הועתק בשלמותו. צריך להעתיק שוב את כל הטקסט."
OUT=$(LC_ALL=C keytool -J-Duser.language=en -list -v -keystore "$FILE" -storetype PKCS12 -storepass:env SIGNING_PASSWORD 2>&1) || {
  case "$OUT" in *"password was incorrect"*) bad "הסיסמה ב-SIGNING_PASSWORD לא פותחת את המפתח שב-SIGNING_KEYSTORE.";; *) bad "הקובץ שב-SIGNING_KEYSTORE אינו קובץ מפתח תקין.";; esac; }
grep -qi "^Alias name: hegyonlibi" <<< "$OUT" || bad "בקובץ המפתח אין מפתח בשם hegyonlibi."
echo "המפתח תקין. טביעת האצבע שלו:"; grep -m1 "SHA256:" <<< "$OUT"
echo "file=$FILE" >> "$GITHUB_OUTPUT"
