// Voice prompts queue: alerts first, then guidance, then posture advice.
#pragma once

enum Priorite {
  PRIO_CONSEIL = 0,
  PRIO_GUIDE = 1,
  PRIO_ALERTE = 2
};

void voixInit();
void voixDemander(int numero, Priorite priorite);
void voixMettreAJour(unsigned long t);
void voixModeAlerte(bool actif);
void voixAnnuler(int numero);
