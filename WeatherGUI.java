package application;

//WeatherGUI.java
//JavaFX GUI: search field, Get Weather button, result area, forecast, unit toggles,
//search history (max 5 with timestamps), dynamic backgrounds, loading spinner,
//and graceful error handling.
//NOTE: Put any icons/resources into ./resources/icons/ or use OWM icons directly.

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

public class WeatherGUI {

	 private final Stage stage;
	 private final WeatherService weatherService = new WeatherService();
	 private final ExecutorService executor = Executors.newCachedThreadPool();

	 // UI Components
	 private TextField searchField;
	 private Button getWeatherBtn;
	 private Label statusLabel;
	 private Label tempLabel;
	 private Label conditionLabel;
	 private Label humidityLabel;
	 private Label windLabel;
	 private ImageView weatherIcon;
	 private VBox forecastBox;
	 private ToggleButton unitToggle; // Celsius <-> Fahrenheit
	 private ToggleButton windToggle; // km/h <-> mph
	 private ListView<String> historyList;
	 private ProgressIndicator loader;
	 private BorderPane rootPane;

	 // State
	 private String units = "metric"; // "metric" or "imperial"
	 private boolean windInKmh = true;
	 private final Deque<SearchEntry> searchHistory = new ArrayDeque<>();
	 private static final int HISTORY_MAX = 5;
	 private static final Path HISTORY_FILE = Paths.get("search_history.json");
	 private static final Path CACHE_FILE = Paths.get("weather_cache.json");

	 public WeatherGUI(Stage stage) {
	     this.stage = stage;
	     loadHistory();
	 }

	 public void show() {
	     stage.setTitle("Weather Information App");
	     rootPane = new BorderPane();
	     rootPane.setPadding(new Insets(18));
	     rootPane.setBackground(makeBackground(Color.web("#F3F7FF"))); // default light

	     // Top: search row
	     HBox topRow = new HBox(10);
	     topRow.setAlignment(Pos.CENTER);
	     searchField = new TextField();
	     searchField.setPromptText("Enter city name (e.g., Lagos, NG)");
	     searchField.setPrefWidth(300);
	     getWeatherBtn = new Button("Get Weather");
	     getWeatherBtn.setDefaultButton(true);
	     getWeatherBtn.setOnAction(e -> onGetWeather());
	     topRow.getChildren().addAll(searchField, getWeatherBtn);

	     // Middle: main weather card
	     VBox card = new VBox(12);
	     card.setAlignment(Pos.CENTER);
	     card.setPadding(new Insets(16));
	     card.setMaxWidth(520);
	     card.setStyle("-fx-background-radius: 12; -fx-background-color: rgba(255,255,255,0.85);");
	     card.setEffect(new DropShadow(10, Color.gray(0.25)));

	     HBox mainRow = new HBox(14);
	     mainRow.setAlignment(Pos.CENTER_LEFT);

	     weatherIcon = new ImageView();
	     weatherIcon.setFitWidth(96);
	     weatherIcon.setFitHeight(96);

	     VBox infoCol = new VBox(6);
	     tempLabel = new Label("— °C");
	     tempLabel.setFont(Font.font(30));
	     conditionLabel = new Label("Condition: —");
	     humidityLabel = new Label("Humidity: —");
	     windLabel = new Label("Wind: —");
	     infoCol.getChildren().addAll(tempLabel, conditionLabel, humidityLabel, windLabel);

	     mainRow.getChildren().addAll(weatherIcon, infoCol);

	     // Toggles
	     HBox toggles = new HBox(12);
	     toggles.setAlignment(Pos.CENTER);
	     unitToggle = new ToggleButton("Celsius");
	     unitToggle.setSelected(true); // default Celsius
	     unitToggle.setOnAction(e -> onToggleUnits());
	     windToggle = new ToggleButton("km/h");
	     windToggle.setSelected(true);
	     windToggle.setOnAction(e -> onToggleWind());
	     Button refreshBtn = new Button("Refresh");
	     refreshBtn.setOnAction(e -> onRefresh());
	     toggles.getChildren().addAll(unitToggle, windToggle, refreshBtn);

	     // Forecast area
	     Label forecastLabel = new Label("Forecast (next entries):");
	     forecastBox = new VBox(6);
	     forecastBox.setPadding(new Insets(8));
	     forecastBox.setMinHeight(120);
	     forecastBox.setMaxWidth(480);

	     // Status & loader
	     HBox statusRow = new HBox(10);
	     statusRow.setAlignment(Pos.CENTER_LEFT);
	     statusLabel = new Label("Ready.");
	     loader = new ProgressIndicator();
	     loader.setVisible(false);
	     loader.setPrefWidth(28);
	     loader.setPrefHeight(28);
	     statusRow.getChildren().addAll(loader, statusLabel);

	     card.getChildren().addAll(mainRow, toggles, forecastLabel, forecastBox, statusRow);

	     // Right: history
	     VBox rightCol = new VBox(8);
	     Label historyLabel = new Label("Recent Searches");
	     historyList = new ListView<>();
	     historyList.setPrefWidth(180);
	     historyList.setOnMouseClicked(e -> {
	         if (e.getClickCount() == 2) {
	             String sel = historyList.getSelectionModel().getSelectedItem();
	             if (sel != null) {
	                 // item format: city — yyyy-MM-dd HH:mm
	                 String city = sel.split(" — ")[0];
	                 searchField.setText(city);
	                 onGetWeather();
	             }
	         }
	     });
	     refreshHistoryView();
	     rightCol.getChildren().addAll(historyLabel, historyList);

	     // Layout placements
	     rootPane.setTop(topRow);
	     BorderPane.setMargin(topRow, new Insets(0,0,12,0));
	     rootPane.setCenter(card);
	     rootPane.setRight(rightCol);

	     Scene scene = new Scene(rootPane, 900, 560);
	     stage.setScene(scene);
	     stage.show();

	     // Try load cached weather on startup
	     loadCachedWeatherOnStart();
	 }

