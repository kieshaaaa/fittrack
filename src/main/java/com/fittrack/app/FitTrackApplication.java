package com.fittrack.app;

import com.fittrack.controller.MainController;
import com.fittrack.repository.*;
import com.fittrack.service.*;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class FitTrackApplication extends Application {
    @Override
    public void start(Stage stage) {
        try {
            var database = new DatabaseManager(databasePath());
            database.initialize();
            var loader = new FXMLLoader(getClass().getResource("/com/fittrack/main.fxml"));
            stage.setScene(new Scene(loader.load()));
            MainController controller = loader.getController();
            controller.configure(new WorkoutService(new JdbcWorkoutRepository(database)),
                    new TemplateService(new CatalogueRepository(database)), new ProgressService());
            stage.setTitle("FitTrack Workout Logger");
            stage.setMinWidth(920);
            stage.setMinHeight(610);
            stage.setOnCloseRequest(event -> {
                if (!controller.canLeave()) event.consume();
            });
            stage.show();
        } catch (Exception failure) {
            Logger.getLogger(getClass().getName()).log(Level.SEVERE, "FitTrack startup failed", failure);
            new Alert(Alert.AlertType.ERROR, "FitTrack could not open. Check that the database directory is writable.")
                    .showAndWait();
        }
    }

    private static Path databasePath() throws IOException {
        String override = System.getProperty("fittrack.db");
        if (override != null) {
            return Path.of(override);
        }
        if (Boolean.getBoolean("fittrack.macos.bundle")) {
            Path directory = Path.of(System.getProperty("user.home"), "Library", "Application Support", "FitTrack");
            return Files.createDirectories(directory).resolve("fittrack.db");
        }
        return Path.of("fittrack.db");
    }

    public static void main(String[] args) { launch(args); }
}
