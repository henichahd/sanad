#pragma once

enum EvenementBouton { BTN_AUCUN, BTN_COURT, BTN_DOUBLE, BTN_LONG };

void boutonInit();
EvenementBouton boutonLire(unsigned long t);