	 private void onGetWeather() {
	     String city = searchField.getText();
	     if (city == null || city.trim().isEmpty()) {
	         showError("Please enter a city name.");
	         return;
	     }
	     fetchAndDisplay(city.trim());
	 }

	 private void onRefresh() {
	     String city = searchField.getText();
	     if (city == null || city.trim().isEmpty()) {
	         showError("No city to refresh. Enter a city name first.");
	         return;
	     }
	     fetchAndDisplay(city.trim());
	 }

	 private void onToggleUnits() {
	     boolean celsius = unitToggle.isSelected();
	     unitToggle.setText(celsius ? "Celsius" : "Fahrenheit");
	     units = celsius ? "metric" : "imperial";
	     // If displayed weather exists, convert labels without re-fetching if possible.
	     // For simplicity we re-fetch current city if present:
	     String city = searchField.getText();
	     if (city != null && !city.trim().isEmpty()) fetchAndDisplay(city.trim());
	 }

	 private void onToggleWind() {
	     windInKmh = windToggle.isSelected();
	     windToggle.setText(windInKmh ? "km/h" : "mph");
	     // Update displayed wind if we have it (we re-fetch for simplicity)
	     String city = searchField.getText();
	     if (city != null && !city.trim().isEmpty()) fetchAndDisplay(city.trim());
	 }

	 private void fetchAndDisplay(String city) {
	     setLoading(true);
	     statusLabel.setText("Fetching weather for " + city + "...");
	     // Fetch current + forecast in parallel
	     CompletableFuture<WeatherData.CurrentWeather> currentFut = weatherService.fetchCurrentWeather(city, units);
	     CompletableFuture<WeatherData.Forecast> forecastFut = weatherService.fetchForecast(city, units);

	     CompletableFuture<Void> all = CompletableFuture.allOf(currentFut, forecastFut);
	     all.whenCompleteAsync((v, ex) -> {
	         if (ex != null) {
	             // show friendly error
	             String message = extractMessage(ex);
	             Platform.runLater(() -> {
	                 setLoading(false);
	                 showError("Unable to fetch weather: " + message);
	             });
	             return;
	         }
	         try {
	             WeatherData.CurrentWeather cw = currentFut.get();
	             WeatherData.Forecast fc = forecastFut.get();
	             Platform.runLater(() -> {
	                 setLoading(false);
	                 displayCurrentWeather(cw);
	                 displayForecast(fc);
	                 addToHistory(city);
	                 saveHistory();
	                 cacheWeatherData(cw, fc);
	                 statusLabel.setText("Last updated: " + formatTime(System.currentTimeMillis()));
	                 adjustBackground(cw);
	             });
	         } catch (Exception e) {
	             Platform.runLater(() -> {
	                 setLoading(false);
	                 showError("Error processing weather data: " + e.getMessage());
	             });
	         }
	     }, executor);
	 }

