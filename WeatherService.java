package application;

//WeatherService.java
//Handles HTTP requests to OpenWeatherMap APIs and JSON parsing using Gson.
//Supports current weather and 5-day/3-hour forecast.
//Uses config.properties for API key.

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.file.*;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

public class WeatherService {
	private static final String CONFIG_FILE = "config.properties";
	 private static final String CURRENT_WEATHER_URL =
	         "https://api.openweathermap.org/data/2.5/weather?q=%s&units=%s&appid=%s";
	 private static final String FORECAST_URL =
	         "https://api.openweathermap.org/data/2.5/forecast?q=%s&units=%s&appid=%s";

	 private final String apiKey;
	 private final Gson gson = new Gson();

	 public WeatherService() {
	     this.apiKey = loadApiKey();
	 }

	 private String loadApiKey() {
	     Properties props = new Properties();
	     try (InputStream in = Files.newInputStream(Paths.get(CONFIG_FILE))) {
	         props.load(in);
	         String key = props.getProperty("openweather.apikey");
	         if (key == null || key.trim().isEmpty() || key.contains("YOUR_API_KEY")) {
	             throw new IllegalStateException("Please set openweather.apikey in config.properties");
	         }
	         return key.trim();
	     } catch (IOException e) {
	         throw new IllegalStateException("Cannot load config.properties. Make sure it exists and openweather.apikey is set.", e);
	     }
	 }

	 // Public async method to fetch current weather. Returns CompletableFuture<WeatherData.CurrentWeather>
	 public CompletableFuture<WeatherData.CurrentWeather> fetchCurrentWeather(String city, String units) {
	     return CompletableFuture.supplyAsync(() -> {
	         try {
	             String url = String.format(CURRENT_WEATHER_URL, URLEncoder.encode(city, "UTF-8"), units, apiKey);
	             String json = httpGet(url);
	             if (json == null || json.isEmpty()) throw new IOException("Empty response");
	             JsonObject root = gson.fromJson(json, JsonObject.class);
	             if (root.has("cod")) {
	                 JsonElement cod = root.get("cod");
	                 // cod is sometimes number, sometimes string
	                 String code = cod.getAsString();
	                 if (!"200".equals(code)) {
	                     String msg = root.has("message") ? root.get("message").getAsString() : "API error";
	                     throw new RuntimeException(msg);
	                 }
	             }
	             return parseCurrentWeather(root);
	         } catch (Exception e) {
	             throw new RuntimeException(e);
	         }
	     });
	 }

	 // Public async method to fetch forecast (3-hour steps). Returns CompletableFuture<WeatherData.Forecast>
	 public CompletableFuture<WeatherData.Forecast> fetchForecast(String city, String units) {
	     return CompletableFuture.supplyAsync(() -> {
	         try {
	             String url = String.format(FORECAST_URL, URLEncoder.encode(city, "UTF-8"), units, apiKey);
	             String json = httpGet(url);
	             if (json == null || json.isEmpty()) throw new IOException("Empty response");
	             JsonObject root = gson.fromJson(json, JsonObject.class);
	             if (root.has("cod") && !"200".equals(root.get("cod").getAsString())) {
	                 String msg = root.has("message") ? root.get("message").getAsString() : "API error";
	                 throw new RuntimeException(msg);
	             }
	             return parseForecast(root);
	         } catch (Exception e) {
	             throw new RuntimeException(e);
	         }
	     });
	 }

	 private String httpGet(String urlStr) throws IOException {
	     HttpURLConnection conn = null;
	     BufferedReader rd = null;
	     try {
	         URL url = new URL(urlStr);
	         conn = (HttpURLConnection) url.openConnection();
	         conn.setRequestMethod("GET");
	         conn.setConnectTimeout(8000);
	         conn.setReadTimeout(10000);
	         int status = conn.getResponseCode();
	         InputStream is = (status >= 200 && status < 400) ? conn.getInputStream() : conn.getErrorStream();
	         rd = new BufferedReader(new InputStreamReader(is, "UTF-8"));
	         StringBuilder sb = new StringBuilder();
	         String line;
	         while ((line = rd.readLine()) != null) sb.append(line);
	         return sb.toString();
	     } finally {
	         if (rd != null) try { rd.close(); } catch (IOException ignored) {}
	         if (conn != null) conn.disconnect();
	     }
	 }

