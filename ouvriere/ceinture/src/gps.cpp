#include "gps.h"
#include "config.h"
#include "journal.h"
#include <TinyGPSPlus.h>

static HardwareSerial serieGps(1);
static TinyGPSPlus gps;
static bool fixAnnonce = false;

void gpsInit() {
  serieGps.begin(GPS_BAUD, SERIAL_8N1, BROCHE_GPS_RX, -1);
  journal("GPS : TX du NEO-6M sur GPIO %d\n", BROCHE_GPS_RX);
}

void gpsLire() {
  while (serieGps.available()) gps.encode(serieGps.read());
  if (!fixAnnonce && gps.location.isValid()) {
    fixAnnonce = true;
    journal(">>> GPS : premiere position trouvee (%d satellites)\n", (int)gps.satellites.value());
  }
}

bool gpsPosition(double &lat, double &lon) {
  if (!gps.location.isValid() || gps.location.age() > GPS_AGE_MAX) return false;
  lat = gps.location.lat();
  lon = gps.location.lng();
  return true;
}
