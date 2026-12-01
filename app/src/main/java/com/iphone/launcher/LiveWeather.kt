package com.iphone.launcher

import android.content.SharedPreferences
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

class HourPt(val label: String, val temp: Int, val code: Int)
class DayPt(val label: String, val hi: Int, val lo: Int, val code: Int)

class WeatherNow(
    val city: String,
    val temp: Int,
    val desc: String,
    val high: Int,
    val low: Int,
    val code: Int = 3,
    val isDay: Boolean = true,
    val feels: Int = temp,
    val humidity: Int = 0,
    val wind: Int = 0,
    val hours: List<HourPt> = emptyList(),
    val days: List<DayPt> = emptyList()
)

private fun liveWeatherGet(link: String): String? {
    return try {
        val c = URL(link).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.requestMethod = "GET"
        val text = if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        c.disconnect()
        text
    } catch (e: Exception) {
        null
    }
}

private fun weatherWords(code: Int): String {
    return when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Weather"
    }
}

private fun hourLabel(t: String): String {
    return try {
        val hr = t.substring(11, 13).toInt()
        val h12 = if (hr % 12 == 0) 12 else hr % 12
        h12.toString() + (if (hr < 12) "am" else "pm")
    } catch (e: Exception) {
        ""
    }
}

fun fetchWeatherNow(city: String): WeatherNow? {
    return try {
        val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(city, "UTF-8") + "&count=1&language=en&format=json"
        val geo = liveWeatherGet(geoUrl) ?: return null
        val results = JSONObject(geo).optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val place = results.getJSONObject(0)
        val lat = place.getDouble("latitude")
        val lon = place.getDouble("longitude")
        val name = place.optString("name", city)
        val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=" + lat +
            "&longitude=" + lon +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=5"
        val body = liveWeatherGet(forecastUrl) ?: return null
        val root = JSONObject(body)
        val cur = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val code = cur.getInt("weather_code")

        // agle ghanton ka forecast (abhi ke ghante se)
        val hours = ArrayList<HourPt>()
        val hourly = root.optJSONObject("hourly")
        if (hourly != null) {
            val ht = hourly.getJSONArray("time")
            val hv = hourly.getJSONArray("temperature_2m")
            val hc = hourly.getJSONArray("weather_code")
            val nowKey = cur.optString("time", "").take(13)
            var start = 0
            for (i in 0 until ht.length()) {
                if (ht.getString(i).take(13) >= nowKey) {
                    start = i
                    break
                }
            }
            var k = 0
            var i = start
            while (i < ht.length() && k < 6) {
                hours.add(
                    HourPt(
                        if (k == 0) "Now" else hourLabel(ht.getString(i)),
                        Math.round(hv.getDouble(i)).toInt(),
                        hc.getInt(i)
                    )
                )
                k++
                i++
            }
        }

        // agle dino ka forecast
        val days = ArrayList<DayPt>()
        val dt = daily.getJSONArray("time")
        val dh = daily.getJSONArray("temperature_2m_max")
        val dl = daily.getJSONArray("temperature_2m_min")
        val dc = daily.getJSONArray("weather_code")
        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("EEE", Locale.getDefault())
        for (i in 0 until dt.length()) {
            val label = if (i == 0) "Today" else try {
                outFmt.format(inFmt.parse(dt.getString(i))!!)
            } catch (e: Exception) {
                ""
            }
            days.add(
                DayPt(
                    label,
                    Math.round(dh.getDouble(i)).toInt(),
                    Math.round(dl.getDouble(i)).toInt(),
                    dc.getInt(i)
                )
            )
        }

        WeatherNow(
            city = name,
            temp = Math.round(cur.getDouble("temperature_2m")).toInt(),
            desc = weatherWords(code),
            high = Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0)).toInt(),
            low = Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0)).toInt(),
            code = code,
            isDay = cur.optInt("is_day", 1) == 1,
            feels = Math.round(cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m"))).toInt(),
            humidity = cur.optInt("relative_humidity_2m", 0),
            wind = Math.round(cur.optDouble("wind_speed_10m", 0.0)).toInt(),
            hours = hours,
            days = days
        )
    } catch (e: Exception) {
        null
    }
}

fun readWeatherCache(prefs: SharedPreferences): WeatherNow? {
    val city = prefs.getString("wx_city", null) ?: return null
    var code = 3
    var isDay = true
    var feels = prefs.getInt("wx_temp", 0)
    var hum = 0
    var wind = 0
    val hours = ArrayList<HourPt>()
    val days = ArrayList<DayPt>()
    try {
        val ex = prefs.getString("wx_extra", null)
        if (ex != null) {
            val j = JSONObject(ex)
            code = j.optInt("code", 3)
            isDay = j.optBoolean("day", true)
            feels = j.optInt("feels", feels)
            hum = j.optInt("hum", 0)
            wind = j.optInt("wind", 0)
            val ha = j.optJSONArray("hours")
            if (ha != null) {
                for (i in 0 until ha.length()) {
                    val a = ha.getJSONArray(i)
                    hours.add(HourPt(a.getString(0), a.getInt(1), a.getInt(2)))
                }
            }
            val da = j.optJSONArray("days")
            if (da != null) {
                for (i in 0 until da.length()) {
                    val a = da.getJSONArray(i)
                    days.add(DayPt(a.getString(0), a.getInt(1), a.getInt(2), a.getInt(3)))
                }
            }
        }
    } catch (e: Exception) {
    }
    return WeatherNow(
        city = city,
        temp = prefs.getInt("wx_temp", 0),
        desc = prefs.getString("wx_desc", "") ?: "",
        high = prefs.getInt("wx_high", 0),
        low = prefs.getInt("wx_low", 0),
        code = code,
        isDay = isDay,
        feels = feels,
        humidity = hum,
        wind = wind,
        hours = hours,
        days = days
    )
}

fun writeWeatherCache(prefs: SharedPreferences, w: WeatherNow) {
    val extra = JSONObject()
    extra.put("code", w.code)
    extra.put("day", w.isDay)
    extra.put("feels", w.feels)
    extra.put("hum", w.humidity)
    extra.put("wind", w.wind)
    val ha = JSONArray()
    for (h in w.hours) ha.put(JSONArray().put(h.label).put(h.temp).put(h.code))
    extra.put("hours", ha)
    val da = JSONArray()
    for (d in w.days) da.put(JSONArray().put(d.label).put(d.hi).put(d.lo).put(d.code))
    extra.put("days", da)
    prefs.edit()
        .putString("wx_city", w.city)
        .putInt("wx_temp", w.temp)
        .putString("wx_desc", w.desc)
        .putInt("wx_high", w.high)
        .putInt("wx_low", w.low)
        .putString("wx_extra", extra.toString())
        .apply()
}
