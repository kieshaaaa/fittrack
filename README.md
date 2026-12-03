# FitTrack Workout Logger

FitTrack is a local JavaFX desktop app for recording strength-training workouts in kilograms. It stores exercises, reusable templates, and completed sessions in SQLite.

## Install on an Apple Silicon Mac

Download the Apple Silicon ZIP from [GitHub Releases](https://github.com/kieshaaaa/fittrack/releases/latest), unzip it, and drag **FitTrack** into **Applications**. The app includes Java 21 and JavaFX. Apple has not notarized this release, so macOS may show a first-launch warning. See [Apple’s first-launch instructions](https://support.apple.com/en-us/102445).

The installed app stores workouts in `~/Library/Application Support/FitTrack/fittrack.db`. To bring over history from a source checkout, quit FitTrack and copy your project’s `fittrack.db` into that folder. Back up any existing database there before replacing it.

## Run from source

Install a JDK (21 or newer) and Maven 3.9, then run these commands from the project directory.

```sh
mvn test
mvn javafx:run
```

On first launch the app creates `fittrack.db` in the working directory. Keep that file to retain your history between launches.

## Use the app

1. Open **Exercises** and add an exercise such as Bench press.
2. Open **Log Workout**, choose a date and exercise, and enter the weight and repetitions for each set. Use **Add exercise** and **Add set** to build the session, then save.
3. Open **History** to filter by date or exercise, inspect sets, or edit or delete a session.
4. Open **Templates** to save a reusable routine. Starting from a template fills in the exercise order, set counts, and repetitions for the new draft. Enter the weights you actually used before saving.
5. Open **Progress** to see daily volume, maximum recorded weight, and the repetition record at a selected weight. Dashboard and Progress display workout counts for Monday through Sunday.

Daily volume sums weight × repetitions across matching sets, including multiple sessions on the same date. The progress view compares the latest date with the previous recorded date for the selected exercise.

## Verification

The JUnit suite checks input validation, date and exercise filters, persistence across database reopen, session edits and deletion, transaction rollback, template independence, and progress calculations. Template entries support up to 1,000 planned sets per exercise.

The following screenshots come from a desktop run with two sample bench-press sessions.

| Screen | Action demonstrated |
| --- | --- |
| [Dashboard](screenshots/01-dashboard.png) | View the week’s date range, session count, and latest workout. |
| [Workout entry](screenshots/02-workout-entry.png) | Enter three sets of ten repetitions at 20 kg. |
| [Saved history](screenshots/03-saved-history.png) | Save a second workout and inspect its sets in History. |
| [Reopened session](screenshots/04-reopened-session.png) | Restart the app and select the first workout to verify its saved details. |
| [Volume and records](screenshots/05-progress.png) | Compare daily volumes of 600 kg and 675 kg and view the repetition record. |
| [Maximum-weight chart](screenshots/06-maximum-weight.png) | Compare the highest recorded weight on each date. |
