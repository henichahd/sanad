// Sanad team-leader relay: LoRa from the belts, Bluetooth LE to the leader's phone.
#pragma once

#define VERSION_RELAIS "relais v2"

// Nordic UART Service (BLE).
#define NOM_BLE      "Sanad-Relais"
#define UUID_SERVICE "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define UUID_RX      "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define UUID_TX      "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"

#define LORA_SCK   18
#define LORA_MISO  19
#define LORA_MOSI  23
#define LORA_NSS    5
#define LORA_RST   14
#define LORA_DIO0  26
#define LORA_FREQ  433E6
#define LORA_SF     9
#define LORA_SYNC  0x5A

#define BROCHE_BUZZER  25
#define BUZZER_ACTIF   true
#define BROCHE_BOUTON   4

// Backup buzzer: rings if the phone has not acknowledged an alert after 5 s,
// or if nobody pressed "On my way" after 60 s.
#define DELAI_RECU_MS  5000UL
#define DELAI_VU_MS   60000UL
