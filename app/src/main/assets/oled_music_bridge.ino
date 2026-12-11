/*
 * OLED Music Bridge — Arduino Uno R3 Sketch
 * Target MCU: Arduino Uno R3 (ATmega328P + ATmega16U2 USB-to-Serial)
 * Display:    0.96-inch SSD1306 128x64 I2C OLED
 *
 * Wiring (Arduino Uno R3 -> SSD1306 I2C):
 *   VCC -> 5V (or 3.3V depending on your OLED module regulator)
 *   GND -> GND
 *   SDA -> A4
 *   SCL -> A5
 *
 * Required Libraries (Arduino IDE Library Manager):
 *   1. Adafruit SSD1306
 *   2. Adafruit GFX Library
 *
 * Serial Protocol (Newline-terminated, default 9600 baud):
 *   TRACK|<Title>|<Artist>|<DurationMs>|<PositionMs>|<Status>\n
 *   Example:
 *   TRACK|Midnight City|M83|243000|84000|PLAYING\n
 */

#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>

#define SCREEN_WIDTH 128
#define SCREEN_HEIGHT 64
#define OLED_RESET -1
#define OLED_I2C_ADDR 0x3C

#define SERIAL_BAUD 9600
#define RX_BUFFER_SIZE 220
#define TITLE_MAX_LEN 97
#define ARTIST_MAX_LEN 65
#define STATUS_MAX_LEN 16

// Timing constants (non-blocking)
const unsigned long PROGRESS_TICK_MS = 200UL;
const unsigned long SCROLL_TICK_MS = 45UL;
const unsigned long SCROLL_PAUSE_MS = 1200UL;
const unsigned long DISCONNECT_TIMEOUT_MS = 45000UL;

Adafruit_SSD1306 display(SCREEN_WIDTH, SCREEN_HEIGHT, &Wire, OLED_RESET);

// Incoming serial buffer
char rxBuffer[RX_BUFFER_SIZE];
uint16_t rxIndex = 0;

// Track state
char trackTitle[TITLE_MAX_LEN] = "Waiting for USB...";
char trackArtist[ARTIST_MAX_LEN] = "Connect phone OTG";
char trackStatus[STATUS_MAX_LEN] = "STOPPED";
unsigned long durationMs = 0UL;
unsigned long positionMs = 0UL;

bool hasReceivedPacket = false;
bool isTimedOut = false;

// Timers
unsigned long lastPacketMillis = 0UL;
unsigned long lastProgressMillis = 0UL;
unsigned long lastScrollMillis = 0UL;
unsigned long scrollPauseStartMillis = 0UL;

// Title marquee scrolling state
int16_t titleScrollOffset = 0;
int16_t titlePixelWidth = 0;
bool titleNeedsScroll = false;
bool titleScrollPaused = true;

// Artist marquee scrolling state
int16_t artistScrollOffset = 0;
int16_t artistPixelWidth = 0;
bool artistNeedsScroll = false;

bool needsRedraw = true;

void setup() {
  Serial.begin(SERIAL_BAUD);

  if (!display.begin(SSD1306_SWITCHCAPVCC, OLED_I2C_ADDR)) {
    // Retry once at alternate 0x3D address if module uses 0x3D
    if (!display.begin(SSD1306_SWITCHCAPVCC, 0x3D)) {
      for (;;) {
        delay(1000);
      }
    }
  }

  display.clearDisplay();
  display.setTextWrap(false);
  display.setTextColor(SSD1306_WHITE);

  renderBootSplash();
  lastPacketMillis = millis();
  lastProgressMillis = millis();
  lastScrollMillis = millis();

  // Notify Android host that Uno R3 finished bootloader & OLED init
  Serial.println(F("BRIDGE_READY"));
}

void loop() {
  unsigned long now = millis();

  // 1. Read incoming serial bytes without blocking
  readSerialStream(now);

  // 2. Smoothly advance elapsed position between 1-second Android updates
  if (hasReceivedPacket && !isTimedOut && strcmp(trackStatus, "PLAYING") == 0) {
    if (now - lastProgressMillis >= PROGRESS_TICK_MS) {
      unsigned long elapsed = now - lastProgressMillis;
      lastProgressMillis = now;
      positionMs += elapsed;
      if (durationMs > 0UL && positionMs > durationMs) {
        positionMs = durationMs;
      }
      needsRedraw = true;
    }
  } else {
    lastProgressMillis = now;
  }

  // 3. Detect stale / disconnected link if no packets arrive for DISCONNECT_TIMEOUT_MS
  if (hasReceivedPacket && !isTimedOut && (now - lastPacketMillis >= DISCONNECT_TIMEOUT_MS)) {
    isTimedOut = true;
    needsRedraw = true;
  }

  // 4. Non-blocking marquee scrolling for long titles & artist names
  if (titleNeedsScroll || artistNeedsScroll) {
    if (titleScrollPaused) {
      if (now - scrollPauseStartMillis >= SCROLL_PAUSE_MS) {
        titleScrollPaused = false;
        lastScrollMillis = now;
      }
    } else if (now - lastScrollMillis >= SCROLL_TICK_MS) {
      lastScrollMillis = now;

      if (titleNeedsScroll) {
        titleScrollOffset += 2;
        if (titleScrollOffset > titlePixelWidth + 24) {
          titleScrollOffset = 0;
          titleScrollPaused = true;
          scrollPauseStartMillis = now;
        }
      }

      if (artistNeedsScroll) {
        artistScrollOffset += 1;
        if (artistScrollOffset > artistPixelWidth + 20) {
          artistScrollOffset = 0;
        }
      }

      needsRedraw = true;
    }
  }

  // 5. Render OLED frame only when state changed
  if (needsRedraw) {
    needsRedraw = false;
    renderOledFrame();
  }
}