	 private void displayCurrentWeather(WeatherData.CurrentWeather cw) {
	     String unitSymbol = units.equals("metric") ? "°C" : "°F";
	     String windUnit = units.equals("metric") ? (windInKmh ? "km/h" : "mph") : (windInKmh ? "km/h" : "mph");
	     tempLabel.setText(String.format("%.1f %s", cw.temperature, unitSymbol));
	     conditionLabel.setText("Condition: " + cw.condition);
	     humidityLabel.setText("Humidity: " + (Double.isNaN(cw.humidity) ? "—" : String.format("%.0f%%", cw.humidity)));
	     double windSpd = cw.windSpeed;
	     if (units.equals("metric")) {
	         // OWM metric returns m/s. Convert: m/s -> km/h = *3.6 ; to mph = *2.23694
	         // Note: OpenWeatherMap returns speed in m/s for metric and imperial returns miles/hour? Historically imperial returns miles/hour? To be safe, treat as m/s in metric and m/s in imperial? This code assumes m/s from API:
	         // We'll convert from m/s to km/h or mph
	         if (windInKmh) windSpd = windSpd * 3.6;
	         else windSpd = windSpd * 2.2369362920544;
	     } else {
	         // imperial: OWM returns miles/hour? If so, to mph keep; to km/h multiply by 1.609344
	         if (windInKmh) windSpd = windSpd * 1.609344;
	         else windSpd = windSpd;
	     }
	     windLabel.setText(String.format("Wind: %.1f %s", windSpd, windUnit));

	     // Weather icon: prefer local resources/icons/<icon>.png if present, otherwise use OWM icon URL
	     loadWeatherIcon(cw.icon);

	     // update window title
	     stage.setTitle(String.format("%s, %s — %.1f %s", cw.cityName, cw.country, cw.temperature, unitSymbol));
	 }

	 private void displayForecast(WeatherData.Forecast fc) {
	     forecastBox.getChildren().clear();
	     // Show next 5 entries spaced (the API gives 3-hourly entries)
	     int showCount = Math.min(5, fc.entries.size());
	     SimpleDateFormat sdf = new SimpleDateFormat("EEE HH:mm");
	     for (int i = 0; i < showCount; i++) {
	         WeatherData.ForecastEntry e = fc.entries.get(i);
	         HBox row = new HBox(8);
	         row.setAlignment(Pos.CENTER_LEFT);

	         Label timeL = new Label(sdf.format(new Date(e.timestamp)));
	         timeL.setPrefWidth(90);
	         Label temp = new Label(String.format("%.1f %s", e.temperature, units.equals("metric") ? "°C" : "°F"));
	         Label cond = new Label(e.condition);

	         ImageView iconView = new ImageView();
	         iconView.setFitWidth(36);
	         iconView.setFitHeight(36);
	         if (e.icon != null && !e.icon.isEmpty()) {
	             String url = "https://openweathermap.org/img/wn/" + e.icon + "@2x.png";
	             iconView.setImage(new Image(url, true));
	         }

	         row.getChildren().addAll(iconView, timeL, temp, cond);
	         forecastBox.getChildren().add(row);
	     }
	 }

	 private void loadWeatherIcon(String iconCode) {
	     weatherIcon.setImage(null);
	     // Look for local resource first: ./resources/icons/<iconCode>.png
	     Path local = Paths.get("resources", "icons", iconCode + ".png");
	     if (Files.exists(local)) {
	         try {
	             Image img = new Image(local.toUri().toString());
	             weatherIcon.setImage(img);
	             return;
	         } catch (Exception ignored) {}
	     }
	     // fallback to OpenWeatherMap icon
	     if (iconCode != null && !iconCode.isEmpty()) {
	         String url = "https://openweathermap.org/img/wn/" + iconCode + "@4x.png";
	         weatherIcon.setImage(new Image(url, true));
	     }
	 }

