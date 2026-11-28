# ADS-B Radar (Android)

An Android app for use in the cockpit that shows nearby aircraft from the
[adsb.fi open data API](https://github.com/adsbfi/opendata), relative to the phone's own GPS position.

Traffic data: [adsb.fi](https://adsb.fi). adsb.fi open data is for personal, non-commercial use.

- The phone's position, altitude and track update every 500 ms.
- Traffic is fetched once a second (the adsb.fi limit).
- Colors are relative to the phone's altitude: red when within ±2000 ft and closer than 3 NM, yellow when within ±5000 ft otherwise, green when more than 5000 ft above or below.
- The +/- buttons pick the range: 2, 5, 10, 20, 40 or 80 NM.
- Airplanes on the ground are not shown.
- Heading-up radar with 4 distance rings. Up is the GPS track when moving faster than about 4 kt, otherwise the compass.

**Not certified for navigation or collision avoidance.** Use it only as an extra aid for seeing traffic.

## Demo mode

Tap **DEMO** to show fake traffic around you, for trying the app at home. See [TESTING.md](TESTING.md).

## Getting the app

Every push is built by GitHub Actions. Open the **Actions** tab, pick the latest
"Build APK" run, and download `adsb-radar-debug-apk`. Unzip it and install the APK
on the phone (allow installing from unknown sources).

## Building locally

Needs JDK 17 and the Android SDK (Android Studio installs both).

    ./gradlew testDebugUnitTest assembleDebug
