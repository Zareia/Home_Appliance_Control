/*
 * appliances.h - Relays (lamp, plug) and the magnetic door switch on port A.
 *
 *   PA2 = lamp relay module IN
 *   PA3 = plug relay module IN
 *   PA4 = magnetic door switch (other wire to GND, internal pull-up enabled)
 */
#ifndef APPLIANCES_H
#define APPLIANCES_H

#include <stdint.h>

/* ---- Hardware options: adjust to the modules actually used ------------- */

/* Most 5 V relay modules (SRD-05VDC-SL-C with opto-coupler) switch ON when
 * IN is pulled LOW. Set to 0 for a module that switches ON when IN is HIGH. */
#ifndef RELAY_ACTIVE_LOW
#define RELAY_ACTIVE_LOW     1
#endif

/* With an active-low module powered from 5 V, a 3.3 V "high" may not switch
 * the opto-coupler fully off. Setting this to 1 drives PA2/PA3 as open-drain
 * so the module's own pull-up takes IN to 5 V when the relay is off.        */
#ifndef RELAY_OPEN_DRAIN
#define RELAY_OPEN_DRAIN     0
#endif

/* A reed switch closes when the magnet is near (door closed), pulling PA4 to
 * GND. Set to 0 if the switch used is closed when the door is open.         */
#ifndef DOOR_CLOSED_WHEN_LOW
#define DOOR_CLOSED_WHEN_LOW 1
#endif

/* The door input must be stable this long before a change is accepted.     */
#define DOOR_DEBOUNCE_MS     50U

/* ------------------------------------------------------------------------ */

typedef enum { DOOR_CLOSED = 0, DOOR_OPEN = 1 } DoorState;

/* Configure PA2..PA4; both relays start OFF. Reads the initial door state. */
void Appliances_Init(void);

void    Lamp_Set(uint8_t on);
uint8_t Lamp_Get(void);
void    Plug_Set(uint8_t on);
uint8_t Plug_Get(void);

/* Call once per millisecond. Returns 1 when the debounced door state changed. */
uint8_t   Door_Update1ms(void);
DoorState Door_Get(void);

#endif /* APPLIANCES_H */