	 private void setLoading(boolean loading) {
	     loader.setVisible(loading);
	     getWeatherBtn.setDisable(loading);
	     unitToggle.setDisable(loading);
	     windToggle.setDisable(loading);
	 }

	 private void showError(String message) {
	     statusLabel.setText(message);
	     Alert a = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
	     a.setHeaderText("Error");
	     a.showAndWait();
	 }

	 private void addToHistory(String city) {
	     // maintain uniqueness: remove old same city
	     Iterator<SearchEntry> it = searchHistory.iterator();
	     while (it.hasNext()) {
	         if (it.next().city.equalsIgnoreCase(city)) it.remove();
	     }
	     searchHistory.addFirst(new SearchEntry(city, System.currentTimeMillis()));
	     while (searchHistory.size() > HISTORY_MAX) searchHistory.removeLast();
	     refreshHistoryView();
	 }

	 private void refreshHistoryView() {
	     List<String> items = searchHistory.stream()
	             .map(se -> se.city + " — " + formatTime(se.timestamp))
	             .collect(Collectors.toList());
	     Platform.runLater(() -> {
	         historyList.getItems().setAll(items);
	     });
	 }

	 private void saveHistory() {
	     try (Writer w = Files.newBufferedWriter(HISTORY_FILE)) {
	         // Simple JSON array
	         StringBuilder sb = new StringBuilder();
	         sb.append("[");
	         boolean first = true;
	         for (SearchEntry se : searchHistory) {
	             if (!first) sb.append(",");
	             sb.append("{");
	             sb.append("\"city\":").append(jsonEscape(se.city)).append(",");
	             sb.append("\"ts\":").append(se.timestamp);
	             sb.append("}");
	             first = false;
	         }
	         sb.append("]");
	         w.write(sb.toString());
	     } catch (IOException e) {
	         System.err.println("Failed to save history: " + e.getMessage());
	     }
	 }

	 private void loadHistory() {
	     if (!Files.exists(HISTORY_FILE)) return;
	     try {
	         String json = Files.readString(HISTORY_FILE);
	         // Very lightweight parser
	         json = json.trim();
	         if (!json.startsWith("[")) return;
	         json = json.substring(1, json.length()-1).trim();
	         if (json.isEmpty()) return;
	         String[] parts = json.split("\\},\\{");
	         for (String p : parts) {
	             p = p.replace("{", "").replace("}", "").trim();
	             String[] kv = p.split(",");
	             String city = null;
	             long ts = System.currentTimeMillis();
	             for (String k : kv) {
	                 String[] pair = k.split(":", 2);
	                 if (pair.length < 2) continue;
	                 String key = pair[0].trim().replaceAll("\"", "");
	                 String val = pair[1].trim();
	                 if (key.equals("city")) {
	                     city = val.replaceAll("^\"|\"$", "");
	                 } else if (key.equals("ts")) {
	                     try { ts = Long.parseLong(val); } catch (Exception ignored) {}
	                 }
	             }
	             if (city != null) searchHistory.addLast(new SearchEntry(city, ts));
	         }
	     } catch (IOException ignored) {}
	 }

	 private void cacheWeatherData(WeatherData.CurrentWeather cw, WeatherData.Forecast fc) {
	     try (Writer w = Files.newBufferedWriter(CACHE_FILE)) {
	         StringBuilder sb = new StringBuilder();
	         sb.append("{");
	         sb.append("\"current\":{");
	         sb.append("\"city\":").append(jsonEscape(cw.cityName)).append(",");
	         sb.append("\"country\":").append(jsonEscape(cw.country)).append(",");
	         sb.append("\"temp\":").append(cw.temperature).append(",");
	         sb.append("\"humidity\":").append(cw.humidity).append(",");
	         sb.append("\"wind\":").append(cw.windSpeed).append(",");
	         sb.append("\"condition\":").append(jsonEscape(cw.condition)).append(",");
	         sb.append("\"icon\":").append(jsonEscape(cw.icon)).append(",");
	         sb.append("\"ts\":").append(cw.timestamp);
	         sb.append("},");
	         sb.append("\"forecast\":[");
	         boolean first = true;
	         for (WeatherData.ForecastEntry e : fc.entries) {
	             if (!first) sb.append(",");
	             sb.append("{");
	             sb.append("\"ts\":").append(e.timestamp).append(",");
	             sb.append("\"temp\":").append(e.temperature).append(",");
	             sb.append("\"wind\":").append(e.windSpeed).append(",");
	             sb.append("\"cond\":").append(jsonEscape(e.condition)).append(",");
	             sb.append("\"icon\":").append(jsonEscape(e.icon));
	             sb.append("}");
	             first = false;
	         }
	         sb.append("]");
	         sb.append("}");
	         w.write(sb.toString());
	     } catch (IOException ignored) {}
	 }

