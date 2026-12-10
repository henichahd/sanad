#pragma once

enum EtatAffichage { AFF_CALIBRATION, AFF_POSTURE, AFF_URGENCE, AFF_DEFAUT_CAPTEUR };

void ledInit();
void ledMettreAJour(EtatAffichage etat, int zone, unsigned long t);
