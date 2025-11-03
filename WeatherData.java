package application;

//WeatherData.java
//Data models for current weather and forecast entries.

import java.util.List;

public class WeatherData {
	public static class CurrentWeather {
	     public String cityName;
	     public String country;
	     public double temperature; // units depend on request (metric/imperial)
	     public double humidity;
	     public double windSpeed;
	     public String condition;
	     public String mainCondition;
	     public String icon; // OpenWeatherMap icon code
	     public long timestamp;
	 }

	 public static class Forecast {
	     public String cityName;
	     public List<ForecastEntry> entries;
	 }

	 public static class ForecastEntry {
	     public long timestamp;
	     public double temperature;
	     public double windSpeed;
	     public String condition;
	     public String mainCondition;
	     public String icon;
	 }
}

