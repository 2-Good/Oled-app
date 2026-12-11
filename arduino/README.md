# OLED Music Bridge — Hardware & Installation Guide

## Hardware Setup (Arduino Uno R3 + 0.96" SSD1306 I2C OLED)

| SSD1306 OLED Pin | Arduino Uno R3 Pin |
| --- | --- |
| `VCC` | `5V` (or `3.3V` depending on module) |
| `GND` | `GND` |
| `SDA` | `A4` |
| `SCL` | `A5` |

## 1. Flash the Arduino Uno R3
1. Open Arduino IDE and install via **Library Manager**:
   - **Adafruit SSD1306**
   - **Adafruit GFX Library**
2. Open `arduino/oled_music_bridge/oled_music_bridge.ino`.
3. Select **Board: Arduino Uno** and the Uno's serial port.
4. Click **Upload**. Once flashed, the OLED displays `OLED MUSIC BRIDGE / Waiting for USB...`.

## 2. Install & Configure on Realme Narzo N53 (Android 15)
1. Install the compiled APK (`app-debug.apk` or release APK).
2. On Realme Narzo N53, open **Settings > Additional Settings > OTG connection** and turn **OTG connection ON** (ColorOS/Realme UI disables USB OTG power after 10 minutes of inactivity).
3. Open **OLED Music Bridge** and tap **Enable Notification Access** to grant `OLED Music Bridge Media Reader` permission so Android allows reading active `MediaSession` metadata.
4. Plug the Arduino Uno R3 into the Narzo N53 using a USB OTG adapter and accept the Android USB permission prompt.
5. Play music in any Android music player (or enable **Hardware Test Mode** on the Dashboard to verify scrolling titles, special characters, pause/resume, and progress updates).