void readSerialStream(unsigned long now) {
  while (Serial.available() > 0) {
    char c = (char)Serial.read();
    if (c == '\r') {
      continue;
    }
    if (c == '\n') {
      rxBuffer[rxIndex] = '\0';
      if (rxIndex > 0) {
        parsePacket(rxBuffer, now);
      }
      rxIndex = 0;
    } else if (rxIndex < RX_BUFFER_SIZE - 1) {
      rxBuffer[rxIndex++] = c;
    } else {
      // Buffer overflow protection: reset for next newline
      rxIndex = 0;
    }
  }
}

void parsePacket(char* line, unsigned long now) {
  // Expected: TRACK|Title|Artist|DurationMs|PositionMs|Status
  char* fields[6] = {nullptr, nullptr, nullptr, nullptr, nullptr, nullptr};
  uint8_t fieldCount = 0;
  char* cursor = line;

  fields[fieldCount++] = cursor;
  while (*cursor != '\0' && fieldCount < 6) {
    if (*cursor == '|') {
      *cursor = '\0';
      fields[fieldCount++] = cursor + 1;
    }
    cursor++;
  }

  if (fieldCount < 6 || strcmp(fields[0], "TRACK") != 0) {
    return;
  }

  const char* newTitle = (fields[1] && fields[1][0] != '\0') ? fields[1] : "Unknown Track";
  const char* newArtist = (fields[2] && fields[2][0] != '\0') ? fields[2] : "Unknown Artist";
  unsigned long newDuration = strtoul(fields[3], nullptr, 10);
  unsigned long newPosition = strtoul(fields[4], nullptr, 10);
  const char* newStatus = (fields[5] && fields[5][0] != '\0') ? fields[5] : "STOPPED";

  bool titleChanged = strncmp(trackTitle, newTitle, TITLE_MAX_LEN - 1) != 0;
  bool artistChanged = strncmp(trackArtist, newArtist, ARTIST_MAX_LEN - 1) != 0;

  strncpy(trackTitle, newTitle, TITLE_MAX_LEN - 1);
  trackTitle[TITLE_MAX_LEN - 1] = '\0';

  strncpy(trackArtist, newArtist, ARTIST_MAX_LEN - 1);
  trackArtist[ARTIST_MAX_LEN - 1] = '\0';

  strncpy(trackStatus, newStatus, STATUS_MAX_LEN - 1);
  trackStatus[STATUS_MAX_LEN - 1] = '\0';

  durationMs = newDuration;
  positionMs = (durationMs > 0UL && newPosition > durationMs) ? durationMs : newPosition;

  if (titleChanged) {
    recomputeTitleScroll(now);
  }
  if (artistChanged) {
    recomputeArtistScroll();
  }

  hasReceivedPacket = true;
  isTimedOut = false;
  lastPacketMillis = now;
  lastProgressMillis = now;
  needsRedraw = true;
}

void recomputeTitleScroll(unsigned long now) {
  // Size 2 font = 12px per character
  titlePixelWidth = (int16_t)strlen(trackTitle) * 12;
  titleNeedsScroll = (titlePixelWidth > SCREEN_WIDTH - 2);
  titleScrollOffset = 0;
  titleScrollPaused = true;
  scrollPauseStartMillis = now;
}

void recomputeArtistScroll() {
  // Size 1 font = 6px per character
  artistPixelWidth = (int16_t)strlen(trackArtist) * 6;
  artistNeedsScroll = (artistPixelWidth > SCREEN_WIDTH - 2);
  artistScrollOffset = 0;
}

void renderBootSplash() {
  display.clearDisplay();
  display.setTextSize(1);
  display.setCursor(14, 14);
  display.print(F("OLED MUSIC BRIDGE"));
  display.drawFastHLine(14, 25, 100, SSD1306_WHITE);
  display.setCursor(16, 33);
  display.print(F("Arduino Uno R3"));
  display.setCursor(16, 45);
  display.print(F("Waiting for USB..."));
  display.display();
}

