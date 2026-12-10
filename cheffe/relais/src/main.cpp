// Sanad team-leader relay.
// Belt --LoRa--> relay --BLE--> leader's phone, and back (VU / FERME / BIP commands).
// A line typed in the serial monitor starting with "ID=" is handled as if it came from a belt.

#include <Arduino.h>
#include <NimBLEDevice.h>
#include <SPI.h>
#include <LoRa.h>
#include "config.h"

String champ(const String& msg, const char* cle) {
  String motif = String(cle) + "=";
  int debut = 0;
  while (debut < (int)msg.length()) {
    int fin = msg.indexOf(';', debut);
    if (fin < 0) fin = msg.length();
    String morceau = msg.substring(debut, fin);
    morceau.trim();
    if (morceau.startsWith(motif)) return morceau.substring(motif.length());
    debut = fin + 1;
  }
  return "";
}

// ---------------- Bluetooth LE ----------------
NimBLECharacteristic* caracTx = nullptr;
volatile bool telephoneConnecte = false;
volatile bool envoyerStatut = false;
QueueHandle_t fileTelephone;
const int TAILLE_LIGNE = 128;

class RappelsServeur : public NimBLEServerCallbacks {
  void onConnect(NimBLEServer* serveur) override {
    telephoneConnecte = true;
  }
  void onDisconnect(NimBLEServer* serveur) override {
    telephoneConnecte = false;
    NimBLEDevice::startAdvertising();
  }
};

class RappelsTx : public NimBLECharacteristicCallbacks {
  void onSubscribe(NimBLECharacteristic* c, ble_gap_conn_desc* desc, uint16_t valeur) override {
    if (valeur > 0) envoyerStatut = true;
  }
};

class RappelsRx : public NimBLECharacteristicCallbacks {
  std::string tampon;
  void onWrite(NimBLECharacteristic* c) override {
    tampon += c->getValue();
    size_t pos;
    while ((pos = tampon.find('\n')) != std::string::npos) {
      std::string ligne = tampon.substr(0, pos);
      tampon.erase(0, pos + 1);
      char copie[TAILLE_LIGNE];
      strncpy(copie, ligne.c_str(), TAILLE_LIGNE - 1);
      copie[TAILLE_LIGNE - 1] = 0;
      xQueueSend(fileTelephone, copie, 0);
    }
    if (tampon.size() > 512) tampon.clear();
  }
};

void demarrerBle() {
  NimBLEDevice::init(NOM_BLE);
  NimBLEServer* serveur = NimBLEDevice::createServer();
  serveur->setCallbacks(new RappelsServeur());
  NimBLEService* service = serveur->createService(UUID_SERVICE);
  caracTx = service->createCharacteristic(UUID_TX, NIMBLE_PROPERTY::NOTIFY);
  caracTx->setCallbacks(new RappelsTx());
  NimBLECharacteristic* rx = service->createCharacteristic(
      UUID_RX, NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR);
  rx->setCallbacks(new RappelsRx());
  service->start();

  // Service UUID in the advertisement, name in the scan response (both together exceed 31 bytes).
  NimBLEAdvertising* annonce = NimBLEDevice::getAdvertising();
  NimBLEAdvertisementData donnees;
  donnees.setFlags(0x06);
  donnees.setCompleteServices(NimBLEUUID(UUID_SERVICE));
  NimBLEAdvertisementData reponse;
  reponse.setName(NOM_BLE);
  annonce->setAdvertisementData(donnees);
  annonce->setScanResponseData(reponse);
  annonce->start();
}

// Lines are sent in 20-byte chunks, a size every phone accepts.
void versTelephone(const String& ligne) {
  Serial.println("[-> TEL] " + ligne + (telephoneConnecte ? "" : "   (telephone non connecte)"));
  if (!telephoneConnecte || caracTx == nullptr) return;
  String s = ligne + "\n";
  for (int i = 0; i < (int)s.length(); i += 20) {
    int n = min(20, (int)s.length() - i);
    caracTx->setValue((const uint8_t*)s.c_str() + i, n);
    caracTx->notify();
    delay(8);
  }
}

// ---------------- Open alerts (up to 4 at once) ----------------
struct Suivi {
  bool actif = false;
  int id = 0;
  int n = 0;
  String type;
  uint32_t recueA = 0;
  bool recuParTel = false;
  bool vue = false;
};
const int NB_SUIVIS = 4;
Suivi suivis[NB_SUIVIS];

