# PCU-Connect Android prototype

PCU-Connect is a self-contained Jetpack Compose prototype for a closed
university network, built from the PCU-Connect concept brief. This build adds
role-based accounts (Student, Faculty, Admin, Moderator), an Admin Portal,
and PCU branding on top of the original student-only demo.

## Open and run

1. Open this folder in the current stable version of Android Studio.
2. Let Gradle Sync finish. Use JDK 21 (Android Studio's bundled runtime is
   recommended). The project does not pin a JDK path, so Gradle uses the
   active `JAVA_HOME` or Android Studio's configured runtime.
3. Select an Android 8.0+ (API 26+) emulator or device, then press **Run**.
4. On the sign-in screen, enter an `@pcu.edu.ph` email and a password with at
   least six characters. The first sign-in creates a local demo account;
   subsequent sign-ins must use the same password. Choose a role to preview
   Student, Faculty, Admin, or Moderator screens.

## What's in this build

- **Role-based demo access.** Faculty/Admin/Moderator accounts get a fifth
  bottom-nav tab, **Admin Portal**, plus in-context controls elsewhere:
  a compose button on the Campus Feed, a request-review queue in the
  Student Services Hub, and pin/delete controls in PCU Chat & Teams.
  Roles are selected at sign-in for demo purposes rather than verified
  against a Registrar/HR system.
- **Branding.** The uploaded seal is used as the app icon, the sign-in
  mark, and on the Digital ID card. The campus photo (darkened for
  legibility) is the sign-in screen background.
- **Color scheme.** The Material3 theme is built on the blue actually
  extracted from the seal artwork (`#27419A` primary), not a stock
  Material blue - see `theme/Color.kt`.
- **All eight brief modules**: Campus Feed, PCU Chat & Teams, Academic
  Dashboard, Student Services Hub (with request tracking numbers and
  status updates), E-Profile & Digital ID (with a real scannable QR
  code via ZXing), and a Notifications Center.
- **Local SQLite database.** PCU demo accounts, salted password hashes,
  profile/program details, and Student Services requests persist between
  app launches. The onboarding program field includes a searchable catalog
  of Philippine degree programs and also accepts a department/custom entry.

## Prototype boundaries

Announcements, chats, schedules, feed interactions, and notifications are
still local sample/demo data held in memory; they do not sync across devices.
The SQLite database is private to this app installation and is not an
institutional identity provider. A production deployment still needs a
secured backend, PCU SSO, Registrar/HR integration, server-generated
rotating QR tokens (this build's QR encodes a static string), audit logging,
server-enforced authorization, and a campus-approved privacy/security review.
The application does not verify identity or grant physical access.
