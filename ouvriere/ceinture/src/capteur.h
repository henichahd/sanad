// MPU6050: acceleration in g, rotation in deg/s.
#pragma once
#include "vec3.h"

bool capteurInit();
bool capteurLire(V3 &acc, V3 &gyr, unsigned long t);
bool capteurEnDefaut();
bool capteurVientDeRevenir();
