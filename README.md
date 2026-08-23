# Miu Phone — Android Companion & Sensor Controller App 📱🤖

![Android](https://img.shields.io/badge/Platform-Android-green?logo=android)
![Kotlin](https://img.shields.io/badge/Language-Kotlin-purple?logo=kotlin)
![CameraX](https://img.shields.io/badge/Camera-CameraX-blue)
![WearOS](https://img.shields.io/badge/Sync-WearOS%20DataLayer-orange)

<p align="center">
  <img src="preview.jpg" alt="Miu Phone Preview" width="100%" />
</p>

An interactive Android companion app for the **Miu Robot Ecosystem**. Integrates phone hardware sensors (gyroscope, accelerometer, microphone, camera, telephony) directly into the robot's physical behaviors in real time.

---

## 🌟 Key Features

### 🎮 Motion & Sensor Control
- **Dynamic Tilt Navigation**: Reads device rotation vector (pitch/roll) and streams continuous orientation updates directly to Miu.
- **Physical Food Pouring Gesture**: Tilting the phone downwards (pitch > 65°) mimics pouring a bowl of food, triggering haptic feedback and sending a feeding event (`/api/feed`) to Miu.
- **D&D Magic Dice Roll (Shake Detection)**: Shaking the device triggers a multi-die roll ($D_4, D_6, D_8, D_{10}, D_{12}, D_{20}, D_{100}$). Miu physically shakes during the roll, reacts to critical hits ($D_{20} = 20$) or critical fails ($D_{20} = 1$), and prints the results onto the OLED screen.

### 📸 AR Camera & Remote Shutter
- Built on **CameraX** with front/rear camera toggling.
- **Touch-to-Snap**: Touching Miu's physical head touch sensor remotely triggers the phone's camera shutter and saves photos directly to `Pictures/Miu`.

### 🪩 Party Mode (Audio Beat Sync)
- Captures microphone audio in real time and analyzes signal RMS energy.
- Automatically synchronizes Miu's dance and head-bobbing motions with musical beats.

### 🗣️ Turkish Voice Assistant
- Integrated with `SpeechRecognizer` for natural speech interaction.
- Supported voice commands: *"dans et"*, *"beni seviyor musun"*, *"yemek ye"*, *"ekrana [mesaj] yazdır"*, *"dur/yeter"*.

### 📞 Telephony Integration
- Listens for incoming phone calls: Miu automatically dances during incoming rings and rests when the call finishes.

### ⌚ Wear OS Bi-Directional Sync
- Connects to `miu-watch` via Google Play Services Wearable Data Layer API for synchronized wearable commands.

---

## 🛠️ Build & Installation

### Requirements
- **Android Studio Ladybug (or newer)**
- **Android SDK API 34+**
- **JDK 17**

### Building APK via Terminal
```bash
# Clone the repository
git clone https://github.com/hsyna/miu-phone.git
cd miu-phone

# Build Debug APK
./gradlew assembleDebug

# The generated APK will be at:
# app/build/outputs/apk/debug/app-debug.apk
```

---

## 📋 Required Permissions

| Permission | Purpose |
| :--- | :--- |
| `CAMERA` | AR Camera Mode and remote photo capture |
| `RECORD_AUDIO` | Party mode beat detection and voice commands |
| `READ_PHONE_STATE` | Call state detection for ring animation |
| `INTERNET` & `ACCESS_NETWORK_STATE` | HTTP communication with Miu Robot |

---

## 📄 License

Distributed under the [MIT License](LICENSE).