// Recently closed alerts, to ignore late repeats.
const int NB_FERMEES = 8;
int fermeesId[NB_FERMEES], fermeesN[NB_FERMEES];
int prochaineFermee = 0;

bool dejaFermee(int id, int n) {
  for (int i = 0; i < NB_FERMEES; i++)
    if (fermeesId[i] == id && fermeesN[i] == n) return true;
  return false;
}

void noterFermee(int id, int n) {
  fermeesId[prochaineFermee] = id;
  fermeesN[prochaineFermee] = n;
  prochaineFermee = (prochaineFermee + 1) % NB_FERMEES;
}

Suivi* trouverSuivi(int id, int n) {
  for (int i = 0; i < NB_SUIVIS; i++)
    if (suivis[i].actif && suivis[i].id == id && suivis[i].n == n) return &suivis[i];
  return nullptr;
}

Suivi* suiviDeOuvriere(int id) {
  for (int i = 0; i < NB_SUIVIS; i++)
    if (suivis[i].actif && suivis[i].id == id) return &suivis[i];
  return nullptr;
}

// Free slot, otherwise the oldest acknowledged alert, otherwise the oldest one.
Suivi* nouvellePlace() {
  Suivi* choix = nullptr;
  for (int i = 0; i < NB_SUIVIS; i++)
    if (!suivis[i].actif) return &suivis[i];
  for (int i = 0; i < NB_SUIVIS; i++)
    if (suivis[i].vue && (choix == nullptr || suivis[i].recueA < choix->recueA)) choix = &suivis[i];
  if (choix) return choix;
  choix = &suivis[0];
  for (int i = 1; i < NB_SUIVIS; i++)
    if (suivis[i].recueA < choix->recueA) choix = &suivis[i];
  return choix;
}

// ---------------- LoRa ----------------
bool loraOk = false;

void versOuvriere(const String& msg) {
  Serial.println("[-> OUVRIERE] " + msg);
  if (!loraOk) return;
  LoRa.beginPacket();
  LoRa.print(msg);
  LoRa.endPacket();
}

void traiterOuvriere(const String& msg) {
  if (!msg.startsWith("ID=")) return;
  int id = champ(msg, "ID").toInt();
  int n = champ(msg, "N").toInt();
  String type = champ(msg, "TYPE");

  if (type == "CHUTE" || type == "SOS") {
    if (dejaFermee(id, n)) return;
    if (trouverSuivi(id, n) == nullptr) {
      Suivi* s = nouvellePlace();
      *s = Suivi();
      s->actif = true;
      s->id = id;
      s->n = n;
      s->type = type;
      s->recueA = millis();
    }
  } else if (type == "FIN") {
    Suivi* s = suiviDeOuvriere(id);
    if (s) {
      s->actif = false;
      noterFermee(id, s->n);
    }
  }
  versTelephone(msg);
}

void traiterTelephone(const String& msg) {
  Serial.println("[<- TEL] " + msg);
  String cmd = champ(msg, "CMD");
  int id = champ(msg, "ID").toInt();
  int n = champ(msg, "N").toInt();

  Suivi* s = trouverSuivi(id, n);
  if (cmd == "RECU") {
    if (s) s->recuParTel = true;
    return;
  }
  if (cmd == "VU" && s) s->vue = true;
  if (cmd == "FERME") {
    if (s) s->actif = false;
    noterFermee(id, n);
  }
  if (cmd == "VU" || cmd == "FERME" || cmd == "BIP") versOuvriere(msg);
}

void demarrerLora() {
  SPI.begin(LORA_SCK, LORA_MISO, LORA_MOSI, LORA_NSS);
  LoRa.setPins(LORA_NSS, LORA_RST, LORA_DIO0);
  if (!LoRa.begin(LORA_FREQ)) {
    Serial.println("[LoRa] ERREUR : module non trouve. Verifier le cablage et l'antenne.");
    return;
  }
  LoRa.setSpreadingFactor(LORA_SF);
  LoRa.setSyncWord(LORA_SYNC);
  LoRa.enableCrc();
  loraOk = true;
  Serial.println("[LoRa] Pret");
}

void lireLora() {
  if (!loraOk) return;
  int taille = LoRa.parsePacket();
  if (taille == 0) return;
  String msg;
  while (LoRa.available()) msg += (char)LoRa.read();
  Serial.println("[<- LoRa] " + msg + "   (RSSI " + String(LoRa.packetRssi()) + " dBm)");
  traiterOuvriere(msg);
}