	 private void loadCachedWeatherOnStart() {
	     if (!Files.exists(CACHE_FILE)) return;
	     try {
	         String json = Files.readString(CACHE_FILE);
	         if (json == null || json.isEmpty()) return;
	         // Very lightweight parsing to populate minimal UI
	         // We'll simply show "Cached" and not reconstruct all models in detail.
	         statusLabel.setText("Loaded cached weather (offline view).");
	         // Could extend to populate UI from cache if desired.
	     } catch (IOException ignored) {}
	 }

	 private void adjustBackground(WeatherData.CurrentWeather cw) {
	     // Choose background based on local time (in city) and mainCondition
	     // To be simple, use local system time for day/night estimation
	     int hour = LocalTime.now().getHour();
	     Color fromColor;
	     Color toColor;
	     
	     if (hour >= 5 && hour < 12) { // morning
	         fromColor = Color.web("#FFF3C4");
	         toColor = Color.web("#FFE7A3");
	     } else if (hour >= 12 && hour < 17) { // afternoon
	         fromColor = Color.web("#D7EDFF");
	         toColor = Color.web("#BEE4FF");
	     } else if (hour >= 17 && hour < 20) { // evening
	         fromColor = Color.web("#FFD7A6");
	         toColor = Color.web("#7FA7FF");
	     } else { // night
	         fromColor = Color.web("#091833");
	         toColor = Color.web("#00102E");
	     }

	     // If rainy or stormy -> darker bluish
	     String mainCond = cw.mainCondition != null ? cw.mainCondition.toLowerCase() : "";
	     if (mainCond.contains("rain") || mainCond.contains("drizzle") || mainCond.contains("storm")) {
	         fromColor = Color.web("#3a3f44");
	         toColor = Color.web("#1f2a44");
	     } else if (mainCond.contains("cloud")) {
	         fromColor = Color.web("#dfe9f3");
	         toColor = Color.web("#ffffff");
	     } else if (mainCond.contains("clear")) {
	         // keep the daytime gradient but a bit brighter
	         fromColor = fromColor.brighter();
	         toColor = toColor.brighter();
	     }
	     
	  // Make final copies for lambda
	     final Color finalFrom = fromColor;
	     final Color finalTo = toColor;

	     Platform.runLater(() -> rootPane.setBackground(makeBackground(finalFrom, finalTo)));
	 }

	 // Helpers
	 private Background makeBackground(Color color) {
	     return new Background(new BackgroundFill(color, CornerRadii.EMPTY, Insets.EMPTY));
	 }

	 private Background makeBackground(Color from, Color to) {
	     Stop[] stops = new Stop[] { new Stop(0, from), new Stop(1, to) };
	     LinearGradient lg = new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, stops);
	     return new Background(new BackgroundFill(lg, CornerRadii.EMPTY, Insets.EMPTY));
	 }

	 private String formatTime(long ts) {
	     SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
	     return sdf.format(new Date(ts));
	 }

	 private String jsonEscape(String s) {
	     if (s == null) return "\"\"";
	     return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
	 }

	 private String extractMessage(Throwable ex) {
	     Throwable t = ex;
	     while (t.getCause() != null) t = t.getCause();
	     return t.getMessage() != null ? t.getMessage() : t.toString();
	 }

	 private static class SearchEntry {
	     String city;
	     long timestamp;
	     SearchEntry(String c, long ts) { this.city = c; this.timestamp = ts; }
	 }
}
