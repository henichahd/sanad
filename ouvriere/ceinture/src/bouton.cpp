#include "bouton.h"
#include "config.h"

void boutonInit() {
  pinMode(BROCHE_BOUTON, INPUT_PULLUP);
}

// Short press is reported 400 ms after release (to detect a double press); long press after 3 s.
EvenementBouton boutonLire(unsigned long t) {
  static bool etatStable = HIGH, dernierBrut = HIGH;
  static unsigned long instantChangement = 0, debutAppui = 0, finAppui = 0;
  static bool longDejaSignale = false;
  static int nbAppuisCourts = 0;

  EvenementBouton ev = BTN_AUCUN;
  bool brut = digitalRead(BROCHE_BOUTON);
  if (brut != dernierBrut) {
    dernierBrut = brut;
    instantChangement = t;
  }
  if (t - instantChangement > ANTI_REBOND && brut != etatStable) {
    etatStable = brut;
    if (etatStable == LOW) {
      debutAppui = t;
      longDejaSignale = false;
    } else if (!longDejaSignale) {
      nbAppuisCourts++;
      finAppui = t;
      if (nbAppuisCourts >= 2) {
        nbAppuisCourts = 0;
        ev = BTN_DOUBLE;
      }
    }
  }
  if (etatStable == LOW && !longDejaSignale && t - debutAppui >= DUREE_APPUI_LONG) {
    longDejaSignale = true;
    nbAppuisCourts = 0;
    ev = BTN_LONG;
  }
  if (nbAppuisCourts == 1 && etatStable == HIGH && t - finAppui > DELAI_DOUBLE_APPUI) {
    nbAppuisCourts = 0;
    ev = BTN_COURT;
  }
  return ev;
}
