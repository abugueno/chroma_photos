# CHROMA privacy policy

Last updated: December 30, 2026

This is an English translation of the [policy in Spanish](PRIVACIDAD.md).

This policy applies to the Android app CHROMA (`dev.chroma.photos`), published by the owner of the [abugueno/chroma_photos](https://github.com/abugueno/chroma_photos) repository.

## Summary

CHROMA works on your device. It has no permission to access the internet and includes no accounts, ads or analytics. We don’t receive your photos, videos, projects or any other data.

## What data the app uses

- **Photos, videos and SVGs you choose, and fonts imported with earlier versions.** They are opened with Android’s pickers, without access to the rest of your gallery or files. CHROMA keeps a copy in its private storage so that the project keeps working.
- **Projects and posts.** Layouts, texts and settings are saved in the same private storage.
- **Faces.** The app looks for the position of faces so that it doesn’t cut them off when framing. It uses a Google ML Kit model that is included in the app and runs on the phone. It doesn’t identify people, and the app doesn’t save the positions it detects.

## What is shared

Nothing is shared automatically. Files leave the app only when you export images or videos or create a backup, and they go to the location for that action. ZIP backups can contain your photos and videos and are not encrypted.

ML Kit includes components that can send Google technical diagnostic information, such as the device model or performance. CHROMA removes the internet and network state permissions from the app, so the app cannot send that information itself. Google describes this data on its [ML Kit page](https://developers.google.com/ml-kit/android-data-disclosure).

The link to this policy opens in your browser, which does use the internet. Android’s pickers and the apps you choose to save or view files have their own policies.

## Security, retention and deletion

- Android protects the private storage from other apps. Android’s cloud backup is turned off for CHROMA. Some phones may include the app’s data when transferring it directly to a new phone.
- Drafts and posts moved to the trash can be recovered for 30 days, according to the device’s clock. You can delete them permanently sooner. After that period they are no longer available, and the app deletes the expired files at the next local cleanup, for example when CHROMA starts. Private copies of photos and videos are kept while another project or post, the trash or the editing session needs them.
- Uninstalling CHROMA, or clearing its data in Android settings, deletes everything it stores privately.
- Exported files and backups are your own files. You need to delete them separately.

## Changes

Changes are published on this page with a new date. The [history](https://github.com/abugueno/chroma_photos/commits/main/docs/PRIVACY.md) keeps earlier versions.

## Contact

You can send questions through [Issues](https://github.com/abugueno/chroma_photos/issues). They are public, so don’t include photos or personal data. On Google Play you can also find the developer’s contact email address.
