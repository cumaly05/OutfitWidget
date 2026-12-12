package com.jju.outfitwidget

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.NumberPicker
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private data class City(val name: String, val lat: Double, val lon: Double)

    private val cities = listOf(
        City("서울", 37.5665, 126.9780), City("인천", 37.4563, 126.7052),
        City("수원", 37.2636, 127.0286), City("성남(판교)", 37.3948, 127.1112),
        City("고양", 37.6584, 126.8320), City("용인", 37.2411, 127.1776),
        City("대전", 36.3504, 127.3845), City("세종", 36.4800, 127.2890),
        City("청주", 36.6424, 127.4890), City("춘천", 37.8813, 127.7298),
        City("대구", 35.8714, 128.6014), City("부산", 35.1796, 129.0756),
        City("울산", 35.5384, 129.3114), City("광주", 35.1595, 126.8526),
        City("전주", 35.8242, 127.1480), City("제주", 33.4996, 126.5312)
    )
    private val gpsLabel = "📍 현재 위치"

    private lateinit var prefs: Prefs
    private lateinit var spinner: Spinner
    private lateinit var tvGps: TextView
    private var gpsLat: Double? = null
    private var gpsLon: Double? = null
    private var gpsName: String = "현재 위치"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        spinner = findViewById(R.id.spinner_city)
        tvGps = findViewById(R.id.tv_gps)
        val names = listOf(gpsLabel) + cities.map { it.name }
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        if (prefs.useGps) {
            gpsLat = prefs.lat; gpsLon = prefs.lon; gpsName = prefs.placeName
            spinner.setSelection(0)
            tvGps.text = "현재 설정: ${prefs.placeName}"
        } else {
            val idx = cities.indexOfFirst { it.name == prefs.placeName }
            spinner.setSelection(if (idx >= 0) idx + 1 else 1)
        }
        findViewById<Button>(R.id.btn_gps).setOnClickListener { requestLocation() }

        val npAm = findViewById<NumberPicker>(R.id.np_am)
        val npPm = findViewById<NumberPicker>(R.id.np_pm)
        listOf(npAm, npPm).forEach { np ->
            np.minValue = 0; np.maxValue = 23
            np.setFormatter { String.format("%02d시", it) }
            np.wrapSelectorWheel = true
        }
        npAm.value = prefs.amHour
        npPm.value = prefs.pmHour

        val rbDark = findViewById<RadioButton>(R.id.rb_dark)
        val rbLight = findViewById<RadioButton>(R.id.rb_light)
        if (prefs.darkTheme) rbDark.isChecked = true else rbLight.isChecked = true

        val tvOpacity = findViewById<TextView>(R.id.tv_opacity)
        val sb = findViewById<SeekBar>(R.id.sb_opacity)
        sb.progress = prefs.opacity
        tvOpacity.text = "배경 불투명도 ${prefs.opacity}%"
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, value: Int, fromUser: Boolean) {
                tvOpacity.text = "배경 불투명도 $value%"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        findViewById<Button>(R.id.btn_save).setOnClickListener {
            val pos = spinner.selectedItemPosition
            if (pos == 0) {
                val la = gpsLat
                val lo = gpsLon
                if (la == null || lo == null) {
                    Toast.makeText(this, "먼저 '현재 위치 가져오기'를 눌러 주세요", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                prefs.lat = la; prefs.lon = lo; prefs.placeName = gpsName; prefs.useGps = true
            } else {
                val c = cities[pos - 1]
                prefs.lat = c.lat; prefs.lon = c.lon; prefs.placeName = c.name; prefs.useGps = false
            }
            prefs.amHour = npAm.value
            prefs.pmHour = npPm.value
            prefs.darkTheme = rbDark.isChecked
            prefs.opacity = sb.progress
            prefs.cacheJson = null // 위치가 바뀌었을 수 있으니 새로 받기
            WidgetRenderer.renderAll(this)
            WidgetRenderer.refreshAsync(this, null)
            Toast.makeText(this, "저장했어요. 위젯을 새로고침할게요", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_pin).setOnClickListener {
            val mgr = getSystemService(AppWidgetManager::class.java)
            if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(ComponentName(this, OutfitWidgetProvider::class.java), null, null)
            } else {
                Toast.makeText(this, "홈 화면을 길게 누르고 '위젯'에서 '출근 옷차림'을 추가해 주세요", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------------- 위치 ----------------

    private fun requestLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
        } else {
            fetchLocation()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_LOC) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) fetchLocation()
        else tvGps.text = "위치 권한이 없어요. 목록에서 도시를 골라 주세요."
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocation() {
        val lm = getSystemService(LocationManager::class.java) ?: return
        tvGps.text = "위치 확인 중…"
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        val last = providers
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 3 * 60 * 60 * 1000L) {
            onLocation(last); return
        }
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) -> LocationManager.NETWORK_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            if (last != null) onLocation(last) else tvGps.text = "휴대폰의 위치 서비스를 켜 주세요."
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, mainExecutor) { loc: Location? ->
                    val found = loc ?: last
                    if (found != null) {
                        onLocation(found)
                    } else {
                        tvGps.text = "위치를 찾지 못했어요. 도시를 골라 주세요."
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) = onLocation(location)
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(p: String) {}
                    override fun onProviderDisabled(p: String) {}
                }, mainLooper)
            }
        } catch (e: Exception) {
            tvGps.text = "위치를 찾지 못했어요. 도시를 골라 주세요."
        }
    }

    private fun onLocation(loc: Location) {
        gpsLat = loc.latitude
        gpsLon = loc.longitude
        Thread {
            val name = runCatching {
                @Suppress("DEPRECATION")
                Geocoder(this, Locale.KOREA).getFromLocation(loc.latitude, loc.longitude, 1)
                    ?.firstOrNull()?.let { it.subLocality ?: it.locality ?: it.adminArea }
            }.getOrNull() ?: "현재 위치"
            runOnUiThread {
                gpsName = name
                spinner.setSelection(0)
                tvGps.text = "📍 $name 으로 설정됨 · '저장'을 눌러 적용하세요"
            }
        }.start()
    }

    companion object {
        private const val REQ_LOC = 10
    }
}
