package ru.yandex.buggyweatherapp.repository

import android.util.Log
import androidx.annotation.WorkerThread
import com.google.gson.JsonObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import ru.yandex.buggyweatherapp.api.RetrofitInstance
import ru.yandex.buggyweatherapp.model.Location
import ru.yandex.buggyweatherapp.model.WeatherData
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class WeatherRepository {
    
    
    private val weatherApi = RetrofitInstance.weatherApi
    
    
    private var cachedWeatherData: WeatherData? = null
    
    @WorkerThread
    suspend fun getWeatherData(location: Location) = suspendCoroutine { continuation ->
        val call = weatherApi.getCurrentWeather(location.latitude, location.longitude).enqueue(object : Callback<JsonObject> {
            override fun onResponse(
                call: Call<JsonObject?>,
                response: Response<JsonObject?>
            ) {
                if (response.isSuccessful) {
                    val weatherData = parseWeatherData(response.body()!!, location)
                    cachedWeatherData = weatherData
                    continuation.resume(weatherData)
                } else {
                    val e = Exception("API Error: ${response.code()}")
                    continuation.resumeWithException(e)
                    Log.e("WeatherRepository", "Error fetching weather", e)
                }
            }

            override fun onFailure(call: Call<JsonObject?>, e: Throwable) {
                continuation.resumeWithException(e)
                Log.e("WeatherRepository", "Error fetching weather", e)
            }
        })
    }
    
    suspend fun getWeatherByCity(cityName: String) = suspendCoroutine { continuation ->
        weatherApi.getWeatherByCity(cityName).enqueue(object : Callback<JsonObject> {
            override fun onResponse(call: Call<JsonObject>, response: Response<JsonObject>) {
                if (response.isSuccessful && response.body() != null) {
                    try {
                        val json = response.body()!!
                        val location = extractLocationFromResponse(json)
                        val weatherData = parseWeatherData(json, location)
                        continuation.resume(weatherData)
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    }
                } else {
                    continuation.resumeWithException(Exception("Error fetching weather data"))
                }
            }
            
            override fun onFailure(call: Call<JsonObject>, t: Throwable) {
                continuation.resumeWithException(t)
            }
        })
    }
    
    
    private fun parseWeatherData(json: JsonObject, location: Location): WeatherData {
        
        val main = json.getAsJsonObject("main")
        val wind = json.getAsJsonObject("wind")
        val sys = json.getAsJsonObject("sys")
        val weather = json.getAsJsonArray("weather").get(0).asJsonObject
        val clouds = json.getAsJsonObject("clouds")
        
        return WeatherData(
            cityName = json.get("name").asString,
            country = sys.get("country").asString,
            temperature = main.get("temp").asDouble,
            feelsLike = main.get("feels_like").asDouble,
            minTemp = main.get("temp_min").asDouble,
            maxTemp = main.get("temp_max").asDouble,
            humidity = main.get("humidity").asInt,
            pressure = main.get("pressure").asInt,
            windSpeed = wind.get("speed").asDouble,
            windDirection = if (wind.has("deg")) wind.get("deg").asInt else 0,
            description = weather.get("description").asString,
            icon = weather.get("icon").asString,
            cloudiness = clouds.get("all").asInt,
            sunriseTime = sys.get("sunrise").asLong,
            sunsetTime = sys.get("sunset").asLong,
            timezone = json.get("timezone").asInt,
            timestamp = json.get("dt").asLong,
            rawApiData = json.toString(),
            rain = if (json.has("rain") && json.getAsJsonObject("rain").has("1h")) 
                    json.getAsJsonObject("rain").get("1h").asDouble else null,
            snow = if (json.has("snow") && json.getAsJsonObject("snow").has("1h"))
                    json.getAsJsonObject("snow").get("1h").asDouble else null
        )
    }
    
    private fun extractLocationFromResponse(json: JsonObject): Location {
        val coord = json.getAsJsonObject("coord")
        val lat = coord.get("lat").asDouble
        val lon = coord.get("lon").asDouble
        val name = json.get("name").asString
        
        return Location(lat, lon, name)
    }
}