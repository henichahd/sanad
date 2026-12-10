// NEO-6M GPS: position sent with every alert and heartbeat. Works offline (satellites only).
#pragma once

void gpsInit();
void gpsLire();
bool gpsPosition(double &lat, double &lon);