void renderOledFrame() {
  display.clearDisplay();

  if (!hasReceivedPacket || isTimedOut) {
    display.setTextSize(1);
    display.setCursor(0, 0);
    display.print(F("OLED MUSIC BRIDGE"));
    display.drawFastHLine(0, 10, SCREEN_WIDTH, SSD1306_WHITE);

    display.setCursor(0, 22);
    display.print(isTimedOut ? F("USB LINK IDLE") : F("READY FOR AUDIO"));
    display.setCursor(0, 36);
    display.print(F("Connect phone via OTG"));
    display.setCursor(0, 48);
    display.print(F("Baud: 9600 | I2C 0x3C"));
    display.display();
    return;
  }

  // 1. Header row: "NOW PLAYING" + state indicator
  display.setTextSize(1);
  display.setCursor(0, 1);
  if (strcmp(trackStatus, "PAUSED") == 0) {
    display.print(F("PAUSED"));
  } else if (strcmp(trackStatus, "STOPPED") == 0) {
    display.print(F("STOPPED"));
  } else {
    display.print(F("NOW PLAYING"));
  }

  // Play / Pause / Stop glyph on top-right
  drawStatusIcon(118, 1, trackStatus);
  display.drawFastHLine(0, 10, SCREEN_WIDTH, SSD1306_WHITE);

  // 2. Song title (Size 2 = 12x16 px) with smooth marquee scrolling
  display.setTextSize(2);
  if (titleNeedsScroll) {
    int16_t x = -titleScrollOffset;
    display.setCursor(x, 14);
    display.print(trackTitle);
    // Repeat copy after gap for continuous marquee
    display.setCursor(x + titlePixelWidth + 24, 14);
    display.print(trackTitle);
  } else {
    display.setCursor(0, 14);
    display.print(trackTitle);
  }

  // 3. Artist name (Size 1 = 6x8 px)
  display.setTextSize(1);
  if (artistNeedsScroll) {
    int16_t ax = -artistScrollOffset;
    display.setCursor(ax, 34);
    display.print(trackArtist);
    display.setCursor(ax + artistPixelWidth + 20, 34);
    display.print(trackArtist);
  } else {
    display.setCursor(0, 34);
    display.print(trackArtist);
  }

  // 4. Progress bar (y=46..52)
  display.drawRoundRect(0, 45, SCREEN_WIDTH, 7, 2, SSD1306_WHITE);
  if (durationMs > 0UL) {
    unsigned long fillPx = (positionMs * (SCREEN_WIDTH - 4)) / durationMs;
    if (fillPx > (unsigned long)(SCREEN_WIDTH - 4)) {
      fillPx = SCREEN_WIDTH - 4;
    }
    if (fillPx > 0UL) {
      display.fillRect(2, 47, (int16_t)fillPx, 3, SSD1306_WHITE);
    }
  }

  // 5. Elapsed (left) and Total Duration (right)
  char elapsedStr[10];
  char totalStr[10];
  formatTime(positionMs, elapsedStr, sizeof(elapsedStr));
  formatTime(durationMs, totalStr, sizeof(totalStr));

  display.setCursor(0, 56);
  display.print(elapsedStr);

  // Center play/pause label
  if (strcmp(trackStatus, "PLAYING") == 0) {
    display.setCursor(54, 56);
    display.print(F("PLAY"));
  } else if (strcmp(trackStatus, "PAUSED") == 0) {
    display.setCursor(52, 56);
    display.print(F("PAUSE"));
  } else {
    display.setCursor(52, 56);
    display.print(F("IDLE"));
  }

  int16_t totalWidth = (int16_t)strlen(totalStr) * 6;
  display.setCursor(SCREEN_WIDTH - totalWidth, 56);
  display.print(totalStr);

  display.display();
}

void drawStatusIcon(int16_t x, int16_t y, const char* status) {
  if (strcmp(status, "PLAYING") == 0) {
    display.fillTriangle(x, y, x, y + 6, x + 6, y + 3, SSD1306_WHITE);
  } else if (strcmp(status, "PAUSED") == 0) {
    display.fillRect(x, y, 2, 7, SSD1306_WHITE);
    display.fillRect(x + 4, y, 2, 7, SSD1306_WHITE);
  } else {
    display.fillRect(x, y + 1, 6, 6, SSD1306_WHITE);
  }
}

void formatTime(unsigned long ms, char* out, size_t outSize) {
  unsigned long totalSec = ms / 1000UL;
  unsigned long mins = totalSec / 60UL;
  unsigned long secs = totalSec % 60UL;
  if (mins >= 60UL) {
    unsigned long hrs = mins / 60UL;
    mins = mins % 60UL;
    snprintf(out, outSize, "%lu:%02lu:%02lu", hrs, mins, secs);
  } else {
    snprintf(out, outSize, "%02lu:%02lu", mins, secs);
  }
}
