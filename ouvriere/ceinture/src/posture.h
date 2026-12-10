// Trunk posture: calibration, forward angle, ISO 11226 rules and break reminders.
#pragma once
#include "vec3.h"

void postureDemarrerCalibration(unsigned long t);
bool postureEnCalibration();
bool postureCalibree();
void postureAppuiCalibration(unsigned long t);
void postureMettreAJour(V3 acc, V3 gyr, unsigned long t, bool reglesActives);
void postureReinitialiserFiltre(V3 acc);

V3 postureAxeHaut();
float postureAngleAvant();
int postureZone();

float postureMinutes30();
float postureMinutes60();
int postureFlexions();
bool postureAuDelaLimite(unsigned long t);
