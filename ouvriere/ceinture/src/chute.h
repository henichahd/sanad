#pragma once
#include "vec3.h"

void chuteInit();
void chuteMettreAJour(V3 acc, V3 gyr, unsigned long t);
void chuteGererTemps(unsigned long t);
bool chuteAlerteActive();
bool chuteReponseBouton();
void chuteReinitialiser();
void chuteSimuler(unsigned long t);
