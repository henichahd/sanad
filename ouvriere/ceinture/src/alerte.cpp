#include "alerte.h"
#include "config.h"
#include "journal.h"
#include "gps.h"
#include "posture.h"
#include "voix.h"
#include <Preferences.h>
#include <SPI.h>
#include <LoRa.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>

static bool loraOk = false;
static unsigned long dernierVie = 0, dernierBilan = 0;
static Preferences memoire;
static int numeroAlerte = 0;
static bool vue = false;
static bool fermeeRecue = false;
static char ligne[96];
static int nLigne = 0;
static unsigned long finBip = 0;
static bool bipActif = false;

static void transmettre(const char *message) {
  if (!loraOk) {
    journal(">>> LoRa absent, message non envoye : %s", message);
    return;
  }
  LoRa.beginPacket();
  LoRa.print(message);
  LoRa.endPacket();
  journal(">>> Envoye a la cheffe : %s", message);
}

static void ajouterPosition(char *message, size_t taille) {
  double lat, lon;
  size_t n = strlen(message);
  if (gpsPosition(lat, lon)) snprintf(message + n, taille - n, ";LAT=%.6f;LON=%.6f;FIX=1", lat, lon);
  else snprintf(message + n, taille - n, ";FIX=0");
}

void alerteInit() {
  memoire.begin("sanad", false);
  numeroAlerte = memoire.getInt("n", 0);
  SPI.begin(BROCHE_LORA_SCK, BROCHE_LORA_MISO, BROCHE_LORA_MOSI, BROCHE_LORA_NSS);
  LoRa.setPins(BROCHE_LORA_NSS, BROCHE_LORA_RST, BROCHE_LORA_DIO0);
  if (LoRa.begin(LORA_FREQ)) {
    LoRa.setSpreadingFactor(LORA_SF);
    LoRa.setSyncWord(LORA_SYNC);
    LoRa.enableCrc();
    loraOk = true;
    journal("LoRa pret (433 MHz, SF%d). Ouvriere n %d, derniere alerte N=%d\n", LORA_SF, ID_OUVRIERE, numeroAlerte);
  } else {
    journal(">>> LoRa : module non trouve. Verifier le cablage, l'antenne et le 3,3 V.\n");
  }
}

void alerteNouvelle() {
  numeroAlerte++;
  memoire.putInt("n", numeroAlerte);
  vue = false;
  fermeeRecue = false;
}

void alerteEnvoyer(const char *type) {
  char message[96];
  snprintf(message, sizeof(message), "ID=%d;TYPE=%s;N=%d", ID_OUVRIERE, type, numeroAlerte);
  if (strcmp(type, "FIN") != 0) ajouterPosition(message, sizeof(message));
  strncat(message, "\n", sizeof(message) - strlen(message) - 1);
  transmettre(message);
}

static int champN(const char *texte) {
  const char *n = strstr(texte, ";N=");
  return n ? atoi(n + 3) : -1;
}

static void traiterLigne(unsigned long t) {
  const char *id = strstr(ligne, "ID=");
  if (id == NULL || atoi(id + 3) != ID_OUVRIERE) return;
  int n = champN(ligne);
  bool pourCetteAlerte = (n == -1 || n == numeroAlerte);

  if (strstr(ligne, "CMD=BIP") != NULL) {
    finBip = t + DUREE_BIP_CHEFFE;
    bipActif = true;
    journal(">>> La cheffe fait sonner la balise (%lu s)\n", DUREE_BIP_CHEFFE / 1000);
  } else if (strstr(ligne, "CMD=VU") != NULL && pourCetteAlerte) {
    if (!vue) {
      vue = true;
      journal(">>> La cheffe a repondu \"J'y vais\"\n");
      voixDemander(14, PRIO_ALERTE);
    }
  } else if (strstr(ligne, "CMD=FERME") != NULL && pourCetteAlerte) {
    vue = true;
    fermeeRecue = true;
    journal(">>> La cheffe est arrivee : alerte fermee\n");
  }
}

static void ajouterCaractere(char c, unsigned long t) {
  if (c == '\n' || c == '\r') {
    if (nLigne > 0) {
      ligne[nLigne] = '\0';
      traiterLigne(t);
      nLigne = 0;
    }
  } else if (nLigne < (int)sizeof(ligne) - 1) {
    ligne[nLigne++] = c;
  }
}

void alerteLire(unsigned long t) {
  if (!loraOk) return;
  int taille = LoRa.parsePacket();
  if (taille == 0) return;
  while (LoRa.available()) ajouterCaractere((char)LoRa.read(), t);
  ajouterCaractere('\n', t);
}

// Heartbeat with position, and a short posture summary for the leader's app.
void alerteMettreAJour(unsigned long t) {
  char message[96];
  if (t - dernierVie >= PERIODE_VIE || dernierVie == 0) {
    dernierVie = t;
    snprintf(message, sizeof(message), "ID=%d;TYPE=VIE;ETAT=%s", ID_OUVRIERE,
             postureAuDelaLimite(t) ? "PENCHEE" : "OK");
    ajouterPosition(message, sizeof(message));
    strncat(message, "\n", sizeof(message) - strlen(message) - 1);
    transmettre(message);
  }
  if (postureCalibree() && t - dernierBilan >= PERIODE_BILAN) {
    dernierBilan = t;
    snprintf(message, sizeof(message), "ID=%d;TYPE=BILAN;M30=%d;M60=%d;FLEX=%d\n", ID_OUVRIERE,
             (int)postureMinutes30(), (int)postureMinutes60(), postureFlexions());
    transmettre(message);
  }
}

bool alerteBipEnCours(unsigned long t) {
  if (bipActif && (long)(t - finBip) >= 0) bipActif = false;
  return bipActif;
}

bool alerteVue() { return vue; }

bool alerteFermeeParCheffe() {
  if (!fermeeRecue) return false;
  fermeeRecue = false;
  return true;
}
