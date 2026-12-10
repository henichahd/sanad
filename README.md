# Sanad (سند, "support")

**A low-cost smart exosuit for rural Tunisian women farmworkers. Elastic bands support the back while the worker is bent. A small belt unit coaches her posture in Tunisian darija, detects slips and alerts the team leader by radio, with no internet, screen or smartphone needed by the worker.**

| | |
|---|---|
| **Live demo (deployed technical prototype)** | [henichahd.github.io/sanad/Deployed-technical-prototype](https://henichahd.github.io/sanad/Deployed-technical-prototype/) |
| **Team leader app (Android)** | [sanad_cheffe.apk](https://github.com/henichahd/sanad/releases/latest/download/sanad_cheffe.apk) · [all releases](https://github.com/henichahd/sanad/releases) |
| **Demo video (2 min)** | VIDEO_LINK |
| **Presentation and data sheet** | [`documents utiles/`](documents%20utiles/) |
| **Signed accident log** | See the folder [`signed-log/`](signed-log/) |
| **Signed accident log (witness)** | [mayssaferjani29/sanad-signed-log](https://github.com/mayssaferjani29/sanad-signed-log) |

Project for the TSYP14 IEEE Women & Rural Agriculture Innovation Challenge, Track 3 (occupational health risks). Target activity: olive harvesting, and also strawberries, tomatoes, peppers and other crops picked by hand close to the ground.

---

## Contents

1. [The problem](#1-the-problem)
2. [The solution](#2-the-solution)
3. [Architecture](#3-architecture)
4. [Development history](#4-development-history)
5. [Results](#5-results)
6. [Repository layout](#6-repository-layout)
7. [Hardware](#7-hardware)
8. [How it works](#8-how-it-works)
9. [Build and run](#9-build-and-run)
10. [Limits and roadmap](#10-limits-and-roadmap)
11. [Cost and business model](#11-cost-and-business-model)
12. [References](#12-references)

---

## 1. The problem

- Women make up to 75 % of Tunisia's rural agricultural workforce. About 91,000 women farmworkers work without contracts, and 92 % have no social security coverage [1]. Most earn 10 to 15 TND a day [2].
- **Back pain:** in low- and middle-income countries, 56.4 % of women agricultural workers report low back pain each year [3]. Daily time bent beyond 30° and 60° is linked to low back pain and long sick leave [7], [8], and ISO 11226 accepts bending above 20° only for a limited time [9]. Yet nobody measures how long workers stay bent.
- **Slips without witnesses:** workers slip on slopes, mud, plastic sheets and harvesting nets, often alone, far from help and without mobile coverage. Without a contract or a witness, it is hard to declare a work accident, although Tunisian law requires a declaration within days [12].
- **Existing solutions do not fit:** back belts are not recommended to prevent back injuries [14]; back exoskeletons target lifting rather than long bending, were tested mostly on young men and often fit women poorly [15]-[17]; posture monitors and fall detectors usually need a smartphone, a screen or a paid service.

## 2. The solution

| Part | What it does | Status |
|---|---|---|
| **Worker belt** | Worn on the upper back (T1-T2). Measures the trunk angle, coaches posture by voice in darija (ISO 11226 rules), reminds breaks, detects slips, asks "Are you OK?" and alerts the team leader if there is no answer. SOS button. GPS position sent with every alert. | **Built and tested** |
| **Relay** | Carried by the team leader. Receives the belts over LoRa (433 MHz) and passes alerts by Bluetooth LE to the app. Backup buzzer and button if the phone does not answer. | **Built and tested** |
| **Team leader app** | Android app "Sanad Cheffe": alert screen, "On my way", GPS radar (distance and direction to the worker), ring the belt, call 190, day report. French, Arabic and Tunisian darija. | **Built and tested** |
| **Signed accident log** | A separate witness box listens to the radio, never transmits, and keeps every accident message in a hash-chained, signed log. A web page checks the log and prints an event record to support a work-accident declaration. | **Built, tested in simulation** ([repository](https://github.com/mayssaferjani29/sanad-signed-log)) |
| **Web demo** | The whole system (3 belts, relay, app) in the browser, in 4 languages, with the recorded darija voices. Can connect to a real relay with Web Bluetooth. | **Deployed** |
| **Textile exosuit** | Light posture harness with a pelvic belt and two elastic bands in a V from the shoulders to thigh cuffs, joined by a cord over a pulley. When the worker bends, the bands stretch, store energy and help hold and straighten the trunk. Nothing rigid along the spine. | Designed in SolidWorks, to be built |
| **Smart lock** | A servo locks the cord above 20° of trunk bending and opens it below 12°, so walking and standing stay free. Opens at once on doubt, slip, low battery or a long button press. | Designed in SolidWorks, to be built |
| **Dashboard** | Anonymous farm dashboards (bending exposure, breaks, slips, response times). | Planned |

Design principles: no reading needed (voice, one button, one LED), works offline, free for the worker, in her own language.

## 3. Architecture

```
  Worker belt (x N)                    Relay                         Team leader app
  ESP32 + MPU6050                      ESP32 + LoRa RA-02            Android (Kotlin, Compose)
  DFPlayer, button, LED, buzzer        Bluetooth LE "Sanad-Relais"   alert, radar, ring, call 190
  GPS NEO-6M, LoRa RA-02
          |                                  |                                |
          |  LoRa 433 MHz                    |  Bluetooth LE (Nordic UART)    |
          |  CHUTE, SOS, VIE, FIN, BILAN --> |  alerts -------------------->  |
          |  <-- VU, FERME, BIP              |  <---- commands, RECU          |
          |                                  |                                |
          |          Witness (separate ESP32 + LoRa): listens only, signed log
          |
  Textile exosuit + servo lock (designed): the belt angle will drive the lock
```

The full wiring diagram is in [`documents utiles/schema cablage sanad.png`](documents%20utiles/schema%20cablage%20sanad.png).

## 4. Development history

### Phase 1 (November 2026): worker unit + wired leader box

- Worker unit: ESP32 + MPU6050 (±16 g, ±2000 °/s, 50 samples/s), button, RGB LED, buzzer, DFPlayer Mini with speaker.
- Leader box: Arduino Uno + I2C LCD + button + buzzer, linked by a wire standing in for the radio.
- Two-step voice-guided calibration, complementary filter, ISO 11226 posture rules, break reminders, three-criteria slip detection, SOS.
- Offline: random forest (10 trees, depth 8, 3-s windows around an acceleration peak above 1.6 g, 10 orientation-independent features) trained on SisFall resampled to 50 Hz with scikit-learn, cross-validated by person, exported to C with emlearn (C and Python predictions agree on 99.95 % of 2,000 test windows). Not running on the belt yet.

### Phase 2 (December 2026): wireless system

- Wire replaced by a **two-way LoRa link** (433 MHz) between the belt and a **relay**.
- Uno box replaced by the relay, which forwards alerts by **Bluetooth LE** to an **Android app** for the team leader.
- **GPS** on the belt: alerts carry the worker's position; the app shows the distance and direction to her.
- The team leader can answer ("On my way"), close the alert, or **ring the belt** to find a worker among the trees, with or without an alert.
- Battery power for the belt (18650 + TP4056 + MT3608).
- **Signed witness log** and its verifier page.
- **Web demo** of the whole system, published with GitHub Pages.

## 5. Results

### Phase 1 (bench tests and offline SisFall evaluation)

| Measurement / test | Result |
|---|---|
| Trunk angle vs phone inclinometer (0, 30, 60, 90°, 3 trials each) | Mean absolute error 0.4°, max 1.2° (bench agreement, not accuracy on a moving worker) |
| Random forest on SisFall (offline, 9,401 windows, 5-fold cross-validation grouped by person) | 97.2 % sensitivity, 99.5 % specificity, 97.8 % precision |
| Per recording on SisFall: three-criteria rule (as coded in the belt) | 85.3 % of all falls, 97.2 % of walking slips (F01-F03), false alert on 0.9 % of normal-activity recordings |
| Per recording on SisFall: random forest | 97.2 % of all falls, 99.4 % of walking slips, false alert on 1.4 % of normal-activity recordings |
| Calibration | Accepted when still; refused with the reason when the user moved or did not bend enough |
| Posture advice | Given at the holding limit (6 s at ~55°, ~12 s at ~45°, demo mode); encouragement when straightening |
| Ignored advice | Next advice delayed to 60 s, as designed |
| Breaks | Break counted after 20 s upright and still (demo mode) |
| Sensor fault | Unplugged sensor detected in 0.98 s; recovery without restart |
| Slip alert (simulated) | Question repeated at 10 s, alert on the leader's LCD at 20 s, cancelled by a short press |
| False alarm check | Dropped unit: 4.3 g impact after 1.94 m/s, landed upright, no alert |

SisFall results come from falls simulated on mats in a laboratory, mostly by young subjects, with a waist sensor (Sanad is worn on the upper back) and different sensor chips; SisFall contains no harvesting gestures. They must be re-validated with recordings from the Sanad belt.

### Phase 2

| Test | Result |
|---|---|
| Belt start-up (MPU6050, LoRa, GPS) | OK |
| Voice-guided calibration | OK |
| Posture LED and advice timing (demo mode) | OK |
| Belt -> relay LoRa link | OK, RSSI -53 dBm at short range indoors |
| Relay -> app Bluetooth link: alert, "On my way", ring the belt, close | OK, shown in the demo video |
| Signed witness log | Built; tested in simulation (see [its repository](https://github.com/mayssaferjani29/sanad-signed-log)) |

No field trial with workers has been done yet.

## 6. Repository layout

| Folder | Content |
|---|---|
| `ouvriere/ceinture/` | Worker belt firmware (PlatformIO, ESP32, Arduino framework) |
| `cheffe/relais/` | Relay firmware (PlatformIO, ESP32, Arduino framework) |
| `cheffe/appli-android/` | Team leader Android app "Sanad Cheffe" (Kotlin, Jetpack Compose, Android Studio) |
| `modeleia/` | Fall-detection notebook (SisFall, random forest, emlearn export to C) with its results |
| `Deployed-technical-prototype/` | Web demo of the whole system, with the recorded darija voices (`voix/`). Published with GitHub Pages |
| `Sanad-mecanique/` | SolidWorks model of the exosuit and the lock (see [Mechanical model](#mechanical-model)) |
| `documents utiles/` | Presentation (PPTX and PDF), technical data sheet, wiring diagram |

## 7. Hardware

### Worker belt

| Part | Role | ESP32 pins |
|---|---|---|
| ESP32 DevKit (esp32dev) | Main controller | |
| MPU6050 | Accelerometer + gyroscope (trunk angle, falls), powered at 3.3 V | SDA 21, SCL 22 |
| LoRa RA-02 (SX1278, 433 MHz) | Radio link to the relay | SCK 18, MISO 19, MOSI 23, NSS 5, RST 15, DIO0 36 |
| GPS NEO-6M | Position sent with alerts | GPS TX -> GPIO 35 |
| DFPlayer Mini + speaker | Voice messages from microSD | RX 16, TX 17 (via 1 kΩ), BUSY 27 |
| RGB LED | Posture / alert status | R 13, G 14, B 33 |
| Push button | Answer, SOS, recalibrate | GPIO 4 (to GND) |
| Buzzer (via 2N2222) | Beeps when the leader rings the belt | GPIO 25 |
| 18650 + TP4056 + MT3608 boost | Power (set the boost to 5.0-5.1 V before connecting) | VIN / GND |

### Relay

| Part | Role | ESP32 pins |
|---|---|---|
| ESP32 DevKit | Controller + Bluetooth LE | |
| LoRa RA-02 (433 MHz) | Radio link to the belts | SCK 18, MISO 19, MOSI 23, NSS 5, RST 14, DIO0 26 |
| Buzzer | Backup alarm if the phone does not answer | GPIO 25 |
| Push button | Backup "On my way" / "Close" | GPIO 4 (to GND) |

LoRa settings (belt, relay and witness): 433 MHz, spreading factor 9, sync word 0x5A, CRC on.

## 8. How it works

### Belt: LED colours

| LED | Meaning |
|---|---|
| Blue, blinking | Calibration in progress |
| Green | Upright (trunk below 20°) |
| Orange | Bent (20° to 60°) |
| Red | Very bent (above 60°) |
| Red, blinking | Alert in progress (fall or SOS) |
| Purple, blinking | Sensor fault |

### Belt: button

| Press | Action |
|---|---|
| Short | Answer "I'm OK" after a fall, confirm a calibration step, cancel an SOS |
| Double | Restart calibration |
| Long (3 s) | SOS alert |

### Calibration

At start-up the belt guides the worker by voice: stand straight and press, then lean forward as when working and press. This adapts the angle measurement to how the belt is worn.

### Posture coaching (ISO 11226)

The belt measures how long the trunk stays bent. The allowed holding time gets shorter as the angle increases. When the limit is passed, the belt gives an advice message. It praises the worker when she straightens up, and spaces out the advice if it is ignored. It also gives a break reminder and a one-time morning reminder (the spine is more vulnerable early in the day).

| Mode | Holding limit at 20° / 30° / 60° / >60° | Gap between advice | Break reminder |
|---|---|---|---|
| Real | 4 min / 3.5 min / 1 min / 10 s | 5 to 20 min | every hour without a 5-min break |
| Demo (`MODE_DEMO = true`) | 20 s / 17.5 s / 5 s / 3 s | 30 s to 2 min | every 90 s without a 20-s break |

### Fall detection

A fall is detected when three criteria from Bourke et al. (2010) [33] are met together:

- descent speed above 0.7 m/s,
- impact above 2 g,
- body lying (above 60°) for at least 75 % of the 1 to 3 s window after the impact.

The belt then asks "Labes 3lik?" and asks again at 10 s. A short press means "I'm OK" and no alert is sent. With no answer after 20 s, the alert is sent and repeated every 10 s until the team leader answers.

### Radio protocol

Plain text, one message per LoRa packet, fields separated by `;`.

From the belt:
```
ID=3;TYPE=VIE;ETAT=OK;FIX=0                                    heartbeat (every 15 s in demo, 60 s real)
ID=3;TYPE=CHUTE;N=12;LAT=36.800000;LON=10.180000;FIX=1         fall alert with GPS position
ID=3;TYPE=SOS;N=13;FIX=0                                       SOS, no GPS fix
ID=3;TYPE=FIN;N=13                                             worker says she is OK
ID=3;TYPE=BILAN;M30=..;M60=..;FLEX=..                          posture summary
```
`N` is the alert number (kept across reboots). `FIX=1` means a valid GPS position is included.

From the team leader (through the relay):
```
ID=3;CMD=VU;N=13        "On my way": the belt tells the worker help is coming
ID=3;CMD=FERME;N=13     alert closed: the belt returns to normal
ID=3;CMD=BIP            ring the belt buzzer to find the worker (with or without an alert)
```

Between the phone and the relay, `CMD=RECU` acknowledges each alert.

### Relay

The relay forwards every belt message to the phone and every command to the belt. It keeps up to 4 open alerts in memory and sends them again when the phone reconnects; repeats of closed alerts are ignored. If the phone does not acknowledge an alert within 5 s, or nobody presses "On my way" within 60 s, the relay buzzer rings. The relay's button can also answer an alert: first press "On my way", second press "Close".

### Team leader app

The Android app connects to the relay ("Sanad-Relais", Nordic UART service) and shows each worker by colour and number. An active alert takes over the screen and rings. When the alert carries a GPS position, the app shows the distance and direction from the leader's phone to the worker. The leader can ring the belt, call 190 and close the alert with a reason. The "Day" screen lists alerts, time to arrive and injuries.

### Signed witness log

A separate ESP32 + LoRa RA-02, wired like the relay, listens to the belts and the relay and never transmits. It keeps only accident messages (CHUTE, SOS, FIN, VU, FERME, BIP). Each record is chained to the previous one with SHA-256 and signed with ECDSA P-256, using a key created inside the witness. A web page reads the log by USB, checks every record and prints an event record. Code and instructions: [mayssaferjani29/sanad-signed-log](https://github.com/mayssaferjani29/sanad-signed-log).

## 9. Build and run

### Firmware (belt and relay)

1. Install [VS Code](https://code.visualstudio.com/) and the [PlatformIO](https://platformio.org/) extension.
2. Open `ouvriere/ceinture/` (or `cheffe/relais/`) as a PlatformIO project. Libraries are installed automatically from `platformio.ini`.
3. Belt: check `upload_port` / `monitor_port` in `platformio.ini` and change them to your port.
4. Upload, then open the serial monitor at 115200 baud.

Useful settings in `ouvriere/ceinture/src/config.h`: `ID_OUVRIERE` (worker number), `MODE_DEMO` (short durations for demonstrations), `AVEC_DFPLAYER`.

### Voice files

Copy the MP3 files to a FAT32 microSD card (32 GB max) in a folder named `mp3`, named with four digits: `mp3/0001.mp3`, `mp3/0002.mp3`, … Without a DFPlayer, each voice message is printed in the serial monitor as `[VOIX 000n] text`. The recorded voices are in `Deployed-technical-prototype/voix/`.

### Android app

Ready-to-install APK: [sanad_cheffe.apk](https://github.com/henichahd/sanad/releases/latest/download/sanad_cheffe.apk). Android 8.0 or later. Allow installation from unknown sources on the phone.

To build it yourself: open `cheffe/appli-android/` in Android Studio and run it on an Android phone. Accept all permissions (Bluetooth, location, notifications) on first launch.

### Web demo

Open the [live demo](https://henichahd.github.io/sanad/Deployed-technical-prototype/) in Chrome or Edge (desktop or Android). It simulates belts, relay and app without hardware. Try: on belt 3, press "Fall" and do not answer for 20 s; the leader's phone rings; tap "I'm going", ring her belt, walk to her on the radar, then close the alert.

To connect to a real relay, press "Connect the real relay" (Web Bluetooth). It needs https, so it works from the GitHub Pages link, not from a file opened locally.

### Mechanical model

Open `Sanad-mecanique/Sanad - Bretelles croisees.SLDASM` in SolidWorks 2023 or later: the current textile version with crossed shoulder straps (its textile parts are in `Sanad-mecanique/Bretelles croisees/`). `Sanad-mecanique/Sanad Wearable Back Support.SLDASM` is the earlier design. Keep all `.SLDPRT` parts in place so the assemblies find them.

### Demo commands (serial monitor)

- **Belt:** type `g` then Enter to simulate a fall.
- **Relay:** type a full message line, for example `ID=3;TYPE=CHUTE;N=60;FIX=0`, then Enter. It is handled as if it came from a belt. Use a new `N` for each test.

## 10. Limits and roadmap

Limits today:
- The exosuit and its lock are designed but not built.
- No field trial with workers yet; the fall rule is validated on SisFall, not on real harvest slips.
- Battery life is not measured yet.
- Radio messages are not authenticated, so the witness log supports a declaration but is not automatic legal proof.

Next steps:
- Build the harness, bands, pulley and lock; measure force and comfort.
- Add a waist sensor for slip detection and run the fall model on the ESP32.
- Measure battery life and report the battery level.
- Connect the witness log to the dashboard and the accident report.
- New voice messages (low battery, pain, end of day), validated with women from the region.
- Field tests with women farmworkers, including real slip trials.

## 11. Cost and business model

- Phase 1 bench prototype: 162.10 TND (worker module + leader box).
- Target worker unit: about **245 TND** in electronics, with locally sold components. A commercial industrial exoskeleton costs around 800 €.
- **Free for the worker.** Farms, exporters and cooperatives (GDA, SMSA) rent the kits for **15 TND per worker per month**, only during the harvest months. The price covers the belts, the exosuit, one relay per team, the leader app, charging and repair.
- A kit pays for itself in about **17 worker-months**, and it moves with the season, from olives to strawberries, tomatoes and peppers.
- Why buyers pay: European due-diligence rules (CSDDD) [30] and retailer standards such as GLOBALG.A.P. GRASP [37] require evidence of safe working conditions in supply chains.
- Launch: health programmes or donors can fund a cooperative's first kits.

## 12. References

Selection; the full list is in the technical report.

- [1] CIRAD, "Women farm workers in Tunisia: tangible ways of securing livelihoods," Jul. 2026.
- [2] African Manager, "Kairouan : 58% des ouvrières agricoles en Tunisie reçoivent un salaire net quotidien compris entre 10 et 15 dinars," Aug. 2020.
- [3] M. Shivakumar et al., "Musculoskeletal disorders and pain in agricultural workers in low- and middle-income countries: a systematic review and meta-analysis," Rheumatol. Int., vol. 44, pp. 235-247, 2024.
- [7] J. Lagersted-Olsen et al., "Does objectively measured daily duration of forward bending predict development and aggravation of low-back pain? A prospective study," Scand. J. Work Environ. Health, vol. 42, no. 6, 2016.
- [8] N. Gupta et al., "Does occupational forward bending of the back increase long-term sickness absence risk?," Scand. J. Work Environ. Health, vol. 48, no. 8, 2022.
- [9] ISO 11226:2000, Ergonomics — Evaluation of static working postures.
- [12] Loi n° 94-28 du 21 février 1994 (accidents du travail et maladies professionnelles), JORT, 1994.
- [14] NIOSH, Workplace Use of Back Belts: Review and Recommendations, Publ. No. 94-122, 1994.
- [15] T. Kermavnar et al., "Effects of industrial back-support exoskeletons on body loading and user experience: an updated systematic review," Ergonomics, vol. 64, no. 6, 2021.
- [19] E. P. Lamers et al., "Low-profile elastic exosuit reduces back muscle fatigue," Sci. Rep., vol. 10, art. 15958, 2020.
- [21] G.-Å. Hansson et al., "Validity and reliability of triaxial accelerometers for inclinometry in posture analysis," Med. Biol. Eng. Comput., vol. 39, no. 4, 2001.
- [27] F. Bagalà et al., "Evaluation of accelerometer-based fall detection algorithms on real-world falls," PLoS ONE, vol. 7, no. 5, 2012.
- [28] A. Sucerquia et al., "SisFall: a fall and movement dataset," Sensors, vol. 17, no. 1, art. 198, 2017.
- [30] Directive (EU) 2024/1760 on corporate sustainability due diligence, as amended in 2026.
- [31] J. Faucett et al., "Rest break interventions in stoop labor tasks," Appl. Ergon., vol. 38, no. 2, 2007.
- [32] S. H. Snook et al., "The reduction of chronic nonspecific low back pain through the control of early morning lumbar flexion," Spine, vol. 23, no. 23, 1998.
- [33] A. K. Bourke et al., "Evaluation of waist-mounted tri-axial accelerometer based fall-detection algorithms during scripted and continuous unscripted activities," J. Biomech., vol. 43, no. 15, 2010.
- [36] J. Nordby, M. Cooke, A. Horvath, "emlearn: machine learning inference engine for microcontrollers and embedded devices," Zenodo, 2019, doi:10.5281/zenodo.2589394.
- [37] GLOBALG.A.P., "Risk Assessment on Social Practice (GRASP)."
