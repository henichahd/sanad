// Sanad worker belt: posture coaching, fall detection, SOS button and LoRa alerts to the team leader.
// Button: short = answer / confirm, double = recalibrate, long (3 s) = SOS.
// Serial command: g = start the fall sequence (used for demos).

#include <Arduino.h>
#include "config.h"
#include "journal.h"
#include "capteur.h"
#include "posture.h"
#include "voix.h"
#include "bouton.h"
#include "led.h"
#include "chute.h"
#include "alerte.h"
#include "gps.h"

static bool urgence = false;
static unsigned long dernierEnvoiSOS = 0;
static unsigned long prochaineMesure = 0;

static void lireCommandes(unsigned long t) {
  while (Serial.available()) {
    char c = Serial.read();
    if (c == 'g') chuteSimuler(t);
  }
}

static void gererBouton(EvenementBouton ev, unsigned long t) {
  if (ev == BTN_AUCUN) return;
  if (ev == BTN_LONG) {
    if (!urgence) {
      urgence = true;
      chuteReinitialiser();
      journal(">>> URGENCE declenchee (appui long)\n");
      voixDemander(14, PRIO_ALERTE);
      alerteNouvelle();
      alerteEnvoyer("SOS");
      dernierEnvoiSOS = t;
    }
    return;
  }
  if (ev == BTN_COURT) {
    if (urgence) {
      urgence = false;
      journal(">>> Urgence annulee\n");
      voixDemander(13, PRIO_ALERTE);
      alerteEnvoyer("FIN");
    } else if (!chuteReponseBouton() && postureEnCalibration()) {
      postureAppuiCalibration(t);
    }
    return;
  }
  if (ev == BTN_DOUBLE && !urgence) {
    journal(">>> Double appui : recalibration\n");
    postureDemarrerCalibration(t);
  }
}

void setup() {
  Serial.begin(115200);
  delay(1000);
  journal("\n=== Sanad : ceinture de l'ouvriere n %d ===\n", ID_OUVRIERE);
  journal("Mode %s, 50 mesures par seconde\n", MODE_DEMO ? "DEMO" : "REEL");

  ledInit();
  boutonInit();
  voixInit();
  chuteInit();
  alerteInit();
  gpsInit();
  capteurInit();

  unsigned long t = millis();
  voixDemander(1, PRIO_GUIDE);
  postureDemarrerCalibration(t);
  prochaineMesure = t;
}

void loop() {
  unsigned long t = millis();

  lireCommandes(t);
  gpsLire();
  alerteLire(t);
  if (alerteFermeeParCheffe()) {
    urgence = false;
    chuteReinitialiser();
  }
  gererBouton(boutonLire(t), t);

  // Sensor sampling at 50 Hz.
  if ((long)(t - prochaineMesure) >= 0) {
    prochaineMesure += PERIODE_MS;
    if ((long)(t - prochaineMesure) > 200) prochaineMesure = t + PERIODE_MS;

    V3 acc, gyr;
    if (capteurLire(acc, gyr, t)) {
      if (capteurVientDeRevenir()) postureReinitialiserFiltre(acc);
      chuteMettreAJour(acc, gyr, t);
      bool alerte = urgence || chuteAlerteActive();
      voixModeAlerte(alerte);
      postureMettreAJour(acc, gyr, t, !alerte);
    }
  }

  chuteGererTemps(t);
  // SOS is repeated every 10 s until the leader answers "on my way".
  if (urgence && !alerteVue() && t - dernierEnvoiSOS >= RENVOI_ALERTE) {
    dernierEnvoiSOS = t;
    alerteEnvoyer("SOS");
  }
  bool alerte = urgence || chuteAlerteActive();
  voixMettreAJour(t);
  alerteMettreAJour(t);

  EtatAffichage etat;
  if (capteurEnDefaut()) etat = AFF_DEFAUT_CAPTEUR;
  else if (alerte) etat = AFF_URGENCE;
  else if (postureEnCalibration() || !postureCalibree()) etat = AFF_CALIBRATION;
  else etat = AFF_POSTURE;
  ledMettreAJour(etat, postureZone(), t);
}
