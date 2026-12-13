# Cuentas Casa (House Accounts)

Personal Android app to track household finances: expenses, income, recurring bills
(electricity, water, rent...) and a month-by-month balance forecast. All data is stored
locally on the device. UI languages: Spanish (default) and English. Currency: EUR only.

## Features
- Transactions (income / expense) with categories, notes and dates, browsed per month.
- Recurring rules (weekly → yearly) that generate transactions automatically.
- Dashboard: current balance, monthly totals, expenses by category.
- Forecast: projected balance at the end of the next 6 months
  (recurring items + average daily variable spending of the last 90 days).
- Export / import of all data as a JSON file (move to a new phone).
- Language switch (Settings).

## Tech stack
Kotlin, Jetpack Compose (Material 3), Room, kotlinx.serialization, Navigation Compose.
`minSdk 26` (Android 8.0), `targetSdk/compileSdk 34`. No dependency injection framework
(`CuentasCasaApp` owns the repository).

## Project layout (`app/src/main/java/com/cuentascasa/app`)
| Package | Content |
|---|---|
| `data` | Room entities, DAOs, database, `FinanceRepository` |
| `data.backup` | JSON backup format (`BackupCodec`) |
| `domain` | Pure logic: `Money`, `ForecastCalculator` |
| `ui` | `MainViewModel`, navigation (`AppRoot`) |
| `ui.screens` | Compose screens |

## Build & run
1. Open this folder in **Android Studio** (it bundles JDK 17, required by AGP 8.5) and let Gradle sync.
   Studio downloads Gradle 8.7 from `gradle/wrapper/gradle-wrapper.properties`.
   Optionally generate the wrapper scripts with `gradle wrapper`.
2. Run on a device/emulator, or `./gradlew assembleDebug`.
3. Unit tests: `./gradlew testDebugUnitTest`.

## Moving to a new phone
Settings → **Export data** → save the `.json` file → on the new phone Settings → **Import data**.
Importing replaces all existing data.

## Roadmap
Budgets per category, custom categories, multiple accounts, reminders (WorkManager), CSV export, charts.