// ---------------- Backup buzzer and button ----------------
bool etatBuzzer = false;
void buzzer(bool on) {
  if (on == etatBuzzer) return;
  etatBuzzer = on;
#if BUZZER_ACTIF
  digitalWrite(BROCHE_BUZZER, on ? HIGH : LOW);
#else
  if (on) tone(BROCHE_BUZZER, 2000);
  else noTone(BROCHE_BUZZER);
#endif
}

void boucleBuzzer() {
  bool sonner = false;
  for (int i = 0; i < NB_SUIVIS; i++) {
    Suivi& s = suivis[i];
    if (!s.actif || s.vue) continue;
    uint32_t ecoule = millis() - s.recueA;
    if (!s.recuParTel && ecoule > DELAI_RECU_MS) sonner = true;
    if (ecoule > DELAI_VU_MS) sonner = true;
  }
  buzzer(sonner && (millis() % 400 < 200));
}

// First press: "on my way" for the oldest unanswered alert. Second press: close it.
bool boutonAvant = false;
uint32_t dernierAppui = 0;
void boucleBouton() {
  bool appuye = digitalRead(BROCHE_BOUTON) == LOW;
  if (appuye && !boutonAvant && millis() - dernierAppui > 300) {
    dernierAppui = millis();
    Suivi* cible = nullptr;
    for (int i = 0; i < NB_SUIVIS; i++)
      if (suivis[i].actif && !suivis[i].vue && (!cible || suivis[i].recueA < cible->recueA)) cible = &suivis[i];
    if (cible) {
      cible->vue = true;
      versOuvriere("ID=" + String(cible->id) + ";CMD=VU;N=" + String(cible->n));
      versTelephone("ID=" + String(cible->id) + ";TYPE=VU_RELAIS;N=" + String(cible->n));
    } else {
      for (int i = 0; i < NB_SUIVIS; i++)
        if (suivis[i].actif && (!cible || suivis[i].recueA < cible->recueA)) cible = &suivis[i];
      if (cible) {
        cible->actif = false;
        noterFermee(cible->id, cible->n);
        versOuvriere("ID=" + String(cible->id) + ";CMD=FERME;N=" + String(cible->n));
        versTelephone("ID=" + String(cible->id) + ";TYPE=FERME_RELAIS;N=" + String(cible->n));
      }
    }
  }
  boutonAvant = appuye;
}

// ---------------- Serial monitor ----------------
String tamponSerie;
void lireSerie() {
  while (Serial.available()) {
    char c = Serial.read();
    if (c == '\r') continue;
    if (c == '\n') {
      tamponSerie.trim();
      if (tamponSerie.startsWith("ID=")) traiterOuvriere(tamponSerie);
      tamponSerie = "";
    } else if (tamponSerie.length() < 200) {
      tamponSerie += c;
    }
  }
}

void setup() {
  Serial.begin(115200);
  delay(300);
  pinMode(BROCHE_BUZZER, OUTPUT);
  digitalWrite(BROCHE_BUZZER, LOW);
  pinMode(BROCHE_BOUTON, INPUT_PULLUP);
  fileTelephone = xQueueCreate(10, TAILLE_LIGNE);
  for (int i = 0; i < NB_FERMEES; i++) fermeesId[i] = fermeesN[i] = -1;

  Serial.println();
  Serial.println("Sanad - " VERSION_RELAIS);
  demarrerLora();
  demarrerBle();
  Serial.println("[BLE] En attente du telephone (" NOM_BLE ")");
}

void loop() {
  lireSerie();
  lireLora();

  char ligne[TAILLE_LIGNE];
  while (xQueueReceive(fileTelephone, ligne, 0) == pdTRUE) traiterTelephone(String(ligne));

  // When the phone (re)subscribes, send the relay status and every open alert again.
  if (envoyerStatut) {
    envoyerStatut = false;
    delay(200);
    versTelephone(String("RELAIS;LORA=") + (loraOk ? "1" : "0") + ";V=" VERSION_RELAIS);
    for (int i = 0; i < NB_SUIVIS; i++) {
      Suivi& s = suivis[i];
      if (s.actif) versTelephone("ID=" + String(s.id) + ";TYPE=" + s.type + ";N=" + String(s.n));
    }
  }

  boucleBuzzer();
  boucleBouton();
  delay(5);
}
