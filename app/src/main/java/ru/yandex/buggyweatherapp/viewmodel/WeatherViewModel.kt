package ru.yandex.buggyweatherapp.viewmodel

import android.content.Context
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import ru.yandex.buggyweatherapp.model.Location
import ru.yandex.buggyweatherapp.model.WeatherData
import ru.yandex.buggyweatherapp.repository.LocationRepository
import ru.yandex.buggyweatherapp.repository.WeatherRepository
import ru.yandex.buggyweatherapp.utils.ImageLoader
import java.util.*


class WeatherViewModel(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private lateinit var applicationContext: Context

    private val weatherRepository = WeatherRepository()
    private val locationRepository by lazy {
        LocationRepository(applicationContext)
    }


    val weatherData = MutableLiveData<WeatherData?>()
    val currentLocation = MutableLiveData<Location>()
    val isLoading = MutableLiveData<Boolean>()
    val error = MutableLiveData<String?>()
    val cityName = MutableLiveData<String>()

    private var refreshTimer: Timer? = null

    fun initialize(context: Context) {
        this.applicationContext = context.applicationContext

        fetchCurrentLocationWeather()
        startAutoRefresh()
    }

    @MainThread
    fun fetchCurrentLocationWeather() {
        isLoading.value = true
        error.value = null

        (viewModelScope + ioDispatcher).launch {
            runCatching {
                locationRepository.getCurrentLocation(viewModelScope + ioDispatcher)
            }.onSuccess { location ->
                currentLocation.postValue(location)

                cityName.postValue(locationRepository.getCityNameFromLocation(location))

                getWeatherForLocation(location)
            }.onFailure {
                cityName.postValue(null)
                error.postValue("Unable to get current location")
            }

            isLoading.postValue(false)
        }
    }

    @AnyThread
    fun getWeatherForLocation(location: Location) = (viewModelScope + ioDispatcher).launch {
        isLoading.postValue(true)
        error.postValue(null)

        runCatching {
            weatherRepository.getWeatherData(location)
        }.onSuccess { data ->
            weatherData.postValue(data)
        }.onFailure { exception ->
            error.postValue(exception.message ?: "Unknown error")
        }

        isLoading.postValue(false)
    }

    @MainThread
    fun searchWeatherByCity(city: String) {
        if (city.isBlank()) {
            error.value = "City name cannot be empty"
            return
        }

        isLoading.value = true
        error.value = null

        (viewModelScope + ioDispatcher).launch {
            runCatching {
                weatherRepository.getWeatherByCity(city)
            }.onSuccess { data ->
                weatherData.postValue(data)
                cityName.postValue(data.cityName)
                currentLocation.postValue(Location(0.0, 0.0, data.cityName))
            }.onFailure { exception ->
                error.postValue(exception.message ?: "Unknown error")
            }

            isLoading.postValue(false)
        }

    }


    fun formatTemperature(temp: Double): String {
        return "${temp.toInt()}°C"
    }


    fun loadWeatherIcon(iconCode: String) {
        viewModelScope.launch {
            val iconUrl = "https://openweathermap.org/img/wn/$iconCode@2x.png"
            ImageLoader.loadImage(iconUrl)
        }
    }


    private fun startAutoRefresh() {
        refreshTimer = Timer()
        refreshTimer?.scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                currentLocation.value?.let { location ->
                    getWeatherForLocation(location)
                }
            }
        }, 60000, 60000)
    }


    fun toggleFavorite() {
        weatherData.value?.let {
            weatherData.value = it.copy(
                isFavorite = !it.isFavorite
            )
        }
    }


    override fun onCleared() {
        super.onCleared()

        refreshTimer?.cancel()
    }
}