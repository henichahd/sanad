// Minimal 3D vector maths.
#pragma once
#include <math.h>

struct V3 { float x, y, z; };

inline V3 v3(float x, float y, float z) { V3 v = {x, y, z}; return v; }
inline V3 add(V3 a, V3 b) { return v3(a.x + b.x, a.y + b.y, a.z + b.z); }
inline V3 sub(V3 a, V3 b) { return v3(a.x - b.x, a.y - b.y, a.z - b.z); }
inline V3 mul(V3 a, float k) { return v3(a.x * k, a.y * k, a.z * k); }
inline float dot(V3 a, V3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
inline V3 cross(V3 a, V3 b) { return v3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x); }
inline float norme(V3 a) { return sqrtf(dot(a, a)); }
inline V3 unitaire(V3 a) { float n = norme(a); return n > 1e-6f ? mul(a, 1.0f / n) : v3(0, 0, 1); }
