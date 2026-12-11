# Feature Search

A Jetpack Compose Android POC for finding and opening app settings and demo banking features.

| Feature | What you can do | Deep link |
| --- | --- | --- |
| Settings | Open theme, text size, compact results and search examples | `featuresearch://feature/settings` |
| Dark theme | Switch between light and dark appearance | `featuresearch://feature/dark-theme` |
| Accounts | View the demo balance and open RIB or card controls | `featuresearch://feature/accounts` |
| Account number | View sample bank details, copy the IBAN, or share the RIB | `featuresearch://feature/accountNumber` |
| Block card | Confirm a demo card block or reverse it | `featuresearch://feature/block-card` |
| Bring my buddy | Copy or share a demo referral code | `featuresearch://feature/bring-my-buddy` |

The sample runs without a banking backend. App preferences and the demo card status persist across launches. The sample bank identifiers are invalid for payments.

## Run

Open the folder in Android Studio and run the `app` configuration, or run `.\gradlew.bat assembleDebug`. Use JDK 17+ and Android SDK 37. The app supports Android 8.0 and up.

- In **Keywords**, try `Accountnumber`, `IBAN`, `settings`, or `parrainage`. Jetpack AppSearch indexes each feature and its search aliases.
- In **Natural language**, try “Someone took my card” ML Kit uses Gemini Nano on compatible devices and falls back to AppSearch when the model is unavailable. Use **Download model** if prompted.
