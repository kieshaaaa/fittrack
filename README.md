# FitTrack

FitTrack is a JavaFX desktop app for logging strength-training workouts and tracking progress. It stores workout data locally in SQLite and works offline.

**Java 21 · JavaFX · SQLite/JDBC · Maven · JUnit 5**

[**Download for Apple Silicon Macs**](https://github.com/kieshaaaa/fittrack/releases/latest) · [Run from source](#run-from-source) · [Architecture](#architecture)

![FitTrack Progress showing bench-press volume and the repetition record](screenshots/05-progress.png)

## Features

- Log dated workouts with exercises, weights, and repetitions for each set.
- Start a workout from a reusable routine, then adjust the sets and weights before saving.
- Filter workout history by date or exercise, inspect individual sets, and edit or delete sessions.
- Track daily training volume, maximum weight, repetition records by weight, and weekly workout counts.

[Dashboard](screenshots/01-dashboard.png) · [Workout editor](screenshots/02-workout-entry.png) · [History](screenshots/03-saved-history.png) · [Maximum-weight chart](screenshots/06-maximum-weight.png)

## Install on an Apple Silicon Mac

Download the ZIP from [GitHub Releases](https://github.com/kieshaaaa/fittrack/releases/latest), unzip it, and move **FitTrack.app** into **Applications**. The release bundles Java 21 and JavaFX. It is not Apple-notarized, so macOS may display a first-launch warning. [Apple’s guidance](https://support.apple.com/en-us/102445)

The installed app stores workouts in `~/Library/Application Support/FitTrack/fittrack.db`. To move history from a source checkout, close the app, back up any existing database in that folder, and copy the checkout’s `fittrack.db` there.

## Run from source

With JDK 21 and Maven 3.9 or later installed, run:

```sh
git clone https://github.com/kieshaaaa/fittrack.git
cd fittrack
mvn javafx:run
```

The source launch uses a SQLite database in the working directory. To try a workout, add an exercise under **Exercises**, then use **Log Workout** to enter and save its sets. Check **History** for the saved session and **Progress** for the exercise totals.

## Architecture

```text
JavaFX / FXML → Controllers → Services → JDBC repositories → SQLite
```

- [Controllers and editors](src/main/java/com/fittrack/controller) convert form input into model records and display history and charts.
- [Services](src/main/java/com/fittrack/service) validate workout data, build drafts from templates, and calculate progress. For example, three sets of ten at 20 kg produce 600 kg of daily training volume.
- [Repositories](src/main/java/com/fittrack/repository) use prepared statements and reconstruct ordered sessions from query results. Each workout save groups the session, exercises, and sets in one transaction. A failed edit rolls back to the previous saved version.
- The [SQLite schema](src/main/resources/com/fittrack/schema.sql) uses foreign keys and constraints to preserve relationships and ordering. Completed sessions are stored independently of reusable templates.

## Tests

Run `mvn test`. The [five JUnit tests](src/test/java/com/fittrack/FitTrackTest.java) use temporary SQLite databases and verify validation, persistence after reopening, filtering and editing, rollback, template independence, and progress calculations.
