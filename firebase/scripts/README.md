# Trusted Admin and Maintenance Staff Provisioning

Public registration creates student accounts only. Realtime Database rules prevent clients from creating privileged profiles or changing protected `role` and `isActive` fields.

## Production account provisioning

1. In Firebase Console **Authentication > Users**, create an Email/Password account for the administrator or staff member and record the generated UID.
2. Through a trusted operator process, create `users/{uid}` in Realtime Database with the UID, `name`, `email`, `role` (`admin` or `staff`), `isActive: true`, and timestamps. Add the relevant department/profile fields.
3. Never embed an Admin SDK service-account key in Android or web clients, commit it, or use custom claims as a substitute for the RTDB profile rules.

Do not store account passwords in Realtime Database or source control. The user must sign in through Firebase Authentication.

## Local emulator tests

The rules test suite seeds demo users directly into the Realtime Database emulator and uses local auth-variable overrides. No real credentials or production project are used.
