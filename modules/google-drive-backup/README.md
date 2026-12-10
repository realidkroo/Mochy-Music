# Google Drive backup

Standalone Kotlin/JVM library for storing Mochy Music backup ZIPs in the Google Drive application's private `appDataFolder`. It streams uploads and downloads, lists backups across Drive result pages, and can permanently delete a backup by its Drive ID. Downloads are written to a temporary file and replace the destination only after the expected number of bytes arrives.

This project also builds on its own. The Mochy debug build uses it in Settings → Integrations → Backup on devices with Google Play services. The debug build uses its existing separate package name, so it can be installed alongside the standard Mochy app.

## Testing with Google Drive on Android

Enable the Google Drive API in your Google Cloud project. Create an **Android OAuth client** for the package and SHA-1 certificate of the test APK. Configure the OAuth consent screen and add the Google account that will test it if the app is still in testing. The Google authorization runs on the phone through Google Play services. The app requests access to its own Drive data and obtains access tokens as needed for backups and restores.

After installing the test APK, open Settings → Integrations → Backup, choose Google Drive, select your account and grant access. Run a manual backup with sample data, then verify that the new copy appears in the restore list. On a fresh installation, choose “I've used Mochy before” during setup to restore from the same account. Restoring applies the copy to the test app's own data.

## Using the library

The caller enables the Google Drive API in its Google Cloud project and handles Google authorization with the `GoogleDriveBackup.SCOPE` permission. Pass a function that returns a current access token for the selected account. The library requests a token at the start of each operation and keeps no credentials. Run its blocking calls on a background thread.

```kotlin
val drive = GoogleDriveBackup { currentGoogleDriveAccessToken() }
val saved = drive.upload(backupZip, "mochy-backup-phone-20261208-120000.zip")
val available = drive.list()
drive.download(saved, destinationZip)
```

The caller supplies the ZIP and owns its contents, scheduling, retention, and restoration. If the API rejects a request, `GoogleDriveBackupException.statusCode` lets the caller distinguish expired authorization from other service errors. Both uploads and downloads accept an optional progress callback. An interrupted upload can be retried by the caller from the beginning.

## Build and test

With JDK 21 available, use the repository's Gradle wrapper from the root.

```sh
./gradlew -p modules/google-drive-backup test jar
```

On Windows, use `gradlew.bat`. Tests use a local mock HTTP server and require no Google account.

See [the Drive application data guide](https://developers.google.com/workspace/drive/api/guides/appdata) for authorization and storage details.
