# SEVE Phase 1 - Android Secure Erase Application

## Project Setup Complete! ✅

This is Phase 1 of the SEVE (Secure Erase Verification Engine) Android application.

### What's Included

✅ Complete Android project structure  
✅ Gradle build configuration  
✅ Room database for logging  
✅ Hilt dependency injection  
✅ Secure erase engine (DoD 5220.22-M compliant)  
✅ Media file scanner  
✅ SHA-256 verification  
✅ Jetpack Compose UI  
✅ Permission handling  

### Project Structure

```
seve-phase1/
├── app/
│   ├── src/
│   │   └── main/
│   │       ├── kotlin/com/seve/app/
│   │       │   ├── SeveApplication.kt
│   │       │   ├── MainActivity.kt
│   │       │   ├── data/
│   │       │   │   ├── database/
│   │       │   │   ├── model/
│   │       │   │   └── repository/
│   │       │   ├── domain/
│   │       │   │   ├── scanner/
│   │       │   │   └── eraser/
│   │       │   ├── ui/
│   │       │   │   ├── scanner/
│   │       │   │   ├── theme/
│   │       │   │   └── navigation/
│   │       │   └── di/
│   │       ├── res/
│   │       └── AndroidManifest.xml
│   └── build.gradle.kts
├── build.gradle.kts
└── settings.gradle.kts
```

### How to Build and Run

1. **Open in Android Studio**
   ```bash
   cd seve-phase1
   # Open this folder in Android Studio
   ```

2. **Sync Gradle**
   - Android Studio will automatically sync Gradle files
   - Wait for dependencies to download

3. **Connect Android Device or Emulator**
   - Enable USB debugging on your Android device (Settings > Developer Options)
   - OR start an Android emulator (API 26+)

4. **Run the App**
   - Click the "Run" button (green play icon) in Android Studio
   - OR use command line:
   ```bash
   ./gradlew installDebug
   ```

### Requirements

- Android Studio Hedgehog (2023.1.1) or later
- JDK 17
- Android SDK API 26+ (Android 8.0+)
- Gradle 8.2+

### Features Implemented

1. **Media Scanner**
   - Scans images, videos, and audio files
   - Uses MediaStore API
   - Displays file list with size information

2. **Secure Eraser**
   - DoD 3-Pass method (zeros, ones, random)
   - DoD 7-Pass method
   - Gutmann 35-Pass method
   - Multi-threaded with progress tracking

3. **Verification Engine**
   - SHA-256 hash calculation
   - File erasure verification

4. **Database**
   - Room database for erase logs
   - Tracks all erase operations
   - Success/failure status

5. **UI**
   - Material Design 3
   - Dark mode support
   - Permission handling
   - File selection

### Testing

Run unit tests:
```bash
./gradlew test
```

Run instrumented tests:
```bash
./gradlew connectedAndroidTest
```

### Next Steps

After Phase 1 is working:
- **Phase 2**: Add media preview, batch processing, statistics dashboard
- **Phase 3**: Add biometric auth, PDF certificates, final polish

### Troubleshooting

**Gradle sync fails:**
- Check internet connection
- Update Android Studio
- Invalidate caches: File > Invalidate Caches / Restart

**App crashes on launch:**
- Check logcat for errors
- Verify permissions are granted
- Ensure device is API 26+

**No files found:**
- Grant storage permissions
- Check if device has media files
- Try scanning again

### Security Compliance

This implementation follows:
- **NIST SP 800-88 Rev. 1** - Guidelines for Media Sanitization
- **DoD 5220.22-M** - National Industrial Security Program Operating Manual

### License

Educational project for college demonstration.

---

**Status**: Phase 1 Complete ✅  
**Next**: Proceed to Phase 2 for enhanced features
