package application;

//WeatherApp.java
//Main entry point. Launches the JavaFX application.

import javafx.application.Application;
import javafx.stage.Stage;

public class WeatherApps extends Application {
	 @Override
	 public void start(Stage primaryStage) {
	     WeatherGUI gui = new WeatherGUI(primaryStage);
	     gui.show();
	 }

	 public static void main(String[] args) {
	     launch(args);
	 }
}

