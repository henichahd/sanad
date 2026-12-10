// Fall detection (Bourke et al. 2010): fast descent > 0.7 m/s, impact > 2 g, then lying (> 60 deg)
// for 75 % of the 1-3 s window. The belt then asks "Labes 3lik?"; no answer within 20 s alerts the leader.

#include "chute.h"
#include "config.h"
#include "journal.h"
#include "posture.h"
#include "voix.h"
#include "alerte.h"

enum EtatChute { CH_SURVEILLANCE, CH_VERIFICATION, CH_QUESTION, CH_ALERTE };
static EtatChute etat = CH_SURVEILLANCE;

static V3 g = {0, 0, 1};
static bool gConnue = false;
static float normeRepos = 1.0f;

static float accVert[N_1S];
static int iVert = 0, nVert = 0;

static V3 bufPos[N_04S];
static int iPos = 0, nPos = 0;

static unsigned long tChoc = 0, tQuestion = 0, tDernierEnvoi = 0, finRepos = 0, dernierMsgChoc = 0;
static float picChoc = 0, vitesseChoc = 0;
static int nVerif = 0, nCouchee = 0;
static bool questionRepetee = false;

static void mettreAJourGravite(V3 acc, V3 gyr) {
  float n = norme(acc);
  if (!gConnue) { g = unitaire(acc); gConnue = true; }
  V3 omega = mul(gyr, PI / 180.0f);
  V3 prediction = unitaire(sub(g, mul(cross(omega, g), DT)));
  if (fabsf(n - normeRepos) < TOLERANCE_GRAVITE_G) {
    float k = 1.0f - DT / TAU_FILTRE_S;
    g = unitaire(add(mul(prediction, k), mul(unitaire(acc), 1.0f - k)));
  } else {
    g = prediction;
  }
  if (fabsf(n - normeRepos) < 0.15f && norme(gyr) < 10.0f) normeRepos += 0.01f * (n - normeRepos);
}

// Peak downward speed over the last second, in m/s.
static float vitesseDescente() {
  int debut = (iVert - nVert + N_1S) % N_1S;
  float v = 0, vMin = 0;
  for (int k = 0; k < nVert; k++) {
    v += accVert[(debut + k) % N_1S] * 9.81f * DT;
    if (v < vMin) vMin = v;
  }
  return -vMin;
}

static float inclinaison() {
  V3 s = v3(0, 0, 0);
  for (int k = 0; k < nPos; k++) s = add(s, bufPos[k]);
  return acosf(constrain(dot(unitaire(s), postureAxeHaut()), -1.0f, 1.0f)) * 180.0f / PI;
}

static void retourSurveillance(unsigned long t) {
  etat = CH_SURVEILLANCE;
  finRepos = t + REPOS_APRES_CHUTE;
  nVert = 0;
}

static void poserQuestion(unsigned long t) {
  etat = CH_QUESTION;
  tQuestion = t;
  questionRepetee = false;
  journal(">>> GLISSADE : \"Labes 3lik ?\" - %lu s pour repondre par un appui court\n", DELAI_REPONSE_CHUTE / 1000);
  voixDemander(12, PRIO_ALERTE);
}

static void envoyerAlerte(unsigned long t) {
  etat = CH_ALERTE;
  tDernierEnvoi = t;
  journal(">>> Pas de reponse : ALERTE envoyee a la cheffe\n");
  voixDemander(14, PRIO_ALERTE);
  alerteNouvelle();
  alerteEnvoyer("CHUTE");
}

void chuteInit() {
  journal("Glissade : descente > %.1f m/s, choc > %.1f g, couchee > %.0f deg (%.0f %% entre %lu et %lu s)\n",
          VITESSE_CHUTE_MS, SEUIL_CHOC_G, SEUIL_COUCHEE_DEG, FRACTION_COUCHEE * 100,
          DEBUT_VERIF_COUCHEE / 1000, FIN_VERIF_COUCHEE / 1000);
}

