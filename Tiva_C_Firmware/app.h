/*
 * app.h - Shared application state (implemented in main.c).
 */
#ifndef APP_H
#define APP_H

#include <stdint.h>

/* Temperature limit used at power-up, until the app sends LIMIT:<n>. */
#define DEFAULT_LIMIT_C   30

/* Latest temperature in tenths of a degree C (275 = 27.5 C). */
int32_t App_GetTemperatureTenths(void);

/* 1 while the temperature is above the limit. */
uint8_t App_GetAlarm(void);

/* Store a new limit (whole degrees C) and re-check the alarm at once. */
void App_SetLimit(int32_t limitC);

#endif /* APP_H */
