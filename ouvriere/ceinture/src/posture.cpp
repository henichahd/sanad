#include "posture.h"
#include "config.h"
#include "journal.h"
#include "voix.h"

static V3 axeHaut = {0, 0, 1}, axeAvant = {1, 0, 0};
static V3 gravite = {0, 0, 1};
static V3 biaisGyro = {0, 0, 0};
static float normeReference = 1.0f;
static float angleAvant = 0;
static bool calibree = false;

static float buf5s[N_5S]; static int i5 = 0; static bool plein5 = false;
static float buf2s[N_2S]; static int i2 = 0; static bool plein2 = false;

enum EtatCalibration { CAL_AUCUNE, CAL_DEBOUT_ATTENTE, CAL_DEBOUT_MESURE, CAL_AVANT_ATTENTE, CAL_AVANT_MESURE };
static EtatCalibration etatCal = CAL_AUCUNE;
static unsigned long debutEtatCal = 0, dernierRappelCal = 0;
static V3 sommeAcc, sommeGyr, accPremiere, gyrPremier;
static int nbMesures = 0;
static bool aBouge = false;
static float rotationMax = 0, ecartAngleMax = 0, ecartNormeMax = 0;
static bool attenteRedressement = false;

static bool enEpisode = false;
static unsigned long debutEpisode = 0, sousSeuilDepuis = 0;
static float angleMaxEpisode = 0;

static unsigned long intervalleConseils = INTERVALLE_BASE, dernierConseil = 0;
static bool conseilEnAttente = false, alterneConseil = false, rappelMatinDonne = false;
static int nbConseils = 0;

static unsigned long debutCalme = 0, dernierePause = 0, dernierRappelRepos = 0;
static bool pauseComptee = false;

static bool seanceDemarree = false;
static unsigned long debutSeance = 0, temps30 = 0, temps60 = 0;
static bool enFlexion = false;
static int nbFlexions = 0;

// Trunk angle with a complementary filter: the gyro follows fast motion, the accelerometer removes drift.
static void mettreAJourAngle(V3 acc, V3 gyr) {
  V3 omega = mul(sub(gyr, biaisGyro), PI / 180.0f);
  V3 prediction = unitaire(sub(gravite, mul(cross(omega, gravite), DT)));

  float gain = 1.0f - DT / TAU_FILTRE_S;
  if (fabsf(norme(acc) - normeReference) < TOLERANCE_GRAVITE_G) {
    gravite = unitaire(add(mul(prediction, gain), mul(unitaire(acc), 1.0f - gain)));
  } else {
    gravite = prediction;
  }

  float h = dot(gravite, axeHaut);
  angleAvant = atan2f(dot(gravite, axeAvant), h) * 180.0f / PI;

  buf5s[i5] = angleAvant; i5 = (i5 + 1) % N_5S; if (i5 == 0) plein5 = true;
  buf2s[i2] = norme(acc); i2 = (i2 + 1) % N_2S; if (i2 == 0) plein2 = true;

  // Slow gyro bias correction while the sensor is still.
  V3 ecartGyr = sub(gyr, biaisGyro);
  if (fabsf(norme(acc) - normeReference) < 0.03f && norme(ecartGyr) < SEUIL_IMMOBILE_DPS) {
    biaisGyro = add(biaisGyro, mul(ecartGyr, GAIN_DERIVE));
  }
}

static float moyenne5s() {
  int n = plein5 ? N_5S : i5;
  if (n == 0) return angleAvant;
  float s = 0;
  for (int i = 0; i < n; i++) s += buf5s[i];
  return s / n;
}

// Standard deviation of |a| over 2 s, used to detect rest.
static float agitation2s() {
  int n = plein2 ? N_2S : i2;
  if (n < 2) return 1.0f;
  float s = 0, s2 = 0;
  for (int i = 0; i < n; i++) { s += buf2s[i]; s2 += buf2s[i] * buf2s[i]; }
  float m = s / n;
  return sqrtf(fmaxf(0.0f, s2 / n - m * m));
}

void postureReinitialiserFiltre(V3 acc) {
  gravite = unitaire(acc);
}

// Two-step calibration (Hansson 2001): standing gives "up", bending gives "forward".
void postureDemarrerCalibration(unsigned long t) {
  etatCal = CAL_DEBOUT_ATTENTE;
  debutEtatCal = t;
  dernierRappelCal = t;
  journal("--- Calibration, temps 1 : debout, tronc droit, bras le long du corps, regard a l'horizontale ---\n");
  voixDemander(2, PRIO_GUIDE);
}

bool postureEnCalibration() { return etatCal != CAL_AUCUNE; }
bool postureCalibree() { return calibree; }

static void commencerMesure(EtatCalibration etat, unsigned long t) {
  etatCal = etat;
  debutEtatCal = t;
  nbMesures = 0;
  aBouge = false;
  rotationMax = 0;
  ecartAngleMax = 0;
  ecartNormeMax = 0;
  sommeAcc = v3(0, 0, 0);
  sommeGyr = v3(0, 0, 0);
  voixAnnuler(2);
  voixAnnuler(3);
  journal("Mesure, ne bougez pas 2 secondes...\n");
}

