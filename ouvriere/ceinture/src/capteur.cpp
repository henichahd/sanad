#include "capteur.h"
#include <Wire.h>
#include "config.h"
#include "journal.h"

static const uint8_t MPU_ADRESSE = 0x68;
// Ranges: +-16 g and +-2000 deg/s (fast enough for falls).
static const float G_PAR_BIT = 1.0f / 2048.0f;
static const float DPS_PAR_BIT = 1.0f / 16.4f;

static int lecturesRatees = 0;
static bool enDefaut = false;
static bool vientDeRevenir = false;
static unsigned long dernierEssaiReveil = 0;

static void ecrireRegistre(uint8_t registre, uint8_t valeur) {
  Wire.beginTransmission(MPU_ADRESSE);
  Wire.write(registre);
  Wire.write(valeur);
  Wire.endTransmission();
}

static bool configurer() {
  Wire.beginTransmission(MPU_ADRESSE);
  if (Wire.endTransmission() != 0) return false;
  ecrireRegistre(0x6B, 0x00);
  ecrireRegistre(0x1C, 0x18);
  ecrireRegistre(0x1B, 0x18);
  ecrireRegistre(0x1A, 0x03);
  return true;
}

bool capteurInit() {
  Wire.begin(BROCHE_SDA, BROCHE_SCL);
  Wire.setClock(100000);
  bool ok = configurer();
  delay(100);
  if (!ok) {
    enDefaut = true;
    journal(">>> MPU6050 introuvable : verifier SDA (21), SCL (22), VCC et GND\n");
  }
  return ok;
}

// A freshly reset MPU6050 returns all zeros: treated as a failed read.
static bool lireBrut(V3 &acc, V3 &gyr) {
  Wire.beginTransmission(MPU_ADRESSE);
  Wire.write(0x3B);
  if (Wire.endTransmission(false) != 0) return false;
  if (Wire.requestFrom((int)MPU_ADRESSE, 14) != 14) return false;
  int16_t b[7];
  bool toutAZero = true;
  for (int i = 0; i < 7; i++) {
    uint8_t haut = Wire.read();
    uint8_t bas = Wire.read();
    b[i] = (int16_t)((haut << 8) | bas);
    if (i != 3 && b[i] != 0) toutAZero = false;
  }
  if (toutAZero) return false;
  acc = v3(b[0] * G_PAR_BIT, b[1] * G_PAR_BIT, b[2] * G_PAR_BIT);
  gyr = v3(b[4] * DPS_PAR_BIT, b[5] * DPS_PAR_BIT, b[6] * DPS_PAR_BIT);
  return true;
}

bool capteurLire(V3 &acc, V3 &gyr, unsigned long t) {
  if (lireBrut(acc, gyr)) {
    lecturesRatees = 0;
    if (enDefaut) {
      enDefaut = false;
      vientDeRevenir = true;
      journal(">>> Capteur de nouveau OK\n");
    }
    return true;
  }
  if (++lecturesRatees >= ERREURS_MAX && !enDefaut) {
    enDefaut = true;
    journal(">>> CAPTEUR EN DEFAUT : verifier les fils du MPU6050\n");
  }
  if (enDefaut && t - dernierEssaiReveil >= 1000) {
    dernierEssaiReveil = t;
    configurer();
  }
  return false;
}

bool capteurEnDefaut() { return enDefaut; }

bool capteurVientDeRevenir() {
  bool r = vientDeRevenir;
  vientDeRevenir = false;
  return r;
}
