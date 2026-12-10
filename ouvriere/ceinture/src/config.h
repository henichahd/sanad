// Sanad worker belt: pins, thresholds and timings.
#pragma once
#include <Arduino.h>

#define AVEC_DFPLAYER 1
#define ANODE_COMMUNE 0

const uint8_t BROCHE_BOUTON  = 4;
const uint8_t BROCHE_BUZZER  = 25;
const uint8_t BROCHE_LED_R   = 13;
const uint8_t BROCHE_LED_G   = 14;
const uint8_t BROCHE_LED_B   = 33;
const uint8_t BROCHE_SDA     = 21;
const uint8_t BROCHE_SCL     = 22;
const uint8_t BROCHE_DF_RX   = 16;
const uint8_t BROCHE_DF_TX   = 17;
const uint8_t BROCHE_DF_BUSY = 27;

const uint8_t BROCHE_LORA_SCK  = 18;
const uint8_t BROCHE_LORA_MISO = 19;
const uint8_t BROCHE_LORA_MOSI = 23;
const uint8_t BROCHE_LORA_NSS  = 5;
const uint8_t BROCHE_LORA_RST  = 15;
const uint8_t BROCHE_LORA_DIO0 = 36;
const long LORA_FREQ = 433E6;
const int LORA_SF = 9;
const int LORA_SYNC = 0x5A;

const uint8_t BROCHE_GPS_RX = 35;
const unsigned long GPS_BAUD = 9600;
const unsigned long GPS_AGE_MAX = 10000;

const int ID_OUVRIERE = 3;

// MODE_DEMO shortens every duration so the behaviour can be shown in minutes.
const bool MODE_DEMO = true;
const bool BUZZER_ACTIF = true;
const uint8_t VERT_DANS_ORANGE = 6;
const uint8_t INTENSITE_VERT = 120;
const uint8_t VOLUME_VOIX = 22;

inline unsigned long D(unsigned long reel, unsigned long demo) { return MODE_DEMO ? demo : reel; }

// Posture limits based on ISO 11226 (static trunk postures).
const float SEUIL_PENCHEE = 20.0f;
const float SEUIL_TRES_PENCHEE = 60.0f;
const float SEUIL_JOUR_30 = 30.0f;
const float SEUIL_JOUR_60 = 60.0f;
const unsigned long MAINTIEN_20 = D(240000UL, 20000UL);
const unsigned long MAINTIEN_30 = D(210000UL, 17500UL);
const unsigned long MAINTIEN_60 = D(60000UL, 5000UL);
const unsigned long DUREE_PAUSE   = D(300000UL, 20000UL);
const unsigned long PERIODE_REPOS = D(3600000UL, 90000UL);

// Fall detection: three criteria from Bourke et al. 2010.
const float VITESSE_CHUTE_MS = 0.7f;
const float SEUIL_COUCHEE_DEG = 60.0f;
const float FRACTION_COUCHEE = 0.75f;
const unsigned long DEBUT_VERIF_COUCHEE = 1000;
const unsigned long FIN_VERIF_COUCHEE = 3000;
const float SEUIL_CHOC_G = 2.0f;

const unsigned long LIMITE_TRES_PENCHEE = D(10000UL, 3000UL);
const unsigned long FIN_EPISODE         = 2000UL;
const unsigned long INTERVALLE_BASE     = D(300000UL, 30000UL);
const unsigned long INTERVALLE_MAX      = D(1200000UL, 120000UL);
const unsigned long DELAI_REACTION      = D(30000UL, 10000UL);
const unsigned long PERIODE_MATIN       = D(3600000UL, 60000UL);
const float SEUIL_CALME_G = 0.05f;
const float TOLERANCE_GRAVITE_G = 0.10f;
const float TAU_FILTRE_S = 2.0f;
const float SEUIL_IMMOBILE_DPS = 3.0f;
const float GAIN_DERIVE = 0.002f;
const float SEUIL_ROTATION_CALIB_DPS = 15.0f;
const float ECART_ANGLE_CALIB_DEG = 5.0f;
const float ECART_NORME_CALIB_G = 0.15f;
const float DEBUT_FLEXION = 30.0f, FIN_FLEXION = 15.0f;
const unsigned long DELAI_REPONSE_CHUTE = 20000;
const unsigned long RENVOI_ALERTE = 10000;
const unsigned long REPOS_APRES_CHUTE = 5000;
const unsigned long DUREE_BIP_CHEFFE = 10000;
const unsigned long PERIODE_VIE    = D(60000UL, 15000UL);
const unsigned long PERIODE_BILAN  = D(600000UL, 60000UL);

const unsigned long PERIODE_MS = 20;
const float DT = PERIODE_MS / 1000.0f;
const int N_5S = 250;
const int N_2S = 100;
const int N_1S = 50;
const int N_04S = 20;
const int N_CALIB = 100;
const unsigned long STABILISATION_CALIB = 500;
const unsigned long RAPPEL_CALIB = 20000;
const int ERREURS_MAX = 50;
const unsigned long DUREE_APPUI_LONG = 3000;
const unsigned long DELAI_DOUBLE_APPUI = 400;
const unsigned long ANTI_REBOND = 40;
const unsigned long DUREE_MSG_SIMULEE = 1500;