void postureAppuiCalibration(unsigned long t) {
  if (etatCal == CAL_DEBOUT_ATTENTE) commencerMesure(CAL_DEBOUT_MESURE, t);
  else if (etatCal == CAL_AVANT_ATTENTE) commencerMesure(CAL_AVANT_MESURE, t);
}

static void attendreDeNouveau(EtatCalibration etat, int message, unsigned long t) {
  etatCal = etat;
  debutEtatCal = t;
  dernierRappelCal = t;
  if (message > 0) voixDemander(message, PRIO_GUIDE);
}

static void demarrerSeance(unsigned long t) {
  seanceDemarree = true;
  debutSeance = t;
  dernierePause = t;
  dernierRappelRepos = t;
}

static void gererCalibration(V3 acc, V3 gyr, unsigned long t) {
  if ((etatCal == CAL_DEBOUT_ATTENTE || etatCal == CAL_AVANT_ATTENTE) && t - dernierRappelCal >= RAPPEL_CALIB) {
    dernierRappelCal = t;
    voixDemander(etatCal == CAL_DEBOUT_ATTENTE ? 2 : 3, PRIO_GUIDE);
    return;
  }
  if (etatCal != CAL_DEBOUT_MESURE && etatCal != CAL_AVANT_MESURE) return;
  if (t - debutEtatCal < STABILISATION_CALIB) return;

  if (nbMesures == 0) { accPremiere = acc; gyrPremier = gyr; }
  float ecartAngle = acosf(constrain(dot(unitaire(acc), unitaire(accPremiere)), -1.0f, 1.0f)) * 180.0f / PI;
  float ecartNorme = fabsf(norme(acc) - norme(accPremiere));
  float rotation = norme(sub(gyr, gyrPremier));
  if (ecartAngle > ecartAngleMax) ecartAngleMax = ecartAngle;
  if (ecartNorme > ecartNormeMax) ecartNormeMax = ecartNorme;
  if (rotation > rotationMax) rotationMax = rotation;
  if (ecartAngle > ECART_ANGLE_CALIB_DEG || ecartNorme > ECART_NORME_CALIB_G || rotation > SEUIL_ROTATION_CALIB_DPS) aBouge = true;
  sommeAcc = add(sommeAcc, acc);
  sommeGyr = add(sommeGyr, gyr);
  if (++nbMesures < N_CALIB) return;

  V3 accMoy = mul(sommeAcc, 1.0f / nbMesures);
  V3 gyrMoy = mul(sommeGyr, 1.0f / nbMesures);
  if (aBouge) {
    journal("Mesure refusee : ecart d'angle %.1f deg (max %.0f), rotation %.1f deg/s (max %.0f), ecart %.2f g (max %.2f)\n",
            ecartAngleMax, ECART_ANGLE_CALIB_DEG, rotationMax, SEUIL_ROTATION_CALIB_DPS, ecartNormeMax, ECART_NORME_CALIB_G);
  }

  if (etatCal == CAL_DEBOUT_MESURE) {
    if (aBouge) { voixDemander(4, PRIO_GUIDE); attendreDeNouveau(CAL_DEBOUT_ATTENTE, 0, t); return; }
    axeHaut = unitaire(accMoy);
    normeReference = norme(accMoy);
    biaisGyro = gyrMoy;
    journal("--- Calibration, temps 2 : penchee vers l'avant ---\n");
    attendreDeNouveau(CAL_AVANT_ATTENTE, 3, t);
    return;
  }

  if (aBouge) { voixDemander(4, PRIO_GUIDE); attendreDeNouveau(CAL_AVANT_ATTENTE, 0, t); return; }
  V3 p = unitaire(accMoy);
  float angle = acosf(constrain(dot(p, axeHaut), -1.0f, 1.0f)) * 180.0f / PI;
  if (angle < SEUIL_PENCHEE) { voixDemander(5, PRIO_GUIDE); attendreDeNouveau(CAL_AVANT_ATTENTE, 0, t); return; }
  axeAvant = unitaire(sub(p, mul(axeHaut, dot(p, axeHaut))));
  gravite = p;
  calibree = true;
  etatCal = CAL_AUCUNE;
  enEpisode = false;
  attenteRedressement = true;
  voixDemander(6, PRIO_GUIDE);
  journal("Calibration terminee (penchee a %.0f deg pendant la mesure).\n", angle);
  if (!seanceDemarree) demarrerSeance(t);
}

// ISO 11226 holding times at 20, 30 and 60 deg, linear in between.
static unsigned long limiteMaintien(float angle) {
  if (angle > SEUIL_TRES_PENCHEE) return LIMITE_TRES_PENCHEE;
  if (angle <= SEUIL_PENCHEE) return MAINTIEN_20;
  if (angle <= 30.0f) {
    float f = (angle - 20.0f) / 10.0f;
    return (unsigned long)(MAINTIEN_20 + f * ((float)MAINTIEN_30 - (float)MAINTIEN_20));
  }
  float f = (angle - 30.0f) / 30.0f;
  return (unsigned long)(MAINTIEN_30 + f * ((float)MAINTIEN_60 - (float)MAINTIEN_30));
}

