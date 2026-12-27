![DARET — Together, we go further](docs/daret-header.png)

# DARET · دارت

DARET is an Android demonstration app for the Moroccan *daret*, a rotating
savings circle. Members contribute an agreed amount each cycle, and the payout
rotates through the group in membership order.

The project uses Java, Android Views and SQLite. Its gold-and-black interface
features a custom logo and Moroccan Zellige artwork. The ten Activities cover
accounts, groups, invitations, contributions, payouts and profile settings.

## Interface gallery

![DARET interface gallery](docs/screenshots/interface-gallery.png)

These are rendered design previews using sample data. They illustrate the
interface and are not captures from an Android device. The native Android
layouts are the source of truth.

| Screen | Preview | Screen | Preview |
| --- | --- | --- | --- |
| Login | [01](docs/screenshots/01-login.png) | Register | [02](docs/screenshots/02-register.png) |
| Dashboard | [03](docs/screenshots/03-dashboard.png) | Groups | [04](docs/screenshots/04-groups.png) |
| Group details | [05](docs/screenshots/05-group-details.png) | Create group | [06](docs/screenshots/06-create-group.png) |
| Join group | [07](docs/screenshots/07-join-group.png) | Contributions | [08](docs/screenshots/08-contributions.png) |
| Payout rotation | [09](docs/screenshots/09-payouts.png) | Profile | [10](docs/screenshots/10-profile.png) |

## Features

- Register and sign in with a password, or opt into device biometric login.
- Create a savings circle with an amount, frequency, capacity and start date.
- Join a local group using its random invitation code, QR code or custom link.
- View members, record a contribution and inspect the payout rotation.
- Confirm a payout once all contributions for the cycle are recorded. Only the
  organizer can confirm payouts.
- Enable local reminders, send a test notification and open the phone dialer
  with the organizer’s shared number.
- Edit or delete a group as its organizer before other members join or
  contributions are recorded.

## Run locally

### Requirements

- Android Studio and JDK 17
- Android SDK 35
- Android 8.0 (API 26) or newer
- Internet access for the first Gradle sync

### Android Studio

1. Clone this repository and open the project root in Android Studio.
2. Allow Gradle to sync and install SDK components if prompted.
3. Select the `app` configuration and run it on a device or emulator.
4. On the login screen, tap **Ouvrir le compte démo** to create or open the
   sample account and its *Cercle Atlas* group.

The demo account is `demo@daret.local` with password `DaretDemo2027!`.
Use it for demonstrations only.

### Command line

On Windows

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

On macOS or Linux

```bash
bash ./gradlew :app:assembleDebug
bash ./gradlew :app:lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. GitHub Actions
also builds the debug app and runs lint on pushes and pull requests.

## Project structure

```text
app/src/main/
├── AndroidManifest.xml       Activities, permissions and invitation URI
├── java/ma/daret/app/
│   ├── *Activity.java       The ten screens and shared ScreenActivity
│   ├── DaretDatabase.java   SQLite schema, queries and data operations
│   ├── InviteQr.java        Invitation QR encoding
│   ├── QrScannerDialog.java  Camera2 and ML Kit QR scanning
│   ├── BiometricLogin.java  Android biometric prompt and Keystore
│   ├── Reminders.java       Local notification scheduling
│   └── Zellige*.java        Background and card rendering
└── res/                    Layouts, colors, icons and artwork
```

## Course demonstration

### TP1 · Graphical interfaces

Open the app and navigate from login to the dashboard, groups and profile.
Create and join forms use Android controls, dialogs and validation. The
Zellige background is shared across the Activities.

### TP2 · SQLite database

`DaretDatabase` extends `SQLiteOpenHelper`. It creates `daret.db`, uses
`ContentValues` for writes and parameterized queries and `Cursor` for reads.
Amounts are stored as integer centimes. Passwords are salted and hashed with
PBKDF2.

| Table | Purpose |
| --- | --- |
| `users` | Local accounts and password hashes |
| `savings_groups` | Group rules, organizer and invitation code |
| `members` | Membership and payout order |
| `contributions` | Recorded contributions per member and cycle |
| `payouts` | Confirmed payouts per cycle |

For a live demonstration, run the debug app on a connected device and open
**View → Tool Windows → App Inspection → Database Inspector**. Select the
DARET process and open `daret.db`. Create a group in the app and show the new
row in `savings_groups`. Inspect the other tables to explain the relationships.
Avoid showing password hashes or personal data to the audience.

To demonstrate the cycle flow, open *Cercle Atlas*, record the demo user’s
pending contribution, then confirm the payout when all contributions are
recorded.

### TP3 · Phone resources

| Feature | How to demonstrate |
| --- | --- |
| QR and camera | Create a group, tap **Afficher le QR code**, and display the QR on another screen. Sign out, register a second account on the same installation, then use **Rejoindre un groupe → Scanner le QR code**. Grant camera access and confirm the join. |
| Biometrics | Sign in with a password. In **Profil**, enable biometric login and complete the Android prompt. Sign out and tap **Utiliser mon empreinte**. A suitable enrolled biometric and Android 9+ are required. |
| Notifications | In **Profil**, enable reminders and grant notification permission when prompted. Tap **Tester une notification** for an immediate test. Daily reminders use an inexact Android alarm. |
| Phone | Add the organizer’s number in **Profil**. From group details, tap **Appeler l’organisateur** to open the dialer. The user confirms the call. |

## Scope and limitations

- Data lives in SQLite on each installation. A code or QR can join a group only
  when that group exists on the same installation.
- Invitation links use the `daret://join?code=...` scheme. Cross-device groups
  require a shared backend, and reliable web links require an HTTPS app-link
  domain.
- Contributions and payouts are local confirmations of actions performed
  outside DARET. The app does not transfer money.
- Camera, biometric and notification behavior depends on device hardware,
  permissions and Android settings. The QR scanner uses Camera2 and bundled
  ML Kit barcode decoding.

## Project team

- Chouaib Saissi Hassani
- Ghali Berrada
- Mohammed Aaouad