	 private WeatherData.CurrentWeather parseCurrentWeather(JsonObject root) {
	     WeatherData.CurrentWeather cw = new WeatherData.CurrentWeather();
	     JsonObject main = root.getAsJsonObject("main");
	     JsonObject wind = root.getAsJsonObject("wind");
	     JsonObject sys = root.has("sys") ? root.getAsJsonObject("sys") : null;

	     cw.cityName = root.has("name") ? root.get("name").getAsString() : "";
	     cw.country = (sys != null && sys.has("country")) ? sys.get("country").getAsString() : "";
	     cw.temperature = main.has("temp") ? main.get("temp").getAsDouble() : Double.NaN;
	     cw.humidity = main.has("humidity") ? main.get("humidity").getAsDouble() : Double.NaN;
	     cw.windSpeed = wind != null && wind.has("speed") ? wind.get("speed").getAsDouble() : Double.NaN;
	     // weather array
	     if (root.has("weather") && root.getAsJsonArray("weather").size() > 0) {
	         JsonObject w0 = root.getAsJsonArray("weather").get(0).getAsJsonObject();
	         cw.condition = w0.has("description") ? capitalize(w0.get("description").getAsString()) : "";
	         cw.icon = w0.has("icon") ? w0.get("icon").getAsString() : "";
	         cw.mainCondition = w0.has("main") ? w0.get("main").getAsString() : "";
	     }
	     cw.timestamp = root.has("dt") ? root.get("dt").getAsLong() * 1000L : System.currentTimeMillis(); // ms
	     return cw;
	 }

	 private WeatherData.Forecast parseForecast(JsonObject root) {
	     WeatherData.Forecast forecast = new WeatherData.Forecast();
	     forecast.cityName = root.has("city") && root.getAsJsonObject("city").has("name")
	             ? root.getAsJsonObject("city").get("name").getAsString() : "";
	     forecast.entries = new java.util.ArrayList<>();
	     if (root.has("list")) {
	         for (var el : root.getAsJsonArray("list")) {
	             JsonObject obj = el.getAsJsonObject();
	             WeatherData.ForecastEntry e = new WeatherData.ForecastEntry();
	             e.timestamp = obj.has("dt") ? obj.get("dt").getAsLong() * 1000L : System.currentTimeMillis();
	             JsonObject main = obj.getAsJsonObject("main");
	             e.temperature = main != null && main.has("temp") ? main.get("temp").getAsDouble() : Double.NaN;
	             if (obj.has("wind")) {
	                 JsonObject wind = obj.getAsJsonObject("wind");
	                 e.windSpeed = wind.has("speed") ? wind.get("speed").getAsDouble() : Double.NaN;
	             }
	             if (obj.has("weather") && obj.getAsJsonArray("weather").size() > 0) {
	                 JsonObject w0 = obj.getAsJsonArray("weather").get(0).getAsJsonObject();
	                 e.condition = w0.has("description") ? capitalize(w0.get("description").getAsString()) : "";
	                 e.icon = w0.has("icon") ? w0.get("icon").getAsString() : "";
	                 e.mainCondition = w0.has("main") ? w0.get("main").getAsString() : "";
	             }
	             forecast.entries.add(e);
	         }
	     }
	     return forecast;
	 }

	 private String capitalize(String text) {
	     if (text == null || text.isEmpty()) return text;
	     String[] parts = text.split(" ");
	     StringBuilder sb = new StringBuilder();
	     for (String p : parts) {
	         if (p.length() > 0) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(" ");
	     }
	     return sb.toString().trim();
	 }
}