static void appliquerRegles(unsigned long t) {
  bool matin = (t - debutSeance) < PERIODE_MATIN;

  if (angleAvant > SEUIL_JOUR_30) temps30 += PERIODE_MS;
  if (angleAvant > SEUIL_JOUR_60) temps60 += PERIODE_MS;
  if (!enFlexion && angleAvant > DEBUT_FLEXION) { enFlexion = true; nbFlexions++; }
  if (enFlexion && angleAvant < FIN_FLEXION) enFlexion = false;

  // One reminder on the first deep bend of the first hour: the spine is more vulnerable in the morning (Adams 1987).
  if (matin && !rappelMatinDonne && angleAvant > SEUIL_TRES_PENCHEE) {
    voixDemander(23, PRIO_CONSEIL);
    rappelMatinDonne = true;
  }

  if (angleAvant >= SEUIL_PENCHEE) {
    if (!enEpisode) {
      enEpisode = true;
      debutEpisode = t;
      angleMaxEpisode = 0;
    }
    sousSeuilDepuis = 0;
    float m5 = moyenne5s();
    if (m5 > angleMaxEpisode) angleMaxEpisode = m5;
    unsigned long duree = t - debutEpisode;
    bool ecartRespecte = (nbConseils == 0) || (t - dernierConseil >= intervalleConseils);
    if (duree >= limiteMaintien(angleMaxEpisode) && ecartRespecte && !conseilEnAttente) {
      voixDemander(alterneConseil ? 8 : 7, PRIO_CONSEIL);
      alterneConseil = !alterneConseil;
      dernierConseil = t;
      conseilEnAttente = true;
      nbConseils++;
    }
  } else if (enEpisode) {
    if (sousSeuilDepuis == 0) sousSeuilDepuis = t;
    if (t - sousSeuilDepuis >= FIN_EPISODE) {
      enEpisode = false;
    }
  }

  // Advice followed within the reaction delay: encouragement; ignored: next advice comes later.
  if (conseilEnAttente) {
    if (angleAvant < SEUIL_PENCHEE && t - dernierConseil <= DELAI_REACTION) {
      voixDemander(10, PRIO_CONSEIL);
      intervalleConseils = INTERVALLE_BASE;
      conseilEnAttente = false;
    } else if (t - dernierConseil > DELAI_REACTION) {
      conseilEnAttente = false;
      intervalleConseils = min(intervalleConseils * 2, INTERVALLE_MAX);
      journal(">>> Conseil non suivi : prochain au plus tot dans %lu s\n", intervalleConseils / 1000);
    }
  }

  // A break is 5 min standing still (Faucett 2007); one reminder per hour without a break.
  bool calme = angleAvant < SEUIL_PENCHEE && agitation2s() < SEUIL_CALME_G;
  if (calme) {
    if (debutCalme == 0) debutCalme = t;
    if (!pauseComptee && t - debutCalme >= DUREE_PAUSE) {
      pauseComptee = true;
      dernierePause = t;
      journal(">>> Pause de 5 min comptee\n");
    }
  } else {
    debutCalme = 0;
    pauseComptee = false;
  }

  bool enTrainDeSeReposer = (debutCalme != 0);
  if (!enTrainDeSeReposer && t - dernierePause >= PERIODE_REPOS && t - dernierRappelRepos >= PERIODE_REPOS) {
    voixDemander(11, PRIO_CONSEIL);
    dernierRappelRepos = t;
  }
}

// Called at 50 Hz.
void postureMettreAJour(V3 acc, V3 gyr, unsigned long t, bool reglesActives) {
  if (etatCal != CAL_AUCUNE) gererCalibration(acc, gyr, t);
  if (!calibree) return;
  mettreAJourAngle(acc, gyr);
  if (attenteRedressement && angleAvant < SEUIL_PENCHEE) {
    attenteRedressement = false;
    journal("Suivi de la posture demarre.\n");
  }
  if (etatCal == CAL_AUCUNE && reglesActives && seanceDemarree && !attenteRedressement) appliquerRegles(t);
  else debutCalme = 0;
}

V3 postureAxeHaut() { return axeHaut; }
float postureAngleAvant() { return angleAvant; }

int postureZone() {
  if (angleAvant < SEUIL_PENCHEE) return 0;
  if (angleAvant <= SEUIL_TRES_PENCHEE) return 1;
  return 2;
}

float postureMinutes30() { return temps30 / 60000.0f; }
float postureMinutes60() { return temps60 / 60000.0f; }
int postureFlexions() { return nbFlexions; }
bool postureAuDelaLimite(unsigned long t) {
  return enEpisode && (t - debutEpisode) >= limiteMaintien(angleMaxEpisode);
}
