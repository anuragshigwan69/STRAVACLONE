# Stravana — Activity Tracker & Dynamic Social Segment Leaderboard

A high-performance **Strava-inspired** Android app backed by **Firebase Cloud Firestore** for dynamic cloud persistence and real-time social networking with friends. Tracks running, walking, and cycling activities with real-time GPS mapping and ranks users on segment leaderboards using a **custom Max-Heap / Priority Queue**.

---

## What's New: Iconic Pune Segments, Onboarding & Real Biometrics

- **Iconic Pune Athletic Segments ([SeedData.java](app/src/main/java/com/example/stravana/data/SeedData.java))**:
  - 🚴🔥 **Sinhagad Ghat Summit Climb** — *Sinhagad Ghat Road, Pune* (Cycling · 4.50 km)
  - 🏃🌲 **Vetal Tekdi Trail Sprint** — *ARAI Hills & Vetal Tekdi, Pune* (Running · 2.10 km)
  - 🚶🌅 **Khadakwasla Lakeside Stride** — *Khadakwasla Dam Promenade, Pune* (Walking · 1.60 km)
  - 🏃💨 **FC Road Fast 1K** — *Fergusson College Road, Shivajinagar, Pune* (Running · 1.00 km)
  - 🚴⚡ **Bopdev Ghat King of the Hill** — *Bopdev Ghat Pass, Saswad-Pune Road* (Cycling · 3.80 km)
- **High-Energy Athlete Onboarding & Login ([LoginActivity.java](app/src/main/java/com/example/stravana/ui/LoginActivity.java))**:
  - Full Name (clean placeholder, zero hints)
  - Athlete Biometrics: **Age**, **Height (cm)**, **Weight (kg)**, and real-time **BMI Index**
  - Primary Discipline preference (Running / Cycling / Walking)
- **Zero Fake Data & 100% Real User Sync**:
  - All mock data (Maya Chen, Diego Ramos, etc.) has been completely purged.
  - Segments start clean with 0 attempts until real users run them.
  - Leaderboards rank only real athlete times live in Cloud Firestore using the custom **Max-Heap**.
- **Personal Profile ("You" Tab)**:
  - Displays your verified athlete card with your **Age**, **Height**, **Weight**, **BMI category**, and personal lifetime totals.
  - Tap **Edit** or **Switch Athlete** to manage your identity.

---

## Features

| Feature | Description |
|---------|-------------|
| **Athlete Onboarding** | High-energy login page with Age, Height, Weight, and BMI tracking |
| **Social Activity Feed** | Real-time Strava-style feed of friends' workouts with live kudos and stats |
| **Dynamic Cloud DB** | Google Firebase Cloud Firestore with automatic cloud synchronization |
| **Pune Segments** | Iconic Pune routes with real-time Course Records (KOM/QOM) |
| **Activity Tracking** | Record Running, Walking, and Cycling with live distance, duration, and pace |
| **GPS Mapping** | Real-time route plotted on GPU-accelerated vector map (via MapLibre Native + OpenFreeMap — no API key needed) |
| **Segment Leaderboard** | Live cloud leaderboard ranked with a custom Max-Heap (O(log n) insert, O(1) peek) |
| **Activity History** | View your past activities with lifetime distance and duration totals |

---

## Data Structure Highlights

The leaderboard uses a **Max-Heap** (1-indexed array-backed binary heap) that stores `LeaderboardEntry` objects sorted by fastest time:

| Operation | Time Complexity |
|-----------|----------------|
| `insert` | O(log n) |
| `peek` (fastest time) | O(1) |
| `poll` (extract fastest) | O(log n) |
| `topK` | O(k log n) |
| `heapify` (Floyd's) | O(n) |
| `heapSort` | O(n log n) |

Key files:
- [`MaxHeap.java`](app/src/main/java/com/example/stravana/datastructures/MaxHeap.java) — Generic heap implementation
- [`LeaderboardEngine.java`](app/src/main/java/com/example/stravana/datastructures/LeaderboardEngine.java) — Wraps MaxHeap for leaderboard operations
- [`FirebaseRepository.java`](app/src/main/java/com/example/stravana/data/FirebaseRepository.java) — Real-time Firestore sync & social engine

---

## Prerequisites

| Requirement | Version |
|-------------|---------|
| **Android Studio** | Ladybug or newer |
| **JDK** | 17 (bundled with Android Studio JBR) |
| **Android SDK** | API 34 (compileSdk) |
| **Min SDK** | API 24 (Android 7.0) |

---

## Build & Test

```bash
# Run unit tests (verifies MaxHeap & data structure algorithms)
./gradlew testDebugUnitTest

# Assemble debug APK
./gradlew assembleDebug
```

## Firebase setup

The real `app/google-services.json` is **not** committed (it contains your Firebase API key).
To build the app:

1. Create a Firebase project and add an Android app with package name `com.example.stravana`.
2. Download `google-services.json` from the Firebase console and place it at `app/google-services.json`
   (see `app/google-services.json.example` for the expected format).
3. Enable **Authentication** and **Cloud Firestore** in the Firebase console.
4. Copy `local.properties.example` to `local.properties` and set your Android SDK path.
