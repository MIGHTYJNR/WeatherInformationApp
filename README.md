# Weather Information App (JavaFX)

A desktop Weather Information App built with Java and JavaFX that fetches real-time weather data from OpenWeatherMap and displays it with a friendly GUI.

## Features

- Fetches **current weather** and **short-term forecast** (OpenWeatherMap 5-day/3-hour).
- Displays temperature, humidity, wind, and condition description.
- Weather icons (uses local icons folder if available or OpenWeatherMap icons otherwise).
- Unit toggles: **Celsius ↔ Fahrenheit** and **km/h ↔ mph**.
- Short forecast (next 3–5 forecast entries).
- Search history (stores up to 5 recent searches with timestamps; double-click to reload).
- Dynamic backgrounds (adapt to time of day and basic weather condition).
- Loading spinner while fetching data.
- Graceful error handling for invalid cities, network issues, and API errors.
- Caches last fetch to `weather_cache.json`. Stores search history to `search_history.json`.

## Requirements

- Java 11 or newer.
- JavaFX (if using JDK without built-in JavaFX). Install JavaFX SDK or use Maven/Gradle dependencies.
- Gson (for JSON parsing).

## Setup

1. **Clone or copy the source files**
   - `WeatherApp.java`
   - `WeatherService.java`
   - `WeatherData.java`
   - `WeatherGUI.java`
   - `config.properties` (create this file as described below)
   - Optional: `resources/icons/` folder with icon images named like `01d.png`, `02n.png`, etc.

2. **Get an OpenWeatherMap API key**
   - Sign up at https://openweathermap.org/ and get an API key (free tier available).

3. **Create `config.properties`**
   Place a file named `config.properties` in the same working directory as your compiled classes (or resources root). Put:
   openweather.apikey=YOUR_OPENWEATHERMAP_API_KEY

4. **Add dependencies**
- If using Maven add:
  ```xml
  <dependency>
    <groupId>com.google.code.gson</groupId>
    <artifactId>gson</artifactId>
    <version>2.10.1</version>
  </dependency>
  ```
- Add JavaFX dependencies or ensure JavaFX SDK is on the classpath/module-path when running.

5. **Compile & Run**
- If compiling manually:
  ```bash
  javac -cp ".;path/to/gson.jar;path/to/javafx/lib/*" *.java
  java -cp ".;path/to/gson.jar;path/to/javafx/lib/*" WeatherApp
  ```
  (On Linux/Mac use `:` in classpath)
- If using an IDE (IntelliJ, Eclipse), add Gson and JavaFX to project libraries, then run `WeatherApp`.

## Usage

- Enter a city name (optionally include country code, e.g., `Lagos, NG`) and click **Get Weather**.
- Toggle units between Celsius/Fahrenheit and km/h/mph.
- View forecast entries in the forecast box.
- Recent searches appear on the right — double-click an entry to reload it.
- If offline or on error, a message will display.

## Error Handling

- **Invalid city**: shows "City not found" (or the API message).
- **Network issues**: shows a friendly message like "Unable to connect to weather service".
- **Missing API key**: the app will throw an error asking you to set `openweather.apikey` in `config.properties`.

## Extending / Improvements

- Add multi-language support.
- Improve forecast UI by grouping per-day and showing icons & min/max temps.
- Store caches in a more robust JSON structure and deserialize via Gson instead of lightweight parsing.
- Package the app with JavaFX runtime via `jpackage` for cross-platform distribution.

## License
No Lisense (for education and leaning purposes).


