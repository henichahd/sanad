// LoRa link with the team leader's relay.
//   Belt -> leader : ID=3;TYPE=CHUTE|SOS|FIN;N=12;LAT=..;LON=..;FIX=1
//                    ID=3;TYPE=VIE;ETAT=OK|PENCHEE;...   (heartbeat)
//                    ID=3;TYPE=BILAN;M30=..;M60=..;FLEX=..
//   Leader -> belt : ID=3;CMD=VU;N=12 | ID=3;CMD=FERME;N=12 | ID=3;CMD=BIP
// N is stored in flash so it keeps increasing after a reboot.
#pragma once

void alerteInit();
void alerteNouvelle();
void alerteEnvoyer(const char *type);
void alerteLire(unsigned long t);
void alerteMettreAJour(unsigned long t);
bool alerteBipEnCours(unsigned long t);
bool alerteVue();
bool alerteFermeeParCheffe();
