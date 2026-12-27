# DARET — Android Java / SQLite

DARET is a Moroccan rotating savings demonstration app with 10 Android Activities.
It includes a gold Zellige interface, local accounts and groups, QR invitations,
biometric login, reminders and a phone dialer.

## Getting started

1. Install Android Studio with JDK 17 and Android SDK 35.
2. Open the project folder and sync Gradle. The first sync needs internet access.
3. Run the `app` configuration on an Android 8.0+ device or emulator.

To build from a terminal, use `gradlew.bat :app:assembleDebug` on Windows or
`bash ./gradlew :app:assembleDebug` on macOS/Linux. Run
`bash ./gradlew :app:lintDebug` for Android lint.

[Design preview](design-previews/zellige-preview.png) shows the visual concept.
It is a mockup; the Android layout is the source of truth.

## TP2 · Connexion avec la base de données

The app stores data locally in `daret.db` through `DaretDatabase` (a `SQLiteOpenHelper`).
Amounts are stored as integer centimes. Passwords are salted and hashed with PBKDF2.
The database contains `users`, `savings_groups`, `members`, `contributions` and `payouts`.

### Course techniques

- `SQLiteOpenHelper` and `SQLiteDatabase` manage the database.
- `ContentValues` is used for inserts and updates.
- Parameterized queries and `Cursor` read records.
- Group cards use cursor data. `SimpleCursorAdapter` displays members, contributions and payouts in `ListView`.
- `ArrayAdapter` supplies frequency and cycle selectors.
- `AlertDialog`, `DatePickerDialog` and `PopupMenu` support confirmations and group options.
- Group creation, editing and deletion demonstrate CRUD. Editing and deletion are restricted to the organizer before other members join or contributions are recorded.

### Run the demonstration

1. Open this folder in Android Studio, sync Gradle and run `app` on an emulator or device.
2. Tap **Ouvrir le compte démo** on the login screen. This creates the sample accounts and Cercle Atlas on first use.
3. Open the group and inspect contributions and payout rotation.
4. Record the demo user's contribution for cycle 2, then confirm the payout for that cycle.
5. Create another group, edit it using **Options du groupe**, and delete it before anyone joins.
6. In Android Studio, use **View → Tool Windows → App Inspection → Database Inspector** to inspect `daret.db` on a running debuggable device.

The demo login is `demo@daret.local` with password `DaretDemo2027!`. Demo data is intended for the presentation.

### Invitation test

Create a group, use **Inviter par lien** to share its random code, then sign out and register a second account on the same installation. Use **Rejoindre un groupe** to enter the code or paste the link. The app also accepts the `daret://join?code=...` URI.

SQLite is local to each installation. Joining a group across separate phones requires a shared backend and an HTTPS app-link domain for reliable messaging-app links. The current link uses a custom Android URI for demonstration.

## TP3 · Ressources du téléphone

- **QR** — Open a group and tap **Afficher le QR code**. On another account on the same installation, open **Rejoindre un groupe → Scanner le QR code** and grant camera access. The scanner uses Camera2 and bundled ML Kit barcode decoding. The QR contains the random invitation code.
- **Biometrics** — Sign in with a password, open **Profil → Activer la connexion biométrique**, and authenticate using an enrolled strong biometric. Sign out and use **Utiliser mon empreinte** on the login screen. An Android Keystore key protects the account token. Android chooses the supported strong biometric modality. Password login remains available. Biometric login requires Android 9 or newer and suitable enrolled hardware.
- **Notifications** — In **Profil**, enable reminders and grant notification permission when prompted. **Tester une notification** shows an immediate test. The app checks for pending contributions and payout turns daily using an inexact alarm. Timing depends on Android power management. Payout confirmation also produces a local notification when reminders are enabled.
- **Telephone** — **Appeler l’organisateur** opens the dialer with the organizer’s shared profile number. The user confirms the call. No call permission is requested.

### TP3 demonstration

1. Enable biometrics in the device settings and sign in using a password.
2. Enable biometric login in the profile, sign out, and sign in with the biometric prompt.
3. Enable reminders and tap **Tester une notification**.
4. Create a group and display its QR code. Scan it from the join screen using a second account on the same installation. The QR must be visible to the camera, for example on another screen.
5. Add an organizer phone number to the profile to demonstrate the dialer.

### Scope

Contributions and payouts are local confirmations of actions performed outside DARET. No money is transferred.
QR scanning, biometrics and notifications operate on the device. Cross-device group membership and remote notifications require a shared backend. The app uses a bundled ML Kit dependency for QR decoding, so Android Studio needs access to Google Maven on the first Gradle sync.
