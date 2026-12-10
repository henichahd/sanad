#include "voix.h"
#include "config.h"
#include "journal.h"

#if AVEC_DFPLAYER
#include <DFRobotDFPlayerMini.h>
static HardwareSerial serieDF(2);
static DFRobotDFPlayerMini lecteur;
#endif

// Darija voice prompts, as recorded; index n plays file 000n.mp3 from the SD card folder "mp3".
static const int NB_MESSAGES = 24;
static const char *MESSAGES[NB_MESSAGES] = {
  "",
  "Sbe7 el khir",
  "Ekef mestwiya, enzel 3al bouton",
  "Tabbes 9oddem kif ma tekhdem w enzel 3al bouton",
  "Ma tet7arrakch, 3awed",
  "Tabbes akther chwaya",
  "Behi, Sanad 7adher",
  "9oum chwaya w estwi dhahrek",
  "Baddel el 9a3da w 9oum chwaya ken tnajjem",
  "Ki thez 7aja, khalliha 9riba l bdenek",
  "Sa77it, hakka dhahrek merta7",
  "T3ebt barcha, erta7 chwaya w ochrob el ma",
  "Labes 3lik? Ken labes, enzel 3al bouton",
  "7amdoullah, labes",
  "Ma tkhafch, 3ayatna lel chef, ahou jey",
  "", "", "", "", "", "", "", "",
  "Fi sbe7, ethni rkeybek akther men dhahrek",
};

struct Message { int numero; Priorite priorite; };
static const int TAILLE_FILE = 8;
static Message file[TAILLE_FILE];
static int nbDansFile = 0;

#if AVEC_DFPLAYER
static bool lecteurOk = false;
#endif
static bool enLecture = false;
static Priorite prioriteCourante = PRIO_CONSEIL;
static unsigned long debutLecture = 0;
static bool alerte = false;

static void arreter() {
#if AVEC_DFPLAYER
  if (lecteurOk) lecteur.stop();
#endif
  enLecture = false;
}

static void jouer(Message m, unsigned long t) {
  const char *texte = (m.numero > 0 && m.numero < NB_MESSAGES) ? MESSAGES[m.numero] : "?";
  journal("[VOIX %04d] %s\n", m.numero, texte);
#if AVEC_DFPLAYER
  if (lecteurOk) lecteur.playMp3Folder(m.numero);
#endif
  enLecture = true;
  prioriteCourante = m.priorite;
  debutLecture = t;
}

static bool occupe(unsigned long t) {
  if (!enLecture) return false;
  if (t - debutLecture < 400) return true;
#if AVEC_DFPLAYER
  if (lecteurOk) {
    if (digitalRead(BROCHE_DF_BUSY) == LOW && t - debutLecture < 30000) return true;
    enLecture = false;
    return false;
  }
#endif
  if (t - debutLecture < DUREE_MSG_SIMULEE) return true;
  enLecture = false;
  return false;
}

static void retirer(int index) {
  for (int i = index; i < nbDansFile - 1; i++) file[i] = file[i + 1];
  nbDansFile--;
}

void voixInit() {
#if AVEC_DFPLAYER
  pinMode(BROCHE_DF_BUSY, INPUT_PULLUP);
  serieDF.begin(9600, SERIAL_8N1, BROCHE_DF_RX, BROCHE_DF_TX);
  // Some DFPlayer clones never acknowledge: after 3 tries we keep going without acknowledgements.
  delay(1500);
  for (int essai = 1; essai <= 3 && !lecteurOk; essai++) {
    lecteurOk = lecteur.begin(serieDF, true, true);
    if (!lecteurOk) {
      journal("DFPlayer : pas de reponse (essai %d sur 3)\n", essai);
      delay(1000);
    }
  }
  if (lecteurOk) {
    lecteur.volume(VOLUME_VOIX);
    journal("DFPlayer pret (%d fichiers sur la carte)\n", lecteur.readFileCounts());
  } else {
    lecteur.begin(serieDF, false, true);
    delay(500);
    lecteur.volume(VOLUME_VOIX);
    lecteurOk = true;
    journal(">>> DFPlayer sans reponse : verifier RX/TX (GPIO 16/17), VCC sur V5, GND, carte SD.\n");
    journal(">>> Mode sans accuse : si un son sort quand meme, le module est un clone et tout va bien.\n");
  }
#else
  journal("Voix simulee dans le moniteur (AVEC_DFPLAYER = 0)\n");
#endif
}

void voixDemander(int numero, Priorite priorite) {
  if (alerte && priorite != PRIO_ALERTE) return;
  if (nbDansFile == TAILLE_FILE) {
    int index = -1;
    for (int i = 0; i < nbDansFile; i++) if (file[i].priorite == PRIO_CONSEIL) { index = i; break; }
    if (index < 0) return;
    retirer(index);
  }
  Message m = {numero, priorite};
  file[nbDansFile++] = m;
}

void voixMettreAJour(unsigned long t) {
  if (nbDansFile == 0) {
    occupe(t);
    return;
  }
  int meilleur = 0;
  for (int i = 1; i < nbDansFile; i++) {
    if (file[i].priorite > file[meilleur].priorite) meilleur = i;
  }
  if (occupe(t)) {
    if (file[meilleur].priorite > prioriteCourante) arreter();
    else return;
  }
  Message m = file[meilleur];
  retirer(meilleur);
  jouer(m, t);
}

void voixAnnuler(int numero) {
  for (int i = nbDansFile - 1; i >= 0; i--) {
    if (file[i].numero == numero) retirer(i);
  }
}

void voixModeAlerte(bool actif) {
  alerte = actif;
  if (!actif) return;
  for (int i = nbDansFile - 1; i >= 0; i--) {
    if (file[i].priorite != PRIO_ALERTE) retirer(i);
  }
  if (enLecture && prioriteCourante != PRIO_ALERTE) arreter();
}
