#include "journal.h"
#include <stdarg.h>
#include <stdio.h>

void journal(const char *format, ...) {
  char tampon[256];
  va_list args;
  va_start(args, format);
  vsnprintf(tampon, sizeof(tampon), format, args);
  va_end(args);
  Serial.print(tampon);
}