void chuteMettreAJour(V3 acc, V3 gyr, unsigned long t) {
  mettreAJourGravite(acc, gyr);
  float n = norme(acc);
  bufPos[iPos] = acc;
  iPos = (iPos + 1) % N_04S;
  if (nPos < N_04S) nPos++;

  if (etat == CH_SURVEILLANCE && (long)(t - finRepos) >= 0 && n > SEUIL_CHOC_G) {
    float v = vitesseDescente();
    if (v >= VITESSE_CHUTE_MS) {
      etat = CH_VERIFICATION;
      tChoc = t;
      picChoc = n;
      vitesseChoc = v;
      nVerif = 0;
      nCouchee = 0;
      journal("Choc de %.1f g apres une descente a %.2f m/s : est-elle couchee ?\n", n, v);
    } else {
      if (t - dernierMsgChoc > 2000) journal("Choc de %.1f g sans descente rapide (%.2f m/s) : ignore\n", n, v);
      dernierMsgChoc = t;
    }
  } else if (etat == CH_VERIFICATION) {
    unsigned long d = t - tChoc;
    if (d < DEBUT_VERIF_COUCHEE) {
      if (n > picChoc) picChoc = n;
    } else if (d < FIN_VERIF_COUCHEE) {
      nVerif++;
      if (inclinaison() > SEUIL_COUCHEE_DEG) nCouchee++;
    } else {
      float part = nVerif > 0 ? (float)nCouchee / nVerif : 0.0f;
      if (!postureCalibree()) {
        journal("Pas encore calibree : position impossible a verifier, question posee par prudence\n");
        poserQuestion(t);
      } else if (part >= FRACTION_COUCHEE) {
        journal("Couchee %.0f %% du temps (pic %.1f g, descente %.2f m/s)\n", part * 100, picChoc, vitesseChoc);
        poserQuestion(t);
      } else {
        journal("Pas couchee (%.0f %% du temps) : pas une chute, rien a faire\n", part * 100);
        retourSurveillance(t);
      }
    }
  }

  accVert[iVert] = dot(acc, g) / normeRepos - 1.0f;
  iVert = (iVert + 1) % N_1S;
  if (nVert < N_1S) nVert++;
}

void chuteGererTemps(unsigned long t) {
  if (etat == CH_QUESTION) {
    unsigned long d = t - tQuestion;
    if (!questionRepetee && d >= DELAI_REPONSE_CHUTE / 2) {
      questionRepetee = true;
      journal("Pas encore de reponse : question repetee\n");
      voixDemander(12, PRIO_ALERTE);
    }
    if (d >= DELAI_REPONSE_CHUTE) envoyerAlerte(t);
  } else if (etat == CH_ALERTE && !alerteVue() && t - tDernierEnvoi >= RENVOI_ALERTE) {
    tDernierEnvoi = t;
    alerteEnvoyer("CHUTE");
  }
}

bool chuteAlerteActive() { return etat == CH_QUESTION || etat == CH_ALERTE; }

bool chuteReponseBouton() {
  unsigned long t = millis();
  if (etat == CH_QUESTION) {
    journal(">>> Elle a repondu : ca va. Pas d'alerte.\n");
    voixAnnuler(12);
    voixDemander(13, PRIO_ALERTE);
    retourSurveillance(t);
    return true;
  }
  if (etat == CH_ALERTE) {
    journal(">>> Elle a appuye apres l'alerte : la cheffe est prevenue que ca va\n");
    alerteEnvoyer("FIN");
    voixDemander(13, PRIO_ALERTE);
    retourSurveillance(t);
    return true;
  }
  return false;
}

void chuteReinitialiser() {
  if (etat == CH_SURVEILLANCE) return;
  voixAnnuler(12);
  retourSurveillance(millis());
}

// Serial command 'g': starts the same sequence as a detected fall.
void chuteSimuler(unsigned long t) {
  if (chuteAlerteActive()) return;
  journal("(Glissade simulee par la commande g)\n");
  poserQuestion(t);
}
