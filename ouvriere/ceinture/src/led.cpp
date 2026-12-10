#include "led.h"
#include "config.h"
#include "alerte.h"

// Green / orange / red for posture, blinking red during an alert, purple if the sensor fails.
// The buzzer beeps whenever the leader rings the belt, with or without an alert.
static void couleur(uint8_t r, uint8_t g, uint8_t b) {
#if ANODE_COMMUNE
  r = 255 - r; g = 255 - g; b = 255 - b;
#endif
  analogWrite(BROCHE_LED_R, r);
  analogWrite(BROCHE_LED_G, g);
  analogWrite(BROCHE_LED_B, b);
}

static void buzzer(bool allume) {
  digitalWrite(BROCHE_BUZZER, (BUZZER_ACTIF && allume) ? HIGH : LOW);
}

void ledInit() {
  pinMode(BROCHE_LED_R, OUTPUT);
  pinMode(BROCHE_LED_G, OUTPUT);
  pinMode(BROCHE_LED_B, OUTPUT);
  pinMode(BROCHE_BUZZER, OUTPUT);
  buzzer(false);
  couleur(0, 0, 0);
}

void ledMettreAJour(EtatAffichage etat, int zone, unsigned long t) {
  bool clignote = (t / 250) % 2 == 0;
  buzzer(clignote && alerteBipEnCours(t));
  switch (etat) {
    case AFF_DEFAUT_CAPTEUR:
      if (clignote) couleur(180, 0, 255); else couleur(0, 0, 0);
      break;
    case AFF_URGENCE:
      if (clignote) couleur(255, 0, 0); else couleur(0, 0, 0);
      break;
    case AFF_CALIBRATION:
      if ((t / 500) % 2 == 0) couleur(0, 0, 255); else couleur(0, 0, 0);
      break;
    case AFF_POSTURE:
    default:
      if (zone == 0) couleur(0, INTENSITE_VERT, 0);
      else if (zone == 1) couleur(255, VERT_DANS_ORANGE, 0);
      else couleur(255, 0, 0);
      break;
  }
}
