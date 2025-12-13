# Ghost Touch Blocker

An Android application designed to block unwanted ghost touches on Samsung devices while preserving S Pen and scrcpy functionality.

## Features

### Core Functionality
- **Smart Touch Blocking**: Blocks finger touches from physical touchscreen while allowing:
  - S Pen (stylus) touches to pass through
  - scrcpy/ADB injected touches (virtual devices)
- **Foreground Service**: Runs as a persistent service with notification controls
- **Quick Controls**: Enable/disable blocking directly from notification menu

### Advanced Features

#### 1. Ghost Touch Detection
- Real-time touch event monitoring and recording
- Visual heatmap overlay showing touch frequency across screen areas
- Ghost touch detection algorithm (identifies rapid, unintended touches)
- Statistics display: total touches, ghost touches, detection duration
- Export detection data for analysis

#### 2. Selective Area Blocking (Dead Zones)
- Draw custom rectangular areas to block on screen
- Configure zones to block all touches or finger touches only
- Visual overlay showing blocked areas (semi-transparent red)
- Save/load zone configurations
- Auto-suggest zones based on ghost touch detection data
- Per-zone blocking settings

#### 3. Settings & Configuration
- Adjustable ghost touch sensitivity threshold (50-500ms)
- Configurable detection duration (10-300 seconds)
- Sensitivity slider (1-10 scale)
- Clear all data option
- Persistent preferences storage

## Technical Details

### Architecture
- **Language**: Kotlin
- **Min SDK**: 23 (Android 6.0)
- **Target SDK**: 34 (Android 14)
- **Architecture Components**: 
  - ViewBinding for type-safe view access
  - SharedPreferences for data persistence
  - RecyclerView for lists
  - Custom Views for heatmap and zone drawing

### Key Components

#### TouchBlockerService
- Foreground service with overlay window (TYPE_APPLICATION_OVERLAY)
- Touch event interception and filtering
- Dead zone checking
- Notification with action buttons

#### Data Models
- `TouchEvent`: Touch event data with coordinates, timestamp, tool type, device info
- `DeadZone`: Rectangular blocked area with configuration

#### Custom Views
- `HeatmapView`: Grid-based touch frequency visualization
- `DrawZoneView`: Interactive dead zone drawing and display

#### Utilities
- `PreferencesManager`: Centralized preferences handling
- `PermissionHelper`: Permission checking and requesting

### Touch Detection Logic

The app identifies and handles different touch types:

```kotlin
// Always allow stylus
if (toolType == MotionEvent.TOOL_TYPE_STYLUS) -> Allow

// Always allow virtual devices (scrcpy)
if (deviceId == -1 || deviceName contains "virtual"/"scrcpy") -> Allow

// Check dead zones
if (touch in dead zone) {
    if (zone.blockAll) -> Block
    if (zone.blockFingerOnly && isFinger) -> Block
}

// Block finger touches from physical devices
if (toolType == MotionEvent.TOOL_TYPE_FINGER && !isVirtual) -> Block
```

## Permissions

Required permissions:
- `SYSTEM_ALERT_WINDOW`: For overlay window to intercept touches
- `FOREGROUND_SERVICE`: To run as foreground service
- `FOREGROUND_SERVICE_SPECIAL_USE`: Android 14+ foreground service requirement
- `POST_NOTIFICATIONS`: Android 13+ notification permission

## Installation

1. Build the project in Android Studio
2. Install on device: `./gradlew installDebug`
3. Grant overlay permission when prompted
4. Enable the blocker service from main screen

## Usage

### Basic Usage
1. Launch the app
2. Grant overlay permission if requested
3. Toggle "Enable Blocker" switch
4. Service runs in background with notification

### Ghost Touch Detection
1. Open "Ghost Touch Detection" from main screen
2. Tap FAB to start detection
3. Use device normally - touches are recorded
4. View heatmap and statistics
5. Export data if needed

### Dead Zone Management
1. Open "Area Manager" from main screen
2. Tap FAB (+) to enter drawing mode
3. Draw rectangle on problem areas
4. Choose blocking mode (finger only or all touches)
5. Save and repeat for multiple zones

### Notification Controls
- Tap notification to open app
- Use "Enable/Disable" button to toggle blocking
- Use "Stop Service" to stop the service completely

## Project Structure

```
app/src/main/
├── java/com/ghosttouch/blocker/
│   ├── data/
│   │   ├── TouchEvent.kt
│   │   └── DeadZone.kt
│   ├── service/
│   │   └── TouchBlockerService.kt
│   ├── ui/
│   │   ├── MainActivity.kt
│   │   ├── DetectionActivity.kt
│   │   ├── AreaManagerActivity.kt
│   │   ├── SettingsActivity.kt
│   │   ├── adapter/
│   │   │   └── DeadZoneAdapter.kt
│   │   └── views/
│   │       ├── HeatmapView.kt
│   │       └── DrawZoneView.kt
│   └── utils/
│       ├── PreferencesManager.kt
│       └── PermissionHelper.kt
├── res/
│   ├── layout/
│   ├── drawable/
│   ├── values/
│   └── xml/
└── AndroidManifest.xml
```

## License

This project is created as a custom solution for ghost touch issues on Samsung devices.

## Notes

- The app requires overlay permission to function
- Service runs in foreground to maintain touch interception
- Dead zones are stored in SharedPreferences as JSON
- Touch detection data is stored in memory only (not persisted)
- For best results, use with Samsung devices experiencing ghost touch issues

