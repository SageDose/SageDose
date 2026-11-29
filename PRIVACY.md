# Privacy Policy for SageDose

**Effective Date:** November 29, 2026

SageDose is designed as a **100% local-first, offline** medication tracking and reminder application. Your privacy is fundamental to how the app is engineered.

## 1. Data Collection & Sharing
- **We collect zero data.** SageDose does not collect, transmit, store, sell, or share any personal information, health records, medication logs, usage analytics, crash reports, or device identifiers.
- **No internet access:** SageDose does not request Android's `INTERNET` permission and cannot connect to external servers.
- **No third-party tracking SDKs:** SageDose contains zero advertising SDKs, zero analytics libraries, and zero proprietary cloud services.

## 2. Local On-Device Storage
- All medication schedules, intake logs, dosage adjustments, condition check-in tags, and app preferences are stored exclusively on your device in local app-private storage (Android Room SQLite database and Jetpack DataStore).
- **Android Cloud Auto Backup is disabled** (`android:allowBackup="false"` and explicit exclusion rules) so your health records are never automatically uploaded to cloud backup providers.

## 3. User-Initiated Exports & Backups
SageDose allows you to explicitly export your own data using Android's Storage Access Framework (SAF) or Android's Share Sheet:
- **Portable JSON Backups:** Saved directly to a location you choose on your device so you can transfer your history to a new phone.
- **Doctor Visit Reports (PDF / CSV):** Generated entirely on-device. Temporary files created for the Share Sheet are stored in app cache and automatically pruned after 24 hours.

Once you save or share an exported file with another app, email client, or storage provider, that file is governed by the privacy policy of the destination service you selected.

## 4. Permissions Used
- **Notifications (`POST_NOTIFICATIONS`):** Used solely to display local dose reminders, repeat nudges, and low-supply refill alerts.
- **Alarms & Reminders (`SCHEDULE_EXACT_ALARM`):** Used solely to trigger randomized medication reminders at their scheduled time even while the device is in Doze mode.
- **Run at Startup (`RECEIVE_BOOT_COMPLETED`):** Used solely to re-register pending local alarms after your device restarts.
- **Vibrate (`VIBRATE`):** Used solely for notification vibration feedback.

## 5. Data Deletion
Because all data is stored locally on your device, you can delete individual records inside the app or permanently erase all app data at any time by clearing SageDose's storage in Android Settings or uninstalling the application.

## 6. Medical Disclaimer
SageDose is a personal logging and reminder utility only. It is not a medical device and does not provide medical advice, diagnosis, or treatment. Always consult a qualified healthcare professional regarding your medications.

## 7. Changes & Contact
If this Privacy Policy is ever updated, the revised version will be published in the project repository alongside the updated effective date. Questions or privacy reports can be opened via the project's public issue tracker.
